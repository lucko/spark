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

import me.lucko.spark.common.sampler.java.MergeStrategy;
import me.lucko.spark.common.sampler.source.ClassSourceLookup;
import me.lucko.spark.proto.SparkSamplerProtos;
import me.lucko.spark.test.TestClass2;
import me.lucko.spark.test.plugin.TestCommandSender;
import me.lucko.spark.test.plugin.TestSparkPlugin;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class SamplerTest {

    @ParameterizedTest
    @EnumSource
    public void testSampler(SamplerType samplerType, @TempDir Path directory) throws ExecutionException, InterruptedException, TimeoutException {
        if (samplerType == SamplerType.ASYNC) {
            String os = System.getProperty("os.name").toLowerCase(Locale.ROOT).replace(" ", "");
            assumeTrue(os.equals("linux") || os.equals("macosx"), "async profiler is only supported on Linux and macOS");
        }

        Thread thread = new Thread(new TestClass2(), "Test Thread");
        thread.start();

        try (TestSparkPlugin plugin = new TestSparkPlugin(directory)) {
            Sampler sampler = new SamplerBuilder()
                    .threadDumper(new ThreadDumper.Specific(thread))
                    .threadGrouper(ThreadGrouper.BY_POOL)
                    .samplingInterval(5)
                    .forceJavaSampler(samplerType == SamplerType.JAVA)
                    .completeAfter(5, TimeUnit.SECONDS)
                    .start(plugin.platform());

            String libraryVersion = sampler.getLibraryVersion();
            if (samplerType == SamplerType.ASYNC) {
                assertNotNull(libraryVersion);
                System.out.println("Using async profiler version: " + libraryVersion);
            } else {
                assertNull(libraryVersion);
            }

            assertInstanceOf(samplerType.implClass(), sampler);
            assertEquals(samplerType, sampler.getType());

            assertNotEquals(-1, sampler.getAutoEndTime());
            sampler.getFuture().get(30, TimeUnit.SECONDS);

            Sampler.ExportProps exportProps = new Sampler.ExportProps()
                    .creator(TestCommandSender.INSTANCE.toData())
                    .classSourceLookup(() -> ClassSourceLookup.create(plugin.platform()));

            if (samplerType == SamplerType.JAVA) {
                exportProps.mergeStrategy(MergeStrategy.SAME_METHOD);
            }

            SparkSamplerProtos.SamplerData proto = sampler.toProto(plugin.platform(), exportProps);
            assertNotNull(proto);

            SparkSamplerProtos.SamplerDataDictionary dictionary = proto.getDictionary();

            List<SparkSamplerProtos.ThreadNode> threads = proto.getThreadsList();
            assertEquals(1, threads.size());

            SparkSamplerProtos.ThreadNode protoThread = threads.get(0);
            assertEquals("Test Thread", protoThread.getName());

            assertTrue(protoThread.getStackTraceNodesList().stream().anyMatch(n ->
                    dictionary.getClassNames(n.getClassNameId()).equals("me.lucko.spark.test.TestClass2") && dictionary.getMethodNames(n.getMethodNameId()).equals("test"))
            );
            assertTrue(protoThread.getStackTraceNodesList().stream().anyMatch(n ->
                    dictionary.getClassNames(n.getClassNameId()).equals("me.lucko.spark.test.TestClass2") && dictionary.getMethodNames(n.getMethodNameId()).equals("testA"))
            );
            assertTrue(protoThread.getStackTraceNodesList().stream().anyMatch(n ->
                    dictionary.getClassNames(n.getClassNameId()).equals("me.lucko.spark.test.TestClass2") && dictionary.getMethodNames(n.getMethodNameId()).equals("testB"))
            );

            SparkSamplerProtos.SourceMap sourceMap = proto.getSourceMap();

            // check class sources
            assertEquals(1, sourceMap.getClassesCount());
            SparkSamplerProtos.SourceMap.ClassEntry classEntry = sourceMap.getClasses(0);
            assertEquals("me.lucko.spark.test.TestClass2", dictionary.getClassNames(classEntry.getClassNameId()));
            assertEquals("test2", dictionary.getSources(classEntry.getSourceId()));

            // check method sources
            if (samplerType == SamplerType.ASYNC) {
                assertEquals(2, sourceMap.getMethodCallsCount());
                List<SparkSamplerProtos.SourceMap.MethodCallEntry> methodCallEntries = sourceMap.getMethodCallsList();
                for (SparkSamplerProtos.SourceMap.MethodCallEntry methodCallEntry : methodCallEntries) {
                    assertEquals("me.lucko.spark.test.TestClass2", dictionary.getClassNames(methodCallEntry.getClassNameId()));
                    String methodName = dictionary.getMethodNames(methodCallEntry.getMethodNameId());
                    assertTrue(methodName.equals("testA") || methodName.equals("testB"));
                    assertEquals("()V", dictionary.getMethodDescriptions(methodCallEntry.getMethodDescriptionId()));

                    if (methodName.equals("testA")) {
                        assertEquals("test2_A", dictionary.getSources(methodCallEntry.getSourceId()));
                    } else if (methodName.equals("testB")) {
                        assertEquals("test2_B", dictionary.getSources(methodCallEntry.getSourceId()));
                    }
                }
            } else {
                assertEquals(0, sourceMap.getMethodCallsCount());
            }

            // check line sources
            if (samplerType == SamplerType.JAVA) {
                assertEquals(2, sourceMap.getMethodCallsByLineCount());
                List<SparkSamplerProtos.SourceMap.MethodCallByLineEntry> methodCallsByLine = sourceMap.getMethodCallsByLineList();
                for (SparkSamplerProtos.SourceMap.MethodCallByLineEntry methodCallByLineEntry : methodCallsByLine) {
                    assertEquals("me.lucko.spark.test.TestClass2", dictionary.getClassNames(methodCallByLineEntry.getClassNameId()));
                    int lineNumber = methodCallByLineEntry.getLineNumber();
                    assertTrue(lineNumber == 45 || lineNumber == 49);

                    if (lineNumber == 45) {
                        assertEquals("test2_A", dictionary.getSources(methodCallByLineEntry.getSourceId()));
                    } else if (lineNumber == 49) {
                        assertEquals("test2_B", dictionary.getSources(methodCallByLineEntry.getSourceId()));
                    }
                }
            } else {
                assertEquals(0, sourceMap.getMethodCallsByLineCount());
            }
        }
    }

}
