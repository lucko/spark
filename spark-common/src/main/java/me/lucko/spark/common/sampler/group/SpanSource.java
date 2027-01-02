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

import java.util.List;
import java.util.Map;

/**
 * Implemented by platforms which split ticking into parts, for example by region or by world, so that
 * profiles can be grouped by them.
 *
 * @see SpanLog for an explanation of spans and their owners
 */
public interface SpanSource {

    /** The groupings supported by the platform, in addition to {@link ThreadGrouping} */
    List<SampleGrouping> supportedSampleGroupings();

    /** Starts recording spans to the given log */
    Session start(SpanLog log);

    interface Session extends AutoCloseable {

        /**
         * Gets a label for the owner of each span. Owners with the same label are combined into one entry.
         *
         * <p>Can be called after the session is closed.</p>
         *
         * @param grouping the grouping
         * @param valueByOwnerId owner id -> total value of its samples
         * @return owner id -> label
         */
        Map<Long, String> getLabels(SampleGrouping grouping, Map<Long, Long> valueByOwnerId);

        @Override
        void close();
    }

}
