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

package me.lucko.spark.common.command;

import com.google.common.collect.ImmutableSet;
import me.lucko.spark.common.util.config.JsonConfiguration;
import me.lucko.spark.test.plugin.TestCommandSender;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SuppressWarnings({"resource"})
public class CommandManagerTest {

    @Test
    public void testPermissions() {
        CommandManager commandManager = new CommandManager(null, new JsonConfiguration());

        Set<String> permissions = commandManager.getAllSparkPermissions();
        assertEquals(
                ImmutableSet.of(
                        "spark",
                        "spark.profiler",
                        "spark.tps",
                        "spark.ping",
                        "spark.health",
                        "spark.gc",
                        "spark.gcmonitor",
                        "spark.heapsummary",
                        "spark.heapdump",
                        "spark.activity"
                ),
                permissions
        );


        Set<String> senderPermissions = new HashSet<>();
        TestCommandSender testSender = new TestCommandSender(senderPermissions::contains);
        assertFalse(commandManager.hasPermissionForAnyCommand(testSender));

        senderPermissions.add("spark.tps");
        assertTrue(commandManager.hasPermissionForAnyCommand(testSender));

        senderPermissions.clear();
        senderPermissions.add("spark");
        assertTrue(commandManager.hasPermissionForAnyCommand(testSender));
    }

}
