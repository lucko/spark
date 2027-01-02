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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Collections;
import java.util.Set;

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
        Thread thread = new Thread(() -> {
            try {
                Thread.sleep(100_000);
            } catch (InterruptedException e) {
                // ignore
            }
        }, "test-thread-1");
        thread.start();

        ThreadDumper.Specific specific = new ThreadDumper.Specific(thread);

        assertTrue(specific.isThreadIncluded(thread.getId(), "test-thread-1"));

        Set<Thread> threads = specific.getThreads();
        assertEquals(1, threads.size());
        assertTrue(threads.contains(thread));

        Set<String> threadNames = specific.getThreadNames();
        assertEquals(1, threadNames.size());
        assertTrue(threadNames.contains("test-thread-1"));

        thread.interrupt();
    }

    @Test
    public void testRegex() {
        ThreadDumper.Regex regex = new ThreadDumper.Regex(Collections.singleton("test-thread-.*"));

        assertTrue(regex.isThreadIncluded(1, "test-thread-1"));
        assertTrue(regex.isThreadIncluded(2, "test-thread-2"));
        assertTrue(regex.isThreadIncluded(3, "test-thread-3"));
        assertTrue(regex.isThreadIncluded(4, "test-thread-4"));

        assertFalse(regex.isThreadIncluded(5, "other-thread"));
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
            "*-1, test-10, false",
            // contains
            "*st-*, test-1, true",
            "*st-*, other, false",
            // only the first and last characters are special
            "t*t-1, test-1, false",
            "t*t-1, t*t-1, true",
            "test.1, test-1, false",
            "*, anything, true",
    })
    public void testWildcard(String pattern, String threadName, boolean expected) {
        ThreadDumper.Wildcard wildcard = ThreadDumper.Wildcard.of(Collections.singleton(pattern));
        assertEquals(expected, wildcard.isThreadIncluded(1, threadName));
        assertEquals(Collections.singletonList("ithread=" + pattern), wildcard.getAsyncProfilerArguments());
    }

    @Test
    public void testWildcardInvalid() {
        assertThrows(IllegalArgumentException.class, () -> ThreadDumper.Wildcard.of(Collections.emptySet()));
        assertThrows(IllegalArgumentException.class, () -> ThreadDumper.Wildcard.of(Collections.singleton("")));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "a,file=b | ithread=a*",
            "*a,b* | ithread=*a*",
            "a*,b | ithread=a**",
            ",a | ithread=*",
    })
    public void testWildcardComma(String name, String argument) {
        ThreadDumper.Wildcard wildcard = ThreadDumper.Wildcard.of(Collections.singleton(name));
        assertEquals(Collections.singletonList(argument), wildcard.getAsyncProfilerArguments());
        assertTrue(wildcard.isThreadIncluded(1, name));
        assertFalse(wildcard.isThreadIncluded(1, "a"));
    }

    @Test
    public void testWildcardMatchesCaseOfRunningThreads() {
        Thread thread = Thread.currentThread();
        String originalName = thread.getName();
        thread.setName("Wildcard Case Test");
        try {
            ThreadDumper.Wildcard wildcard = ThreadDumper.Wildcard.of(Collections.singleton("wildcard case TEST"));
            assertTrue(wildcard.isThreadIncluded(thread.getId(), "Wildcard Case Test"));
            assertEquals(Collections.singletonList("ithread=Wildcard Case Test"), wildcard.getAsyncProfilerArguments());
        } finally {
            thread.setName(originalName);
        }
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
