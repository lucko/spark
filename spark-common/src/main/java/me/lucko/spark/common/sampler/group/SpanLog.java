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

package me.lucko.spark.common.sampler.group;

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Records what each thread was ticking, and when.
 *
 * <p>A span is a period of time which a thread spent ticking something, for example a region or a
 * world. That is the owner of the span, and is identified by a number chosen by the
 * {@link SpanSource}. Owners are free to move between threads.</p>
 *
 * <p>All times are according to {@link System#nanoTime()}.</p>
 */
public final class SpanLog {

    /** The spans recorded by each thread. The key is the java thread id */
    private final Map<Long, ThreadSpans> threads = new ConcurrentHashMap<>();

    /**
     * Records that the current thread has started ticking something.
     *
     * @param ownerId the id of the thing being ticked
     * @param time the current time
     */
    public void start(long ownerId, long time) {
        currentThread().add(ownerId, time);
    }

    /**
     * Records that the current thread has finished ticking.
     *
     * @param time the current time
     */
    public void end(long time) {
        currentThread().add(ThreadSpans.NO_OWNER, time);
    }

    private ThreadSpans currentThread() {
        long threadId = Thread.currentThread().getId();
        ThreadSpans spans = this.threads.get(threadId);
        return spans != null ? spans : this.threads.computeIfAbsent(threadId, k -> new ThreadSpans());
    }

    /**
     * Gets what a thread was ticking at the given time.
     *
     * @param threadId the java thread id
     * @param time the time
     * @return the id of the owner, or null if the thread wasn't ticking anything
     */
    public Long getOwner(long threadId, long time) {
        ThreadSpans spans = this.threads.get(threadId);
        return spans == null ? null : spans.getOwner(time);
    }

    /**
     * Discards spans which ended before the given time.
     *
     * @param time the time
     */
    public void prune(long time) {
        this.threads.values().forEach(spans -> spans.prune(time));
    }

    /**
     * A list of the times when a thread started or finished ticking something, in order.
     */
    private static final class ThreadSpans {
        private static final long NO_OWNER = Long.MIN_VALUE;

        /** The times when the thread started or finished ticking something */
        private long[] times = new long[1024];

        /** What the thread was ticking from the time at the same index until the next one, or {@link #NO_OWNER} */
        private long[] ownerIds = new long[1024];

        private int size = 0;

        synchronized void add(long ownerId, long time) {
            if (this.size == this.times.length) {
                this.times = Arrays.copyOf(this.times, this.size * 2);
                this.ownerIds = Arrays.copyOf(this.ownerIds, this.size * 2);
            }
            this.times[this.size] = time;
            this.ownerIds[this.size] = ownerId;
            this.size++;
        }

        synchronized Long getOwner(long time) {
            int index = indexAt(time);
            return index == -1 || this.ownerIds[index] == NO_OWNER ? null : this.ownerIds[index];
        }

        synchronized void prune(long time) {
            int index = indexAt(time);
            if (index > 0) {
                this.size -= index;
                System.arraycopy(this.times, index, this.times, 0, this.size);
                System.arraycopy(this.ownerIds, index, this.ownerIds, 0, this.size);
            }
        }

        /** Finds the last index which is not after the given time, or -1 if there isn't one. */
        private int indexAt(long time) {
            int low = 0;
            int high = this.size - 1;
            while (low <= high) {
                int mid = (low + high) >>> 1;
                // nanoTime can overflow, so values need to be compared using their difference
                if (this.times[mid] - time <= 0) {
                    low = mid + 1;
                } else {
                    high = mid - 1;
                }
            }
            return high;
        }
    }

}
