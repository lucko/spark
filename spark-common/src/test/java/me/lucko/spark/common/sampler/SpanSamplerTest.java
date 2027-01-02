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

package me.lucko.spark.common.sampler;

import me.lucko.spark.common.sampler.group.SampleGrouping;
import me.lucko.spark.common.sampler.java.MergeStrategy;
import me.lucko.spark.common.sampler.source.ClassSourceLookup;
import me.lucko.spark.common.tick.AbstractTickReporter;
import me.lucko.spark.common.tick.TickReporter;
import me.lucko.spark.proto.SparkSamplerProtos.SamplerData;
import me.lucko.spark.proto.SparkSamplerProtos.ThreadNode;
import me.lucko.spark.test.plugin.TestCommandSender;
import me.lucko.spark.test.plugin.TestSpanSource;
import me.lucko.spark.test.plugin.TestSparkPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Tests that samples are attributed to whatever the thread was ticking at the time.
 */
public class SpanSamplerTest {

    private final List<Thread> threads = new ArrayList<>();

    @AfterEach
    public void stopThreads() throws InterruptedException {
        for (Thread thread : this.threads) {
            thread.interrupt();
            thread.join();
        }
    }

    @ParameterizedTest
    @EnumSource
    public void testGroupBySpan(SamplerType type, @TempDir Path directory) throws Exception {
        assumeSupported(type);

        try (TestSparkPlugin plugin = new TestSparkPlugin(directory)) {
            TestSpanSource source = (TestSpanSource) plugin.platform().getSpanSource();

            // owners 1 and 2 move between threads
            start("Tick Thread #1", () -> {
                source.run(1, SpanSamplerTest::tickOne);
                idle();
                source.run(2, SpanSamplerTest::tickTwo);
                idle();
            });
            start("Tick Thread #2", () -> {
                source.run(2, SpanSamplerTest::tickTwo);
                idle();
                source.run(1, SpanSamplerTest::tickOne);
                idle();
            });
            start("Tick Thread #3", () -> {
                source.run(3, SpanSamplerTest::tickSleep);
                idle();
            });

            Sampler sampler = builder(type).sampleGrouping(TestSpanSource.Grouping.OWNER).start(plugin.platform());
            assertEquals(type, sampler.getType());
            assertNotNull(source.getLog());
            assertEquals(source.supportedSampleGroupings(), sampler.getSupportedSampleGroupings());

            // doesn't finish before the profiler is stopped
            start("Tick Thread #4", () -> source.run(4, SpanSamplerTest::tickLong));

            Thread.sleep(1500);
            sampler.stop(false);
            assertNull(source.getLog());

            SamplerData ownerData = exportData(plugin, sampler, null);
            assertEquals("owner", ownerData.getMetadata().getDataAggregator().getSampleGrouping());
            Map<String, ThreadNode> byOwner = nodesByName(ownerData);
            assertMostlyIn(byOwner.get("Owner #1"), "tickOne");
            assertMostlyIn(byOwner.get("Owner #2"), "tickTwo");
            assertMostlyIn(byOwner.get("Owner #3"), "tickSleep");
            assertMostlyIn(byOwner.get("Owner #4"), "tickLong");
            // thread 4 is only included if it was sampled before its tick started
            assertMostlyIn(byOwner.getOrDefault("Tick Thread (x3)", byOwner.get("Tick Thread (x4)")), "idle");
            assertEquals(5, byOwner.size());

            SamplerData parityData = exportData(plugin, sampler, TestSpanSource.Grouping.PARITY);
            assertEquals("parity", parityData.getMetadata().getDataAggregator().getSampleGrouping());
            Map<String, ThreadNode> byParity = nodesByName(parityData);
            assertEquals(3, byParity.size());
            assertEquals(total(byOwner.get("Owner #1")) + total(byOwner.get("Owner #3")), total(byParity.get("Odd")), 0.01);
            assertEquals(total(byOwner.get("Owner #2")) + total(byOwner.get("Owner #4")), total(byParity.get("Even")), 0.01);
        }
    }

    // the live viewer can be opened many times for the same profile, using different groupings
    @Test
    public void testExportWhileRunning(@TempDir Path directory) throws Exception {
        try (TestSparkPlugin plugin = new TestSparkPlugin(directory)) {
            TestSpanSource source = (TestSpanSource) plugin.platform().getSpanSource();
            start("Tick Thread #1", () -> {
                source.run(1, SpanSamplerTest::tickOne);
                source.run(2, SpanSamplerTest::tickTwo);
                source.run(3, SpanSamplerTest::tickSleep);
            });

            Sampler sampler = builder(SamplerType.JAVA).sampleGrouping(TestSpanSource.Grouping.OWNER).start(plugin.platform());
            Thread.sleep(500);

            Map<String, ThreadNode> byParity = export(plugin, sampler, TestSpanSource.Grouping.PARITY);
            assertTrue(byParity.keySet().containsAll(Arrays.asList("Odd", "Even")));

            Map<String, ThreadNode> byOwner = export(plugin, sampler, null);
            assertTrue(byOwner.keySet().containsAll(Arrays.asList("Owner #1", "Owner #2", "Owner #3")));
            assertMostlyIn(byOwner.get("Owner #2"), "tickTwo");

            Thread.sleep(500);
            sampler.stop(false);

            Map<String, ThreadNode> byOwnerAfter = export(plugin, sampler, TestSpanSource.Grouping.OWNER);
            assertMostlyIn(byOwnerAfter.get("Owner #2"), "tickTwo");
            assertTrue(total(byOwnerAfter.get("Owner #2")) > total(byOwner.get("Owner #2")));
        }
    }

    // slow ticks on one thread shouldn't affect whether samples from the others are included
    @Test
    public void testTicksOverWhenMultithreaded(@TempDir Path directory) throws Exception {
        assumeSupported(SamplerType.ASYNC);

        try (TestSparkPlugin plugin = createMultithreadedPlugin(directory)) {
            TestSpanSource source = (TestSpanSource) plugin.platform().getSpanSource();
            TestTickReporter reporter = (TestTickReporter) plugin.platform().getTickReporter();

            start("Tick Thread #1", () -> {
                reporter.run(() -> source.run(1, SpanSamplerTest::tickSlow));
                idle();
            });
            start("Tick Thread #2", () -> {
                reporter.run(() -> source.run(2, SpanSamplerTest::tickTwo));
                source.run(2, SpanSamplerTest::tickSlow); // not part of a tick
            });

            Sampler byThread = builder(SamplerType.ASYNC).threadGrouper(ThreadGrouper.BY_NAME).ticksOver(100, null).start(plugin.platform());
            Thread.sleep(1000);
            byThread.stop(false);

            Map<String, ThreadNode> nodes = export(plugin, byThread, null);
            assertEquals(Collections.singleton("Tick Thread #1"), nodes.keySet());
            assertMostlyIn(nodes.get("Tick Thread #1"), "tickSlow");
            assertEquals(0, timeIn(nodes.get("Tick Thread #1"), "idle"));

            Sampler byOwner = builder(SamplerType.ASYNC).sampleGrouping(TestSpanSource.Grouping.OWNER).ticksOver(100, null).start(plugin.platform());
            Thread.sleep(1000);
            byOwner.stop(false);

            nodes = export(plugin, byOwner, null);
            assertMostlyIn(nodes.get("Owner #1"), "tickSlow");
            assertFalse(nodes.containsKey("Owner #2"));
        }
    }

    @Test
    public void testTicksOverUnsupportedByJavaSampler(@TempDir Path directory) {
        try (TestSparkPlugin plugin = createMultithreadedPlugin(directory)) {
            SamplerBuilder builder = builder(SamplerType.JAVA).ticksOver(100, null);
            assertThrows(UnsupportedOperationException.class, () -> builder.start(plugin.platform()));
        }
    }

    @Test
    public void testLiveAllocationsUnsupported(@TempDir Path directory) {
        assumeSupported(SamplerType.ASYNC);

        try (TestSparkPlugin plugin = new TestSparkPlugin(directory)) {
            SamplerBuilder builder = builder(SamplerType.ASYNC)
                    .sampleGrouping(TestSpanSource.Grouping.OWNER)
                    .mode(SamplerMode.ALLOCATION)
                    .allocLiveOnly(true);

            Exception e = assertThrows(UnsupportedOperationException.class, () -> builder.start(plugin.platform()));
            assertEquals("Grouping by owner is not supported when only profiling live allocations.", e.getMessage());
            assertNull(((TestSpanSource) plugin.platform().getSpanSource()).getLog());
        }
    }

    static void assumeSupported(SamplerType type) {
        if (type == SamplerType.JAVA) {
            return;
        }
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT).replace(" ", "");
        assumeTrue(os.equals("linux") || os.equals("macosx"), "async profiler is only supported on Linux and macOS");
    }

    // each owner spends its time in a different method, so we can tell when a sample is given to the wrong one
    private static void tickOne() { spin(3); }
    private static void tickTwo() { spin(6); }
    private static void tickSlow() { spin(150); }
    private static void tickSleep() { sleep(10); }
    private static void tickLong() { sleep(60_000); }
    private static void idle() { sleep(5); }

    private static void spin(int millis) {
        long end = System.nanoTime() + millis * 1_000_000L;
        while (System.nanoTime() < end) {
            Math.sqrt(end);
        }
    }

    private static void sleep(int millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void start(String name, Runnable task) {
        Thread thread = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                task.run();
            }
        }, name);
        thread.setDaemon(true);
        thread.start();
        this.threads.add(thread);
    }

    private static SamplerBuilder builder(SamplerType type) {
        return new SamplerBuilder()
                .forceJavaSampler(type == SamplerType.JAVA)
                .threadDumper(new ThreadDumper.Wildcard(Collections.singleton("Tick Thread #*")))
                .threadGrouper(ThreadGrouper.BY_POOL)
                .samplingInterval(1);
    }

    private static SamplerData exportData(TestSparkPlugin plugin, Sampler sampler, SampleGrouping grouping) {
        return sampler.toProto(plugin.platform(), new Sampler.ExportProps()
                .creator(TestCommandSender.INSTANCE.toData())
                .sampleGrouping(grouping)
                .mergeStrategy(MergeStrategy.SAME_METHOD)
                .classSourceLookup(() -> ClassSourceLookup.create(plugin.platform())));
    }

    private static Map<String, ThreadNode> nodesByName(SamplerData data) {
        return data.getThreadsList().stream().collect(Collectors.toMap(ThreadNode::getName, Function.identity()));
    }

    private static Map<String, ThreadNode> export(TestSparkPlugin plugin, Sampler sampler, SampleGrouping grouping) {
        return nodesByName(exportData(plugin, sampler, grouping));
    }

    private static double total(ThreadNode node) {
        return node.getTimesList().stream().mapToDouble(d -> d).sum();
    }

    private static double timeIn(ThreadNode node, String method) {
        return node.getChildrenList().stream()
                .filter(child -> child.getMethodName().equals(method))
                .flatMap(child -> child.getTimesList().stream())
                .mapToDouble(d -> d)
                .sum();
    }

    private static void assertMostlyIn(ThreadNode node, String method) {
        double total = total(node);
        double ratio = timeIn(node, method) / total;
        assertTrue(total > 50, node.getName() + " total = " + total);
        assertTrue(ratio > 0.9, node.getName() + " ratio = " + ratio);
    }

    private static TestSparkPlugin createMultithreadedPlugin(Path directory) {
        return new TestSparkPlugin(directory) {
            @Override
            public TickReporter createTickReporter() {
                return new TestTickReporter();
            }
        };
    }

    private static final class TestTickReporter extends AbstractTickReporter {
        @Override
        public void start() {

        }

        @Override
        public void close() {

        }

        @Override
        public boolean isMultithreaded() {
            return true;
        }

        void run(Runnable tick) {
            long start = System.nanoTime();
            tick.run();
            onTick((System.nanoTime() - start) / 1_000_000d);
        }
    }

}
