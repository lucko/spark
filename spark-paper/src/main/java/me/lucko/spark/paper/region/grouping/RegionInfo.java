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

/**
 * Describes a region.
 *
 * @param id the region id
 * @param world the name of the world
 * @param center the center of the region, or null if unknown
 */
public record RegionInfo(long id, String world, Center center) {

    public static RegionInfo unknown(long id) {
        return new RegionInfo(id, "Unknown world", null);
    }

    public RegionInfo withCenter(int x, int z) {
        return new RegionInfo(this.id, this.world, new Center(x, z));
    }

    public String describe() {
        return "Region #" + this.id + " - " + describeLocation();
    }

    public String describeLocation() {
        return this.center == null ? this.world : this.world + " (" + this.center.x() + ", " + this.center.z() + ")";
    }

    /** The center of a region, in block coordinates */
    public record Center(int x, int z) {

    }

}
