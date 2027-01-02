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
import me.lucko.spark.common.sampler.node.ThreadNode;
import me.lucko.spark.proto.SparkSamplerProtos.SamplerMetadata;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Function for grouping samples together into the top level entries of a profile.
 *
 * <p>Grouping happens in two stages. Samples are first assigned to a group as they are aggregated,
 * then the groups are labelled, ordered and (optionally) merged when the profile is exported.</p>
 *
 * @see ThreadGrouper for implementations which only consider the thread
 * @see SpanGrouper for an implementation which considers what the thread was ticking
 */
public interface SampleGrouper {

    /**
     * Gets the group for the given sample.
     *
     * @param threadId the native thread id for async-profiler, or the java thread id for the java sampler
     * @param javaThreadId the java thread id, or 0 if it isn't a java thread
     * @param threadName the thread name
     * @param time the {@link System#nanoTime()} of the sample, if {@link #requiresSampleTime()}
     * @return the group
     */
    String getGroup(long threadId, long javaThreadId, String threadName, long time);

    /**
     * Forms the entries to include in an exported profile, in the order they should be displayed.
     *
     * <p>The given nodes are still in use by the aggregator, so merge them into
     * new nodes.</p>
     */
    List<ThreadNode> export(Collection<ThreadNode> groups, SampleGrouping grouping);

    SampleGrouping defaultSampleGrouping();

    default List<SampleGrouping> supportedSampleGroupings() {
        return Collections.singletonList(defaultSampleGrouping());
    }

    /** If samples need an accurate time */
    default boolean requiresSampleTime() {
        return false;
    }

    /** Called before the first sample is taken */
    default void start() {

    }

    /** Called after the last sample is taken. Samples can still be grouped and exported after this */
    default void stop() {

    }

    /** Called once all samples taken before the given {@link System#nanoTime()} have been grouped */
    default void prune(long time) {

    }

    /**
     * Gets the metadata enum instance for this grouper.
     */
    SamplerMetadata.DataAggregator.ThreadGrouper asProto();

}
