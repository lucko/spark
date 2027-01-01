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

package me.lucko.spark.common.platform.world;

import me.lucko.spark.common.platform.world.WorldInfoProvider.CountsResult;
import me.lucko.spark.test.plugin.TestSparkPlugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class AsyncWorldInfoProviderTest {

    @Test
    public void testConfiguredTimeout(@TempDir Path directory) throws Exception {
        try (TestSparkPlugin plugin = new TestSparkPlugin(directory, Collections.singletonMap("worldStatisticsTimeoutSeconds", "1"))) {
            WorldInfoProvider provider = new WorldInfoProvider() {
                @Override
                public boolean mustCallSync() {
                    return true;
                }

                @Override
                public CountsResult pollCounts() {
                    try {
                        Thread.sleep(1600);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    return new CountsResult(1, 2, 3, 4);
                }

                @Override
                public ChunksResult<? extends ChunkInfo<?>> pollChunks() {
                    return null;
                }

                @Override
                public GameRulesResult pollGameRules() {
                    return null;
                }

                @Override
                public Collection<DataPackInfo> pollDataPacks() {
                    return null;
                }
            };

            AsyncWorldInfoProvider async = new AsyncWorldInfoProvider(plugin.platform(), provider);
            long start = System.nanoTime();
            CountsResult result = async.getCounts();
            long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

            assertNull(result);
            assertTrue(elapsedMillis < 3000, "Timeout took too long: " + elapsedMillis + "ms");
        }
    }

}
