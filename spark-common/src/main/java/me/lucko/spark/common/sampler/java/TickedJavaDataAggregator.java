/*
 * This file is part of spark.
 *
 *  Copyright (c) lucko (Luck) <luck@lucko.me>
 *  Copyright (c) contributors
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package me.lucko.spark.common.sampler.java;

import me.lucko.spark.common.sampler.aggregator.DataAggregator;
import me.lucko.spark.common.sampler.group.SampleGrouper;
import me.lucko.spark.common.sampler.group.SampleGrouping;
import me.lucko.spark.common.sampler.node.ThreadNode;
import me.lucko.spark.common.sampler.window.WindowStatisticsCollector;
import me.lucko.spark.common.tick.TickHook;
import me.lucko.spark.proto.SparkSamplerProtos.SamplerMetadata;

import java.lang.management.ThreadInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Implementation of {@link DataAggregator} which supports only including sampling data from "ticks"
 * which exceed a certain threshold in duration.
 */
public class TickedJavaDataAggregator extends JavaDataAggregator {

    /** Used to monitor the current "tick" of the server */
    private final TickHook tickHook;

    /** Tick durations under this threshold will not be inserted, measured in microseconds */
    private final long tickLengthThreshold;

    /** The expected number of samples in each tick */
    private final int expectedSize;

    /** Counts the number of ticks aggregated */
    private WindowStatisticsCollector.ExplicitTickCounter tickCounter;

    // state
    private int currentTick = -1;
    private TickList currentData = null;

    // guards currentData
    private final Object mutex = new Object();

    public TickedJavaDataAggregator(ExecutorService workerPool, SampleGrouper sampleGrouper, int interval, boolean ignoreSleeping, TickHook tickHook, int tickLengthThreshold) {
        super(workerPool, sampleGrouper, interval, ignoreSleeping);
        this.tickHook = tickHook;
        this.tickLengthThreshold = TimeUnit.MILLISECONDS.toMicros(tickLengthThreshold);
        // 50 millis in a tick, plus 10 so we have a bit of room to go over
        double intervalMilliseconds = interval / 1000d;
        this.expectedSize = (int) ((50 / intervalMilliseconds) + 10);
    }

    public void setTickCounter(WindowStatisticsCollector.ExplicitTickCounter tickCounter) {
        this.tickCounter = tickCounter;
    }

    @Override
    public SamplerMetadata.DataAggregator getMetadata() {
        // push the current tick (so numberOfTicks is accurate)
        synchronized (this.mutex) {
            pushCurrentTick(Runnable::run);
            this.currentData = null;
        }

        return SamplerMetadata.DataAggregator.newBuilder()
                .setType(SamplerMetadata.DataAggregator.Type.TICKED)
                .setThreadGrouper(this.sampleGrouper.asProto())
                .setTickLengthThreshold(this.tickLengthThreshold)
                .setNumberOfIncludedTicks(this.tickCounter.getTotalCountedTicks())
                .build();
    }

    @Override
    public void insertData(ThreadInfo threadInfo, long time, int window) {
        synchronized (this.mutex) {
            int tick = this.tickHook.getCurrentTick();
            if (this.currentTick != tick || this.currentData == null) {
                pushCurrentTick(this.workerPool);
                this.currentTick = tick;
                this.currentData = new TickList(this.expectedSize, window);
            }

            this.currentData.addData(threadInfo, time);
        }
    }

    // guarded by 'mutex'
    private void pushCurrentTick(Executor executor) {
        TickList currentData = this.currentData;
        if (currentData == null) {
            return;
        }

        // approximate how long the tick lasted
        int tickLengthMicros = currentData.sizeWithoutTrailingSleeping() * this.interval;

        // don't push data below the threshold
        if (tickLengthMicros < this.tickLengthThreshold) {
            return;
        }

        executor.execute(currentData);
        this.tickCounter.increment();
    }

    @Override
    public List<ThreadNode> exportData(SampleGrouping grouping) {
        // push the current tick
        synchronized (this.mutex) {
            pushCurrentTick(Runnable::run);
        }

        return super.exportData(grouping);
    }

    private final class TickList implements Runnable {
        private final List<Sample> list;
        private final int window;

        TickList(int expectedSize, int window) {
            this.list = new ArrayList<>(expectedSize);
            this.window = window;
        }

        @Override
        public void run() {
            for (Sample sample : this.list) {
                writeData(sample.threadInfo, sample.time, this.window);
            }
        }

        public int sizeWithoutTrailingSleeping() {
            // find the last index at which the thread wasn't sleeping
            for (int i = this.list.size() - 1; i >= 0; i--) {
                if (!isSleeping(this.list.get(i).threadInfo)) {
                    return i + 1; // add one to go from index to size
                }
            }
            return 0;
        }

        public void addData(ThreadInfo data, long time) {
            this.list.add(new Sample(data, time));
        }
    }

    private static final class Sample {
        private final ThreadInfo threadInfo;
        private final long time;

        Sample(ThreadInfo threadInfo, long time) {
            this.threadInfo = threadInfo;
            this.time = time;
        }
    }
}
