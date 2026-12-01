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

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

public class RuntimeConfigurationTest {

    @Test
    public void testEnvironmentVariableNames() {
        Map<String, String> environment = new HashMap<>();
        environment.put("SPARK_EXAMPLE_HELLO_WORLD", "snake case");
        environment.put("SPARK_EXAMPLE_API_URL", "acronym");
        environment.put("SPARK_EXAMPLE_VERSION2_VALUE", "number");
        environment.put("SPARK_EXAMPLE_DASHED_NAME", "hyphen");

        assertEquals("snake case", RuntimeConfiguration.getEnvironmentVariable("example.helloWorld", "default", environment::get));
        assertEquals("acronym", RuntimeConfiguration.getEnvironmentVariable("example.apiURL", "default", environment::get));
        assertEquals("number", RuntimeConfiguration.getEnvironmentVariable("example.version2Value", "default", environment::get));
        assertEquals("hyphen", RuntimeConfiguration.getEnvironmentVariable("example.dashed-name", "default", environment::get));
        assertEquals("default", RuntimeConfiguration.getEnvironmentVariable("missing.value", "default", environment::get));
        assertNull(RuntimeConfiguration.getEnvironmentVariable("missing.value", null, environment::get));
    }

    @Test
    public void testSnakeCaseEnvironmentVariableTakesPrecedence() {
        Map<String, String> environment = new HashMap<>();
        environment.put("SPARK_EXAMPLE_HELLOWORLD", "legacy");
        assertEquals("legacy", RuntimeConfiguration.getEnvironmentVariable("example.helloWorld", "default", environment::get));

        environment.put("SPARK_EXAMPLE_HELLO_WORLD", "snake case");
        assertEquals("snake case", RuntimeConfiguration.getEnvironmentVariable("example.helloWorld", "default", environment::get));

        environment.put("SPARK_EXAMPLE_HELLO_WORLD", "");
        assertEquals("", RuntimeConfiguration.getEnvironmentVariable("example.helloWorld", "default", environment::get));
    }
}
