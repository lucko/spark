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
import me.lucko.spark.common.sampler.group.SpanSource;
import me.lucko.spark.paper.region.grouping.RegionAreas;
import me.lucko.spark.paper.region.grouping.RegionGrouping;
import me.lucko.spark.paper.region.grouping.RegionInfo;
import me.lucko.spark.paper.region.grouping.RegionLineage;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Records the regions being ticked while a profiler is running.
 */
final class RegionSpanSession implements SpanSource.Session {

    /** The id used for the global region. The ids of other regions are never negative */
    static final long GLOBAL_REGION_ID = -1;

    private final RegionSpanSource source;
    private final SpanLog log;
    private final RegionLineage lineage = new RegionLineage();

    /** The regions which have ticked since the session started. The key is the region id */
    private final Map<Long, RegionInfo> regions = new ConcurrentHashMap<>();

    RegionSpanSession(RegionSpanSource source, SpanLog log) {
        this.source = source;
        this.log = log;
    }

    void onTickStart(long regionId, long startTime) {
        this.log.start(regionId, startTime);
    }

    void onTickEnd(long regionId, long startTime, long endTime) {
        this.log.end(endTime);
        this.lineage.recordTick(regionId, endTime - startTime);
    }

    void onSplit(long regionId, List<Long> intoRegionIds) {
        this.lineage.recordSplit(regionId, intoRegionIds);
    }

    void onMerge(long regionId, long intoRegionId) {
        this.lineage.recordMerge(regionId, intoRegionId);
    }

    boolean hasRegionInfo(long regionId) {
        return this.regions.containsKey(regionId);
    }

    void setRegionInfo(RegionInfo info) {
        this.regions.put(info.id(), info);
    }

    private RegionInfo getInfo(long regionId) {
        RegionInfo info = this.regions.get(regionId);
        return info != null ? info : RegionInfo.unknown(regionId);
    }

    @Override
    public void close() {
        this.source.stop(this);
    }

    @Override
    public Map<Long, String> getLabels(SampleGrouping grouping, Map<Long, Long> valueByRegionId) {
        Map<Long, String> labelByRegionId = new HashMap<>();

        switch ((RegionGrouping) grouping) {
            case REGION -> {
                Map<Long, Long> originByRegionId = this.lineage.getOrigins();
                for (Long regionId : valueByRegionId.keySet()) {
                    labelByRegionId.put(regionId, getInfo(originByRegionId.getOrDefault(regionId, regionId)).describe());
                }
            }
            case REGION_ID -> {
                for (Long regionId : valueByRegionId.keySet()) {
                    labelByRegionId.put(regionId, getInfo(regionId).describe());
                }
            }
            case AREA -> {
                // the busiest region is the center of each area
                List<RegionInfo> busiestFirst = valueByRegionId.entrySet().stream()
                        .sorted(Map.Entry.<Long, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                        .map(entry -> getInfo(entry.getKey()))
                        .toList();
                labelByRegionId.putAll(RegionAreas.getLabels(busiestFirst));
            }
            case WORLD -> {
                for (Long regionId : valueByRegionId.keySet()) {
                    labelByRegionId.put(regionId, getInfo(regionId).world());
                }
            }
        }

        labelByRegionId.computeIfPresent(GLOBAL_REGION_ID, (regionId, label) -> "Global region");
        return labelByRegionId;
    }

}
