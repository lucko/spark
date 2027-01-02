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

package me.lucko.spark.paper.region;

import me.lucko.spark.common.sampler.group.SampleGrouping;
import me.lucko.spark.common.sampler.group.SpanLog;
import me.lucko.spark.paper.region.grouping.RegionGrouping;
import me.lucko.spark.paper.region.grouping.RegionInfo;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

public class RegionSpanSessionTest {
    private static final long GLOBAL = RegionSpanSession.GLOBAL_REGION_ID;

    private final RegionSpanSource source = new RegionSpanSource(Runnable::run);
    private final SpanLog log = new SpanLog();
    private final RegionSpanSession session = (RegionSpanSession) this.source.start(this.log);

    private void tick(long regionId, long startTime, long endTime) {
        this.session.onTickStart(regionId, startTime);
        this.session.onTickEnd(regionId, startTime, endTime);
    }

    private Long ownerAt(long time) {
        return this.log.getOwner(Thread.currentThread().threadId(), time);
    }

    @Test
    public void testGroupings() {
        this.session.setRegionInfo(new RegionInfo(1, "world", null).withCenter(0, 0));
        this.session.setRegionInfo(new RegionInfo(2, "world", null).withCenter(320, 320));
        this.session.setRegionInfo(new RegionInfo(3, "world", null).withCenter(10240, 0));
        this.session.setRegionInfo(new RegionInfo(4, "world_nether", null).withCenter(0, 0));

        // region id -> sampled value
        Map<Long, Long> valueByRegionId = Map.of(
                GLOBAL, 5L,
                1L, 100L,
                2L, 200L,
                3L, 300L,
                4L, 50L
        );

        Map<Long, String> byRegionId = this.session.getLabels(RegionGrouping.REGION_ID, valueByRegionId);
        assertEquals(Map.of(
                GLOBAL, "Global region",
                1L, "Region #1 - world (0, 0)",
                2L, "Region #2 - world (320, 320)",
                3L, "Region #3 - world (10240, 0)",
                4L, "Region #4 - world_nether (0, 0)"
        ), byRegionId);
        assertEquals(byRegionId, this.session.getLabels(RegionGrouping.REGION, valueByRegionId));

        assertEquals(Map.of(
                GLOBAL, "Global region",
                1L, "Area - world (320, 320)", // 2 is the busiest
                2L, "Area - world (320, 320)",
                3L, "Area - world (10240, 0)",
                4L, "Area - world_nether (0, 0)"
        ), this.session.getLabels(RegionGrouping.AREA, valueByRegionId));

        assertEquals(Map.of(
                GLOBAL, "Global region",
                1L, "world",
                2L, "world",
                3L, "world",
                4L, "world_nether"
        ), this.session.getLabels(RegionGrouping.WORLD, valueByRegionId));

        // every grouping that we say is supported must work
        for (SampleGrouping grouping : this.source.supportedSampleGroupings()) {
            assertEquals(valueByRegionId.keySet(), this.session.getLabels(grouping, valueByRegionId).keySet());
        }
    }

    @Test
    public void testSplitThenMerge() {
        this.session.setRegionInfo(new RegionInfo(1, "world", null).withCenter(0, 0));
        this.session.setRegionInfo(new RegionInfo(2, "world", null).withCenter(16, 16));
        this.session.setRegionInfo(new RegionInfo(3, "world", null)); // merged before it could be located
        this.session.setRegionInfo(new RegionInfo(4, "world", null).withCenter(16000, 16000));

        tick(1, 0, 1000);
        tick(4, 1000, 1400);
        this.session.onSplit(1, List.of(2L, 3L));
        tick(2, 1400, 1900);
        tick(3, 1900, 2000);
        this.session.onMerge(3, 4);

        // region id -> sampled value
        Map<Long, Long> valueByRegionId = Map.of(
                1L, 1000L,
                2L, 500L,
                3L, 100L,
                4L, 400L
        );
        assertEquals(Map.of(
                1L, "Region #1 - world (0, 0)",
                2L, "Region #1 - world (0, 0)",
                3L, "Region #3 - world",
                4L, "Region #4 - world (16000, 16000)"
        ), this.session.getLabels(RegionGrouping.REGION, valueByRegionId));
        assertEquals("Unknown area - world", this.session.getLabels(RegionGrouping.AREA, valueByRegionId).get(3L));
        assertEquals("world", this.session.getLabels(RegionGrouping.WORLD, valueByRegionId).get(3L));
    }

    @Test
    public void testRecordsTicks() {
        tick(2, 10, 20);
        tick(GLOBAL, 20, 30);

        assertNull(ownerAt(5));
        assertEquals(2, ownerAt(15));
        assertEquals(GLOBAL, ownerAt(25));
        assertNull(ownerAt(35));
    }

    @Test
    public void testClosingOldSessionDoesntAffectNewOne() {
        SpanLog newLog = new SpanLog();
        RegionSpanSession newSession = (RegionSpanSession) this.source.start(newLog);
        this.session.close();
        assertSame(newSession, this.source.getSession());
        newSession.close();
        assertNull(this.source.getSession());
    }

}
