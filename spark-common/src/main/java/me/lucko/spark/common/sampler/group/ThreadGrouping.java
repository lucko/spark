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

import me.lucko.spark.common.sampler.ThreadGrouper;

import java.util.function.Supplier;

/**
 * The groupings which only consider the thread. These are supported by all platforms.
 */
public enum ThreadGrouping implements SampleGrouping {

    /** One entry for each thread pool */
    POOL("pool", ThreadGrouper.BY_POOL),

    /** One entry for each thread */
    THREAD("thread", ThreadGrouper.BY_NAME),

    /** One entry for all threads */
    ALL("all", ThreadGrouper.AS_ONE);

    private final String id;
    private final Supplier<ThreadGrouper> threadGrouper;

    ThreadGrouping(String id, Supplier<ThreadGrouper> threadGrouper) {
        this.id = id;
        this.threadGrouper = threadGrouper;
    }

    @Override
    public String id() {
        return this.id;
    }

    public Supplier<ThreadGrouper> threadGrouper() {
        return this.threadGrouper;
    }

}
