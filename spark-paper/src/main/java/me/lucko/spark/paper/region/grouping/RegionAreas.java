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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Combines regions which are near to each other.
 *
 * <p>Only used for {@link RegionGrouping#AREA}.</p>
 */
public enum RegionAreas {
    ;

    /** Regions within this distance (in blocks) are considered to be in the same area */
    private static final int RADIUS = 512;

    /**
     * Gets a label for the area which each region is in.
     *
     * @param regions the regions. Those which come first are used as the centers of the areas
     * @return the label for each region. The key is the region id
     */
    public static Map<Long, String> getLabels(List<RegionInfo> regions) {
        List<RegionInfo> areas = new ArrayList<>(); // the region at the center of each area
        Map<Long, String> labelByRegionId = new HashMap<>();

        for (RegionInfo region : regions) {
            if (region.center() == null) {
                labelByRegionId.put(region.id(), "Unknown area - " + region.world());
                continue;
            }

            RegionInfo area = areas.stream().filter(other -> isNear(region, other)).findFirst().orElse(null);
            if (area == null) {
                area = region;
                areas.add(area);
            }
            labelByRegionId.put(region.id(), "Area - " + area.describeLocation());
        }

        return labelByRegionId;
    }

    private static boolean isNear(RegionInfo a, RegionInfo b) {
        return a.world().equals(b.world()) &&
                Math.hypot(a.center().x() - b.center().x(), a.center().z() - b.center().z()) <= RADIUS;
    }

}
