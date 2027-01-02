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

package me.lucko.spark.test.plugin;

import me.lucko.spark.common.sampler.group.SampleGrouping;
import me.lucko.spark.common.sampler.group.SpanLog;
import me.lucko.spark.common.sampler.group.SpanSource;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * A span source for tests, which doesn't give any meaning to the owner ids.
 */
public class TestSpanSource implements SpanSource, SpanSource.Session {

    public enum Grouping implements SampleGrouping {
        /** One entry for each owner */
        OWNER,
        /** One entry for the owners with odd ids, and another for even */
        PARITY;

        @Override
        public String id() {
            return name().toLowerCase();
        }
    }

    /** The log to record spans to, or null if a profiler isn't running */
    private volatile SpanLog log;

    /**
     * Runs a task as part of a span.
     */
    public void run(long ownerId, Runnable task) {
        SpanLog log = this.log;
        if (log != null) {
            log.start(ownerId, System.nanoTime());
        }
        try {
            task.run();
        } finally {
            log = this.log;
            if (log != null) {
                log.end(System.nanoTime());
            }
        }
    }

    public SpanLog getLog() {
        return this.log;
    }

    @Override
    public List<SampleGrouping> supportedSampleGroupings() {
        return Arrays.asList(Grouping.values());
    }

    @Override
    public Session start(SpanLog log) {
        this.log = log;
        return this;
    }

    @Override
    public Map<Long, String> getLabels(SampleGrouping grouping, Map<Long, Long> valueByOwnerId) {
        return valueByOwnerId.keySet().stream().collect(Collectors.toMap(id -> id, id ->
                grouping == Grouping.PARITY ? (id % 2 == 0 ? "Even" : "Odd") : "Owner #" + id
        ));
    }

    @Override
    public void close() {
        this.log = null;
    }
}
