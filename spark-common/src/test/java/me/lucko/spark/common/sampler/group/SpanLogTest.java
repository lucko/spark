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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

public class SpanLogTest {
    private static final long THREAD = Thread.currentThread().getId();

    private final SpanLog log = new SpanLog();

    private void span(long ownerId, long start, long end) {
        this.log.start(ownerId, start);
        this.log.end(end);
    }

    private void assertOwner(long expected, long time) {
        assertEquals(expected, this.log.getOwner(THREAD, time));
    }

    private void assertNoOwner(long time) {
        assertNull(this.log.getOwner(THREAD, time));
    }

    @Test
    public void testEmpty() {
        assertNoOwner(0);
        this.log.prune(10);
        assertNoOwner(0);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -50, Long.MAX_VALUE - 50}) // nanoTime can be negative, or overflow
    public void testLookup(long offset) {
        span(1, offset, offset + 10);
        span(2, offset + 20, offset + 30);
        span(3, offset + 30, offset + 100); // straight after
        span(-1, offset + 100, offset + 110);

        assertNoOwner(offset - 1);
        assertOwner(1, offset);
        assertOwner(1, offset + 9);
        assertNoOwner(offset + 10);
        assertNoOwner(offset + 19);
        assertOwner(2, offset + 20);
        assertOwner(3, offset + 30);
        assertOwner(3, offset + 99);
        assertOwner(-1, offset + 100);
        assertNoOwner(offset + 110);
        assertOwner(1, offset + 5); // doesn't need to be in order
    }

    @Test
    public void testSpanInProgress() {
        this.log.start(1, 10);
        assertNoOwner(9);
        assertOwner(1, 1000);
        this.log.end(20);
        assertNoOwner(1000);
    }

    @Test
    public void testStartMissed() {
        // started before the profiler did
        this.log.end(10);
        span(1, 20, 30);
        assertNoOwner(5);
        assertNoOwner(15);
        assertOwner(1, 25);
    }

    @Test
    public void testManySpansAndPrune() {
        int count = 5000;
        for (int i = 0; i < count; i++) {
            span(i, i * 10, i * 10 + 5);
        }
        for (int i = 0; i < count; i++) {
            assertOwner(i, i * 10 + 2);
            assertNoOwner(i * 10 + 7);
        }

        // in the middle of a span, which needs to be kept
        this.log.prune(30_002);
        assertNoOwner(29_992);
        for (int i = 3000; i < count; i++) {
            assertOwner(i, i * 10 + 2);
        }

        // a span which is still in progress is kept too
        this.log.start(-1, 100_000);
        this.log.prune(200_000);
        assertOwner(-1, 200_001);
        this.log.end(200_002);
        assertNoOwner(200_002);
    }

    @Test
    public void testThreadsAreSeparate() throws InterruptedException {
        Thread other = new Thread(() -> this.log.start(2, 0));
        other.start();
        other.join();
        span(1, 0, 10);

        assertOwner(1, 5);
        assertEquals(2, this.log.getOwner(other.getId(), 5));
        assertNull(this.log.getOwner(0, 5)); // not a java thread
    }

}
