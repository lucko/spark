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

import io.papermc.paper.threadedregions.RegionizedServer;
import me.lucko.spark.common.util.log.Logger;
import me.lucko.spark.paper.PaperWorldInfoProvider;
import net.minecraft.server.level.ServerLevel;
import org.bukkit.Chunk;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftWorld;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * World info provider for servers which use regionized ticking.
 */
public class RegionWorldInfoProvider extends PaperWorldInfoProvider {
    private static final int TIMEOUT_SECONDS = 5;

    private final Logger logger;

    public RegionWorldInfoProvider(Server server, Logger logger) {
        super(server);
        this.logger = logger;
    }

    @Override
    public boolean mustCallSync() {
        // pollChunks waits for other regions, so can't be called from a tick thread
        return false;
    }

    @Override
    public ChunksResult<PaperChunkInfo> pollChunks() {
        // world name -> list of futures for each chunk in that world
        Map<String, List<CompletableFuture<PaperChunkInfo>>> futuresMap = new HashMap<>();
        for (World world : this.server.getWorlds()) {
            List<CompletableFuture<PaperChunkInfo>> futures = new ArrayList<>();
            for (Chunk chunk : world.getLoadedChunks()) {
                futures.add(CompletableFuture.supplyAsync(
                        () -> new PaperChunkInfo(chunk),
                                regionExecutor(world, chunk)
                        ).orTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                );
            }
            futuresMap.put(world.getName(), futures);
        }

        ChunksResult<PaperChunkInfo> data = new ChunksResult<>();
        CompletionException exception = null;

        for (Map.Entry<String, List<CompletableFuture<PaperChunkInfo>>> entry : futuresMap.entrySet()) {
            String worldName = entry.getKey();
            List<CompletableFuture<PaperChunkInfo>> futures = entry.getValue();

            List<PaperChunkInfo> chunks = new ArrayList<>(futures.size());
            for (CompletableFuture<PaperChunkInfo> future : futures) {
                try {
                    chunks.add(future.join());
                } catch (CompletionException e) {
                    exception = e;
                }
            }
            data.put(worldName, chunks);
        }

        if (exception != null) {
            this.logger.log(Level.WARNING, "Unable to get world statistics for some chunks", exception);
        }

        return data;
    }

    private static Executor regionExecutor(World world, Chunk chunk) {
        ServerLevel level = ((CraftWorld) world).getHandle();
        return task -> RegionizedServer.getInstance().taskQueue.queueTickTaskQueue(level, chunk.getX(), chunk.getZ(), task);
    }

}
