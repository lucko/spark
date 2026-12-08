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

import static org.junit.jupiter.api.Assertions.assertEquals;

public class CombinedConfigurationTest {

    @Test
    public void testCombinedOrder() {
        Configuration first = new JsonConfiguration();
        Configuration second = new JsonConfiguration();

        first.setString("test", "first");
        second.setString("test", "second");
        second.setString("test2", "second");

        Configuration combined = Configuration.combining(first, second);

        assertEquals("first", combined.getString("test", null));
        assertEquals("second", combined.getString("test2", null));
    }

    @Test
    public void testCombinedWrite() {
        Configuration first = new JsonConfiguration();
        Configuration second = new JsonConfiguration();

        Configuration combined = Configuration.combining(first, second);
        combined.setString("test3", "both");

        assertEquals("both", first.getString("test3", null));
        assertEquals("both", second.getString("test3", null));
    }
}
