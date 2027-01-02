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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * Keeps track of how regions have split and merged, in order to follow the same region over time.
 *
 * <p>Only used for {@link RegionGrouping#REGION}.</p>
 *
 * <p>The busiest region keeps the original identity after a split or merge, so spawn is still the same
 * region after somebody wanders off.</p>
 */
public final class RegionLineage {

    /** The total time spent ticking each region, in nanoseconds. The key is the region id */
    private final Map<Long, LongAdder> busyTimes = new ConcurrentHashMap<>();

    /** The splits and merges which have happened, in order. Guarded by itself */
    private final List<Event> events = new ArrayList<>();

    public void recordTick(long regionId, long duration) {
        LongAdder busyTime = this.busyTimes.get(regionId); // fast path
        if (busyTime == null) {
            busyTime = this.busyTimes.computeIfAbsent(regionId, k -> new LongAdder());
        }
        busyTime.add(duration);
    }

    public void recordSplit(long regionId, List<Long> into) {
        synchronized (this.events) {
            this.events.add(new Event.Split(regionId, into));
        }
    }

    public void recordMerge(long regionId, long into) {
        synchronized (this.events) {
            this.events.add(new Event.Merge(regionId, into, getBusyTime(regionId), getBusyTime(into)));
        }
    }

    private long getBusyTime(long regionId) {
        LongAdder busyTime = this.busyTimes.get(regionId);
        return busyTime == null ? 0 : busyTime.sum();
    }

    /**
     * Gets the region which each region originated from.
     *
     * @return region id -> origin region id, excluding regions which are their own origin
     */
    public Map<Long, Long> getOrigins() {
        List<Event> events;
        synchronized (this.events) {
            events = new ArrayList<>(this.events);
        }

        Map<Long, Long> heirs = findHeirs(events);
        Map<Long, Identity> identities = new HashMap<>(); // by region id

        for (Event event : events) {
            switch (event) {
                case Event.Split split -> {
                    Identity identity = identities.getOrDefault(split.regionId(), new Identity(split.regionId(), 0));
                    identities.put(heirs.get(split.regionId()), identity.withAddedBusyTime(getBusyTime(split.regionId())));
                }
                case Event.Merge merge -> {
                    Identity identity = identities.getOrDefault(merge.regionId(), new Identity(merge.regionId(), 0))
                            .withAddedBusyTime(merge.busyTime());

                    Identity into = identities.getOrDefault(merge.into(), new Identity(merge.into(), 0))
                            .withAddedBusyTime(merge.intoBusyTime());

                    if (identity.previousBusyTime() > into.previousBusyTime()) {
                        identities.put(merge.into(), identity);
                    }
                }
            }
        }

        Map<Long, Long> origins = new HashMap<>();
        identities.forEach((regionId, identity) -> origins.put(regionId, identity.originId()));
        return origins;
    }

    /**
     * Finds which of the new regions should inherit the identity of each region that was split.
     *
     * <p>This is the one which has been busiest since the split, including its own heirs.</p>
     *
     * @return split region id -> heir region id
     */
    private Map<Long, Long> findHeirs(List<Event> events) {
        Map<Long, Long> heirs = new HashMap<>();
        Map<Long, Long> totalBusyTimes = new HashMap<>(); // by region id, includes the time of its heirs

        // start with the most recent, so the heirs of the new regions are already known
        for (Event event : events.reversed()) {
            if (event instanceof Event.Split split) {
                long heir = -1;
                long heirBusyTime = -1;
                for (long regionId : split.into()) {
                    long busyTime = totalBusyTimes.computeIfAbsent(regionId, this::getBusyTime);
                    if (busyTime > heirBusyTime) {
                        heir = regionId;
                        heirBusyTime = busyTime;
                    }
                }
                heirs.put(split.regionId(), heir);
                totalBusyTimes.put(split.regionId(), getBusyTime(split.regionId()) + heirBusyTime);
            }
        }
        return heirs;
    }

    private sealed interface Event {

        /** A region was replaced by new ones */
        record Split(long regionId, List<Long> into) implements Event {}

        /** A region became part of another. The busy times are from when it happened */
        record Merge(long regionId, long into, long busyTime, long intoBusyTime) implements Event {}
    }

    /**
     * Who a region is considered to be.
     *
     * @param originId the id of the region it originated from, which might be its own
     * @param previousBusyTime the time spent ticking the previous regions
     */
    private record Identity(long originId, long previousBusyTime) {

        Identity withAddedBusyTime(long time) {
            return new Identity(this.originId, this.previousBusyTime + time);
        }

    }

}
