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

import io.papermc.paper.threadedregions.ThreadedRegionizer.ThreadedRegion;
import io.papermc.paper.threadedregions.TickRegions.TickRegionData;
import me.lucko.spark.common.sampler.group.SampleGrouping;
import me.lucko.spark.common.sampler.group.SpanLog;
import me.lucko.spark.common.sampler.group.SpanSource;
import me.lucko.spark.paper.region.grouping.RegionGrouping;
import me.lucko.spark.paper.region.grouping.RegionInfo;
import net.minecraft.world.level.ChunkPos;

import java.util.List;
import java.util.concurrent.Executor;

/**
 * Allows profiles to be grouped by region.
 *
 * <p>The owner id of each span is the id of the region.</p>
 */
public class RegionSpanSource implements SpanSource {

    private final Executor asyncExecutor;

    /** The session to report to, or null if there isn't one */
    private volatile RegionSpanSession session;

    public RegionSpanSource(Executor asyncExecutor) {
        this.asyncExecutor = asyncExecutor;
    }

    @Override
    public List<SampleGrouping> supportedSampleGroupings() {
        return List.of(RegionGrouping.values());
    }

    @Override
    public synchronized Session start(SpanLog log) {
        RegionSpanSession session = new RegionSpanSession(this, log);
        this.session = session;
        return session;
    }

    synchronized void stop(RegionSpanSession session) {
        if (this.session == session) {
            this.session = null;
        }
    }

    RegionSpanSession getSession() {
        return this.session;
    }

    public void onTickStart(TickRegionData region, long startTime) {
        RegionSpanSession session = this.session;
        if (session != null) {
            long regionId = getRegionId(region);
            session.onTickStart(regionId, startTime);

            if (region != null && !session.hasRegionInfo(regionId)) {
                locate(session, region);
            }
        }
    }

    public void onTickEnd(TickRegionData region, long startTime, long endTime) {
        RegionSpanSession session = this.session;
        if (session != null) {
            session.onTickEnd(getRegionId(region), startTime, endTime);
        }
    }

    public void onSplit(ThreadedRegion<?, ?> region, List<? extends ThreadedRegion<?, ?>> into) {
        RegionSpanSession session = this.session;
        if (session != null) {
            session.onSplit(region.id, into.stream().map(newRegion -> newRegion.id).toList());
        }
    }

    public void onMerge(ThreadedRegion<?, ?> region, ThreadedRegion<?, ?> into) {
        RegionSpanSession session = this.session;
        if (session != null) {
            session.onMerge(region.id, into.id);
        }
    }

    private static long getRegionId(TickRegionData region) {
        // TickRegionData#id is different to the id shown to users
        return region == null ? RegionSpanSession.GLOBAL_REGION_ID : region.region.id;
    }

    /** Finds where a region is. Only done once, so the labels don't change while viewing a live profile */
    private void locate(RegionSpanSession session, TickRegionData region) {
        RegionInfo info = new RegionInfo(region.region.id, region.world.getWorld().getName(), null);
        session.setRegionInfo(info);

        // finding the center is too slow to do while ticking
        this.asyncExecutor.execute(() -> {
            ChunkPos center = region.region.getCenterChunk();
            if (center != null) { // null if the region no longer exists
                session.setRegionInfo(info.withCenter(center.getMinBlockX(), center.getMinBlockZ()));
            }
        });
    }

}
