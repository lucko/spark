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

package me.lucko.spark.paper.region.grouping;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class RegionLineageTest {

    private final RegionLineage lineage = new RegionLineage();

    private void split(long regionId, Long... into) {
        this.lineage.recordSplit(regionId, List.of(into));
    }

    @Test
    public void testNoEvents() {
        this.lineage.recordTick(1, 100);
        assertEquals(Map.of(), this.lineage.getOrigins());
    }

    @Test
    public void testSplit() {
        this.lineage.recordTick(1, 100);
        split(1, 2L, 3L);
        this.lineage.recordTick(2, 10);
        this.lineage.recordTick(3, 50);

        // only the busiest gets the identity
        assertEquals(Map.of(3L, 1L), this.lineage.getOrigins());
    }

    @Test
    public void testRepeatedSplit() {
        this.lineage.recordTick(1, 100);
        split(1, 2L, 3L);
        this.lineage.recordTick(2, 10);
        this.lineage.recordTick(3, 50);
        split(3, 4L, 5L);
        this.lineage.recordTick(4, 50);
        this.lineage.recordTick(5, 10);

        assertEquals(Map.of(3L, 1L, 4L, 1L), this.lineage.getOrigins());
    }

    @Test
    public void testSplitAgainStraightAway() {
        // 3 barely ticked before splitting again, but what it became is busier than 2
        this.lineage.recordTick(1, 100);
        split(1, 2L, 3L);
        this.lineage.recordTick(2, 10);
        this.lineage.recordTick(3, 1);
        split(3, 4L, 5L);
        this.lineage.recordTick(4, 50);

        assertEquals(Map.of(3L, 1L, 4L, 1L), this.lineage.getOrigins());
    }

    @Test
    public void testMergeIntoQuieterRegion() {
        this.lineage.recordTick(1, 100);
        this.lineage.recordTick(2, 10);
        this.lineage.recordMerge(1, 2);
        // doesn't matter how busy it gets afterwards
        this.lineage.recordTick(2, 1000);

        assertEquals(Map.of(2L, 1L), this.lineage.getOrigins());
    }

    @Test
    public void testMergeIntoBusierRegion() {
        this.lineage.recordTick(1, 10);
        this.lineage.recordTick(2, 100);
        this.lineage.recordMerge(1, 2);

        assertEquals(Map.of(), this.lineage.getOrigins());
    }

    @Test
    public void testSplitThenMerge() {
        // somebody leaves spawn (1), which becomes 2, and wanders into another region (4)
        this.lineage.recordTick(1, 1000);
        split(1, 2L, 3L);
        this.lineage.recordTick(2, 50);
        this.lineage.recordTick(3, 5);
        this.lineage.recordTick(4, 100);
        this.lineage.recordMerge(3, 4);

        assertEquals(Map.of(2L, 1L), this.lineage.getOrigins());

        // spawn hasn't been ticking as 2 for very long, but everything before the split counts too
        this.lineage.recordMerge(2, 4);
        assertEquals(Map.of(2L, 1L, 4L, 1L), this.lineage.getOrigins());
    }

}
