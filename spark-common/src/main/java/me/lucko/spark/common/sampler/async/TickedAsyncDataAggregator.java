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

package me.lucko.spark.common.sampler.async;

import me.lucko.spark.common.sampler.group.SampleGrouper;
import me.lucko.spark.common.tick.TickReporter;
import me.lucko.spark.proto.SparkSamplerProtos;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class TickedAsyncDataAggregator extends AsyncDataAggregator implements TickReporter.Callback {

    private static final long ALL_THREADS = 0;

    private final TickReporter tickReporter;

    /** Tick durations under this threshold will not be inserted, measured in milliseconds */
    private final int tickLengthThreshold;

    /** The filter for each thread. The key is the java thread id, or {@link #ALL_THREADS} if ticks aren't multithreaded */
    private final Map<Long, ExceedingTicksFilter> filters = new ConcurrentHashMap<>();

    protected TickedAsyncDataAggregator(SampleGrouper sampleGrouper, boolean ignoreSleeping, TickReporter tickReporter, int tickLengthThreshold) {
        super(sampleGrouper, ignoreSleeping);
        this.tickReporter = tickReporter;
        this.tickLengthThreshold = tickLengthThreshold;
        this.tickReporter.addCallback(this);
    }

    @Override
    public void onTick(double duration) {
        long threadId = this.tickReporter.isMultithreaded() ? Thread.currentThread().getId() : ALL_THREADS;
        this.filters.computeIfAbsent(threadId, k -> new ExceedingTicksFilter(this.tickLengthThreshold)).onTick(duration);
    }

    @Override
    public void insertData(ProfileSegment element, int window) {
        long threadId = this.tickReporter.isMultithreaded() ? element.getJavaThreadId() : ALL_THREADS;
        ExceedingTicksFilter filter = this.filters.get(threadId);

        // with async-profiler clock=monotonic, the event time uses the same clock
        // as System.nanoTime(), so we can compare it directly
        if (filter == null || !filter.duringExceedingTick(element.getTime())) {
            return;
        }
        super.insertData(element, window);
    }

    @Override
    public SparkSamplerProtos.SamplerMetadata.DataAggregator getMetadata() {
        return SparkSamplerProtos.SamplerMetadata.DataAggregator.newBuilder()
                .setType(SparkSamplerProtos.SamplerMetadata.DataAggregator.Type.TICKED)
                .setThreadGrouper(this.sampleGrouper.asProto())
                .setTickLengthThreshold(TimeUnit.MILLISECONDS.toMicros(this.tickLengthThreshold))
                .setNumberOfIncludedTicks(this.filters.values().stream().mapToInt(ExceedingTicksFilter::exceedingTicksCount).sum())
                .build();

    }

    @Override
    public void close() {
        this.tickReporter.removeCallback(this);
    }

}
