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

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A {@link SampleGrouper} which groups samples by what the thread was ticking at the time.
 *
 * <p>Samples are aggregated by span owner and only combined when exporting, so the same profile can be
 * exported using different groupings.</p>
 */
public final class SpanGrouper implements SampleGrouper {

    /** The maximum number of entries to export */
    static final int MAX_ENTRIES = 20;

    private final SpanSource source;
    private final SpanLog log = new SpanLog();
    private SpanSource.Session session;

    private final SampleGrouping defaultGrouping;

    /** Used for samples taken when the thread wasn't ticking anything */
    private final ThreadGrouper threadGrouper;

    private final Map<Long, String> groupByOwnerId = new ConcurrentHashMap<>();
    private final Map<String, Long> ownerIdByGroup = new ConcurrentHashMap<>();

    public SpanGrouper(SpanSource source, SampleGrouping defaultGrouping, ThreadGrouper threadGrouper) {
        this.source = source;
        this.defaultGrouping = defaultGrouping;
        this.threadGrouper = threadGrouper;
    }

    @Override
    public void start() {
        this.session = this.source.start(this.log);
    }

    @Override
    public void stop() {
        if (this.session != null) {
            this.session.close();
        }
    }

    @Override
    public void prune(long time) {
        this.log.prune(time);
    }

    @Override
    public boolean requiresSampleTime() {
        return true;
    }

    @Override
    public String getGroup(long threadId, long javaThreadId, String threadName, long time) {
        Long ownerId = this.log.getOwner(javaThreadId, time);
        if (ownerId == null) {
            return this.threadGrouper.getGroup(threadId, threadName);
        }

        String group = this.groupByOwnerId.get(ownerId);
        if (group == null) {
            group = "-span-" + ownerId;
            this.ownerIdByGroup.put(group, ownerId);
            this.groupByOwnerId.put(ownerId, group);
        }
        return group;
    }

    @Override
    public SampleGrouping defaultSampleGrouping() {
        return this.defaultGrouping;
    }

    @Override
    public List<SampleGrouping> supportedSampleGroupings() {
        return this.source.supportedSampleGroupings();
    }

    @Override
    public List<ThreadNode> export(Collection<ThreadNode> groups, SampleGrouping grouping) {
        Map<Long, ThreadNode> nodeByOwnerId = new HashMap<>();
        Map<Long, Long> valueByOwnerId = new HashMap<>();
        List<ThreadNode> threads = new ArrayList<>();

        for (ThreadNode node : groups) {
            Long ownerId = this.ownerIdByGroup.get(node.getThreadGroup());
            if (ownerId != null) {
                nodeByOwnerId.put(ownerId, node);
                valueByOwnerId.put(ownerId, node.getTotalTime());
            } else {
                threads.add(node);
            }
        }

        // merge owners with the same label
        Map<Long, String> labelByOwnerId = this.session.getLabels(grouping, valueByOwnerId);
        Map<String, ThreadNode> entries = new HashMap<>();
        nodeByOwnerId.forEach((ownerId, node) -> {
            String label = labelByOwnerId.getOrDefault(ownerId, "Unknown");
            entries.computeIfAbsent(label, ThreadNode::new).merge(node);
        });

        List<ThreadNode> data = limit(entries.values());
        data.addAll(this.threadGrouper.export(threads, this.threadGrouper.defaultSampleGrouping()));
        return data;
    }

    /** Sorts the entries by total time, and combines the smallest if there are more than {@link #MAX_ENTRIES} */
    private static List<ThreadNode> limit(Collection<ThreadNode> entries) {
        List<ThreadNode> sorted = new ArrayList<>(entries);
        sorted.sort(Comparator.comparingLong(ThreadNode::getTotalTime).reversed().thenComparing(ThreadNode::getThreadLabel));

        if (sorted.size() <= MAX_ENTRIES) {
            return sorted;
        }

        List<ThreadNode> remaining = sorted.subList(MAX_ENTRIES - 1, sorted.size());
        ThreadNode other = new ThreadNode("Other (x" + remaining.size() + ")");
        remaining.forEach(other::merge);

        List<ThreadNode> data = new ArrayList<>(sorted.subList(0, MAX_ENTRIES - 1));
        data.add(other);
        return data;
    }

    @Override
    public SamplerMetadata.DataAggregator.ThreadGrouper asProto() {
        return this.threadGrouper.asProto();
    }

}
