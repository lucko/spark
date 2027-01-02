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

import com.google.common.collect.ImmutableList;
import me.lucko.spark.common.sampler.ThreadGrouper;
import me.lucko.spark.common.sampler.node.StackTraceNode;
import me.lucko.spark.common.sampler.node.ThreadNode;
import me.lucko.spark.test.plugin.TestSpanSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

public class SpanGrouperTest {
    private static final long THREAD = Thread.currentThread().getId();
    private static final int WINDOW = 10;

    private static final StackTraceNode.Describer<String> DESCRIBER = (element, parent) ->
            new StackTraceNode.AsyncDescription("Test", element, "()V");

    private final TestSpanSource source = new TestSpanSource();
    private final SpanGrouper grouper = new SpanGrouper(this.source, TestSpanSource.Grouping.OWNER, ThreadGrouper.BY_POOL.get());

    private final Map<String, ThreadNode> nodes = new HashMap<>();

    @BeforeEach
    public void setup() {
        this.grouper.start();
    }

    private void span(long ownerId, long start, long end) {
        this.source.getLog().start(ownerId, start);
        this.source.getLog().end(end);
    }

    private void sample(long time, long value, String method) {
        String group = this.grouper.getGroup(12345, THREAD, "Tick Thread #1", time);
        this.nodes.computeIfAbsent(group, ThreadNode::new).log(DESCRIBER, new String[]{method}, value, WINDOW);
    }

    private static List<String> describe(Collection<ThreadNode> nodes) {
        return nodes.stream()
                .map(node -> node.getThreadLabel() + "=" + node.getTotalTime() + node.getChildren().stream()
                        .map(child -> child.getMethodName() + ":" + child.getTotalTime())
                        .sorted()
                        .collect(Collectors.toList()))
                .collect(Collectors.toList());
    }

    @Test
    public void testGroupings() {
        span(1, 0, 10);
        span(2, 10, 20);
        span(3, 20, 30);

        sample(5, 100, "a");
        sample(15, 300, "b");
        sample(25, 250, "a");
        sample(26, 50, "c");
        sample(35, 1000, "idle");

        List<String> byOwner = ImmutableList.of(
                "Owner #2=300[b:300]",
                "Owner #3=300[a:250, c:50]",
                "Owner #1=100[a:100]",
                "Tick Thread (x1)=1000[idle:1000]" // always after the owners
        );

        assertEquals(byOwner, describe(this.grouper.export(this.nodes.values(), TestSpanSource.Grouping.OWNER)));
        assertEquals(ImmutableList.of(
                "Odd=400[a:350, c:50]",
                "Even=300[b:300]",
                "Tick Thread (x1)=1000[idle:1000]"
        ), describe(this.grouper.export(this.nodes.values(), TestSpanSource.Grouping.PARITY)));

        // exporting has no effect on the original nodes
        assertEquals(byOwner, describe(this.grouper.export(this.nodes.values(), TestSpanSource.Grouping.OWNER)));
    }

    @Test
    public void testSameGroupInstance() {
        // called for every sample, so shouldn't create a new string each time
        span(1, 0, 10);
        assertSame(
                this.grouper.getGroup(1, THREAD, "a", 1),
                this.grouper.getGroup(2, THREAD, "b", 2)
        );
    }

    @Test
    public void testLimit() {
        int count = SpanGrouper.MAX_ENTRIES + 5;
        for (int i = 0; i < count; i++) {
            span(i, i * 10, i * 10 + 10);
            sample(i * 10 + 1, 1000 - i, "a");
        }

        List<ThreadNode> entries = this.grouper.export(this.nodes.values(), TestSpanSource.Grouping.OWNER);
        assertEquals(SpanGrouper.MAX_ENTRIES, entries.size());
        assertEquals("Owner #0", entries.get(0).getThreadLabel());
        assertEquals("Other (x6)", entries.get(entries.size() - 1).getThreadLabel());

        long total = this.nodes.values().stream().mapToLong(ThreadNode::getTotalTime).sum();
        assertEquals(total, entries.stream().mapToLong(ThreadNode::getTotalTime).sum());
    }

    @Test
    public void testExactlyAtLimit() {
        for (int i = 0; i < SpanGrouper.MAX_ENTRIES; i++) {
            span(i, i * 10, i * 10 + 10);
            sample(i * 10 + 1, 1, "a");
        }
        List<ThreadNode> entries = this.grouper.export(this.nodes.values(), TestSpanSource.Grouping.OWNER);
        assertEquals(SpanGrouper.MAX_ENTRIES, entries.size());
        assertEquals(0, entries.stream().filter(e -> e.getThreadLabel().startsWith("Other")).count());
    }
}
