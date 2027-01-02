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

import com.google.common.collect.ImmutableSet;
import me.lucko.spark.common.sampler.java.MergeStrategy;
import me.lucko.spark.common.sampler.source.ClassSourceLookup;
import me.lucko.spark.proto.SparkSamplerProtos;
import me.lucko.spark.test.plugin.TestCommandSender;
import me.lucko.spark.test.plugin.TestSparkPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

public class ThreadFilterSamplerTest {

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
    public void testWildcard(SamplerType samplerType, @TempDir Path directory) throws Exception {
        SpanSamplerTest.assumeSupported(samplerType);

        try (TestSparkPlugin plugin = new TestSparkPlugin(directory)) {
            spin("Wildcard Worker #1");
            spin("Other Worker #1");
            spin("Exact, Worker #1");
            spin("Exact, Worker #2");

            Sampler sampler = new SamplerBuilder()
                    .threadDumper(new ThreadDumper.Wildcard(ImmutableSet.of("Wildcard Worker #*", "exact, worker #1")))
                    .threadGrouper(ThreadGrouper.BY_NAME)
                    .samplingInterval(4)
                    .forceJavaSampler(samplerType == SamplerType.JAVA)
                    .start(plugin.platform());
            assertInstanceOf(samplerType.implClass(), sampler);

            // started after the profiler
            spin("Wildcard Worker #2");
            Thread.sleep(1000);
            sampler.stop(false);

            SparkSamplerProtos.SamplerData proto = sampler.toProto(plugin.platform(), new Sampler.ExportProps()
                    .creator(TestCommandSender.INSTANCE.toData())
                    .mergeStrategy(MergeStrategy.SAME_METHOD)
                    .classSourceLookup(() -> ClassSourceLookup.create(plugin.platform())));

            Set<String> threadNames = proto.getThreadsList().stream()
                    .map(SparkSamplerProtos.ThreadNode::getName)
                    .collect(Collectors.toSet());
            assertEquals(ImmutableSet.of("Wildcard Worker #1", "Wildcard Worker #2", "Exact, Worker #1"), threadNames);
        }
    }

    private void spin(String name) {
        Thread thread = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                Math.sqrt(System.nanoTime());
            }
        }, name);
        thread.setDaemon(true);
        thread.start();
        this.threads.add(thread);
    }

}
