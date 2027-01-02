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

import ca.spottedleaf.common.time.TickData.SegmentedAverage;
import ca.spottedleaf.common.time.TickData.TickReportData;
import io.papermc.paper.threadedregions.ThreadedRegionizer.ThreadedRegion;
import io.papermc.paper.threadedregions.TickRegionScheduler.RegionScheduleHandle;
import io.papermc.paper.threadedregions.TickRegions.TickRegionData;
import me.lucko.spark.api.statistic.misc.DoubleAverageInfo;
import me.lucko.spark.common.metric.Metrics;
import me.lucko.spark.common.monitor.MonitoringExecutor;
import me.lucko.spark.common.monitor.tick.TickStatistics;
import me.lucko.spark.common.util.ImmutableDoubleAverageInfo;
import me.lucko.spark.common.util.TimeUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ScheduledFuture;
import java.util.function.ToDoubleFunction;

/**
 * Tick statistics for servers which use regionized ticking, averaged across all regions.
 */
public class RegionTickStatistics implements TickStatistics {
    private static final double NANOS_PER_MILLI = 1.0E6;

    private final Metrics metrics;
    private final ScheduledFuture<?> metricsTask;

    public RegionTickStatistics(Metrics metrics) {
        this.metrics = metrics;

        // collect metrics every 15 seconds - although the Metrics class expects recordings every 10 seconds,
        // the server only provides 15-second averages.
        // This is fine, as the metrics are only used for graphing and not for any calculations.
        this.metricsTask = MonitoringExecutor.scheduleAtFixedRateMillis(this::collectMetrics, 15_000);
    }

    private void collectMetrics() {
        long time = TimeUtil.monotonicCurrentTimeMillis();
        List<TickReportData> reports = getReports(RegionScheduleHandle::getTickReport15s);
        this.metrics.tps().record(time, tps(reports));
        this.metrics.tickDuration().record(time, mspt(reports));
    }

    @Override
    public void close() {
        this.metricsTask.cancel(false);
    }

    @Override
    public int gameTargetTps() {
        return 20;
    }

    @Override
    public double tps5Sec() {
        return tps(getReports(RegionScheduleHandle::getTickReport5s));
    }

    @Override
    public double tps10Sec() {
        return tps(getReports(RegionScheduleHandle::getTickReport15s)); // close enough!
    }

    @Override
    public double tps1Min() {
        return tps(getReports(RegionScheduleHandle::getTickReport1m));
    }

    @Override
    public double tps5Min() {
        return tps(getReports(RegionScheduleHandle::getTickReport5m));
    }

    @Override
    public double tps15Min() {
        return tps(getReports(RegionScheduleHandle::getTickReport15m));
    }

    @Override
    public boolean isDurationSupported() {
        return true;
    }

    @Override
    public DoubleAverageInfo duration10Sec() {
        return mspt(getReports(RegionScheduleHandle::getTickReport15s)); // close enough!
    }

    @Override
    public DoubleAverageInfo duration1Min() {
        return mspt(getReports(RegionScheduleHandle::getTickReport1m));
    }

    @Override
    public DoubleAverageInfo duration5Min() {
        return mspt(getReports(RegionScheduleHandle::getTickReport5m));
    }

    /** Gets the tick report of a region for a certain time period, or null if it hasn't ticked yet */
    private interface ReportFunction {
        TickReportData getReport(RegionScheduleHandle handle, long currentTime);
    }

    private static List<TickReportData> getReports(ReportFunction function) {
        // the regions are locked while iterating, so only collect them
        List<ThreadedRegion<TickRegionData, ?>> regions = new ArrayList<>();
        for (ServerLevel world : MinecraftServer.getServer().getAllLevels()) {
            world.regioniser.computeForAllRegions(regions::add);
        }

        long currentTime = System.nanoTime();
        return regions.stream()
                .map(region -> function.getReport(region.getData().getRegionSchedulingHandle(), currentTime))
                .filter(Objects::nonNull)
                .toList();
    }

    private double tps(List<TickReportData> reports) {
        return reports.stream()
                .mapToDouble(report -> report.tpsData().segmentAll().average())
                .average()
                .orElse(gameTargetTps());
    }

    private static ImmutableDoubleAverageInfo mspt(List<TickReportData> reports) {
        List<SegmentedAverage> durations = reports.stream().map(TickReportData::timePerTickData).toList();
        return new ImmutableDoubleAverageInfo(
                averageMillis(durations, duration -> duration.segmentAll().average()),
                durations.stream().mapToDouble(duration -> duration.segmentAll().greatest()).max().orElse(0) / NANOS_PER_MILLI,
                durations.stream().mapToDouble(duration -> duration.segmentAll().least()).min().orElse(0) / NANOS_PER_MILLI,
                averageMillis(durations, duration -> duration.segmentAll().median()),
                averageMillis(durations, duration -> duration.segment95PercentBest().greatest())
        );
    }

    private static double averageMillis(List<SegmentedAverage> durations, ToDoubleFunction<SegmentedAverage> function) {
        return durations.stream().mapToDouble(function).average().orElse(0) / NANOS_PER_MILLI;
    }

}
