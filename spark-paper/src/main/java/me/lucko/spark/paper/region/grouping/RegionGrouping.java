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

import me.lucko.spark.common.sampler.group.SampleGrouping;

/**
 * The ways in which a profile can be grouped by region.
 */
public enum RegionGrouping implements SampleGrouping {

    /**
     * One entry for each region, following the same region as it splits and merges.
     *
     * @see RegionLineage
     */
    REGION("region"),

    /**
     * One entry for each region id, even if the region only existed for a short time
     */
    REGION_ID("region-id"),

    /**
     * One entry for each group of nearby regions.
     *
     * @see RegionAreas
     */
    AREA("area"),

    /**
     * One entry for each world
     */
    WORLD("world");

    private final String id;

    RegionGrouping(String id) {
        this.id = id;
    }

    @Override
    public String id() {
        return this.id;
    }

}
