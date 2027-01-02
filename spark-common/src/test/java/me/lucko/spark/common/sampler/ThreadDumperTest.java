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

import me.lucko.spark.proto.SparkSamplerProtos.SamplerMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ThreadDumperTest {

    @Test
    public void testAll() {
        assertTrue(ThreadDumper.ALL.isThreadIncluded(1, "test"));
        assertTrue(ThreadDumper.ALL.isThreadIncluded(2, "test2"));
    }

    @Test
    public void testSpecific() {
        Thread thread = new Thread(() -> {}, "test-thread-1");
        ThreadDumper.Specific specific = new ThreadDumper.Specific(thread);

        assertTrue(specific.isThreadIncluded(thread.getId(), "test-thread-1"));
        assertTrue(specific.isThreadIncluded(0, "Test-Thread-1"));
        assertFalse(specific.isThreadIncluded(0, "test-thread-2"));
        assertEquals(Collections.singleton(thread), specific.getAsyncProfilerThreads());
    }

    @Test
    public void testRegex() {
        ThreadDumper.Regex regex = new ThreadDumper.Regex(Collections.singleton("test-thread-.*"));

        assertTrue(regex.isThreadIncluded(1, "test-thread-1"));
        assertTrue(regex.isThreadIncluded(2, "test-thread-2"));
        assertTrue(regex.isThreadIncluded(3, "Test-Thread-3"));

        assertFalse(regex.isThreadIncluded(4, "other-thread"));
        assertFalse(regex.isThreadIncluded(5, "a test-thread-5"));
    }

    @Test
    public void testRegexNativeThreads() {
        ThreadDumper.Regex regex = new ThreadDumper.Regex(Collections.singleton("test-thread-.*"));

        // all native threads have an id of 0
        assertTrue(regex.isThreadIncluded(0, "test-thread-1"));
        assertFalse(regex.isThreadIncluded(0, "other-thread"));
    }

    @ParameterizedTest
    @CsvSource({
            // equals
            "test-1, test-1, true",
            "test-1, test-10, false",
            "test-1, Test-1, false",
            // starts with
            "test-*, test-1, true",
            "test-*, test-, true",
            "test-*, a test-1, false",
            // ends with
            "*-1, test-1, true",
            "*-1, -1, true",
            "*-1, test-10, false",
            // contains
            "*st-*, test-1, true",
            "*st-*, st-, true",
            "*st-*, other, false",
            // everything
            "*, anything, true",
            "**, anything, true",
            // only the first and last characters are special
            "t*t-1, test-1, false",
            "t*t-1, t*t-1, true",
            "test.1, test-1, false",
            "a**, a*b, true",
            "a**, ab, false",
            "(test) [1]*, (test) [1] 2, true",
            "a\\Eb*, a\\Ebc, true",
            "key=value, key=value, true",
            "test*, 'test\n1', true",
    })
    public void testWildcard(String pattern, String threadName, boolean expected) {
        ThreadDumper.Wildcard wildcard = new ThreadDumper.Wildcard(Collections.singleton(pattern));
        assertEquals(expected, wildcard.isThreadIncluded(1, threadName));
        assertEquals(Collections.singletonList("ithread=" + pattern), wildcard.getAsyncProfilerArguments());
    }

    @Test
    public void testWildcardInvalid() {
        assertThrows(IllegalArgumentException.class, () -> new ThreadDumper.Wildcard(Collections.emptySet()));
        assertThrows(IllegalArgumentException.class, () -> new ThreadDumper.Wildcard(Collections.singleton("")));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "a,file=b | a,file=b | ithread=a*",
            "*a,b* | xa,bc | ithread=*a*",
            "a*,b | a*,b | ithread=a**",
            ",a | ,a | ithread=*",
    })
    public void testWildcardComma(String pattern, String threadName, String argument) {
        ThreadDumper.Wildcard wildcard = new ThreadDumper.Wildcard(Collections.singleton(pattern));
        assertEquals(Collections.singletonList(argument), wildcard.getAsyncProfilerArguments());
        assertTrue(wildcard.isThreadIncluded(1, threadName));

        // async-profiler includes more than it should, so the rest need to be excluded afterwards
        assertFalse(wildcard.isThreadIncluded(1, "a"));
        assertFalse(wildcard.isThreadIncluded(1, "a,other"));
    }

    @Test
    public void testWildcardMatchesCaseOfRunningThreads() {
        Thread thread = Thread.currentThread();
        String originalName = thread.getName();
        thread.setName("Wildcard Case Test");
        try {
            ThreadDumper.Wildcard wildcard = new ThreadDumper.Wildcard(Collections.singleton("wildcard case TEST"));
            assertTrue(wildcard.isThreadIncluded(thread.getId(), "Wildcard Case Test"));
            assertEquals(Collections.singletonList("ithread=Wildcard Case Test"), wildcard.getAsyncProfilerArguments());
        } finally {
            thread.setName(originalName);
        }
    }

    @Test
    public void testMetadata() {
        SamplerMetadata.ThreadDumper wildcard = new ThreadDumper.Wildcard(Collections.singleton("test-*")).getMetadata();
        assertEquals(SamplerMetadata.ThreadDumper.Type.WILDCARD, wildcard.getType());
        assertEquals(Collections.singletonList("test-*"), wildcard.getPatternsList());

        SamplerMetadata.ThreadDumper regex = new ThreadDumper.Regex(Collections.singleton("test-.*")).getMetadata();
        assertEquals(SamplerMetadata.ThreadDumper.Type.REGEX, regex.getType());
        assertEquals(Collections.singletonList("test-.*"), regex.getPatternsList());
    }

    @Test
    public void testConfigSetting() {
        assertNull(ThreadDumper.parseConfigSetting("default"));
        assertNull(ThreadDumper.parseConfigSetting(" ,"));
        assertSame(ThreadDumper.ALL, ThreadDumper.parseConfigSetting("all"));

        ThreadDumper dumper = ThreadDumper.parseConfigSetting("Thread A, Thread B*");
        assertTrue(dumper.isThreadIncluded(1, "Thread A"));
        assertTrue(dumper.isThreadIncluded(1, "Thread B1"));
        assertFalse(dumper.isThreadIncluded(1, "Thread A1"));
    }

}
