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

package me.lucko.spark.common.util.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class JsonFileConfigurationTest {

    @Test
    public void testRoundTrip(@TempDir Path directory) {
        Path file = directory.resolve("config.json");

        JsonFileConfiguration configuration = new JsonFileConfiguration(file);
        configuration.setString("string", "value");
        configuration.setBoolean("boolean", true);
        configuration.setInteger("integer", 42);
        configuration.setStringList("list", Arrays.asList("first", "second"));
        configuration.save();

        configuration = new JsonFileConfiguration(file);
        assertEquals("value", configuration.getString("string", null));
        assertTrue(configuration.getBoolean("boolean", false));
        assertEquals(42, configuration.getInteger("integer", 0));
        assertEquals(Arrays.asList("first", "second"), configuration.getStringList("list"));
        assertFalse(configuration.contains("missing"));
        assertEquals("default", configuration.getString("missing", "default"));
    }
}
