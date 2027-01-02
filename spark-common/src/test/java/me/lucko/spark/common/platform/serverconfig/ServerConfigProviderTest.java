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

package me.lucko.spark.common.platform.serverconfig;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ServerConfigProviderTest {

    private static ConfigParser parser(String property, String value) {
        return new ConfigParser() {
            @Override
            public JsonElement load(String file, ExcludedConfigFilter filter) {
                JsonObject object = new JsonObject();
                object.addProperty("file", file);
                object.addProperty(property, value);
                return object;
            }

            @Override
            public Map<String, Object> parse(BufferedReader reader) {
                return Collections.emptyMap();
            }
        };
    }

    @Test
    public void testGroupExtraConfigsByDirectory() {
        Map<String, ConfigParser> files = new LinkedHashMap<>();
        files.put("velvety/velvety-global.yml", parser("global", "true"));
        files.put("velvety/velvety-world-defaults.yml", parser("defaults", "true"));
        files.put("bukkit.yml", parser("flat", "true"));
        files.put("paper/", parser("nested", "true"));

        ServerConfigProvider provider = new ServerConfigProvider(files, Collections.emptySet()) {
        };

        Map<String, JsonElement> result = provider.get();

        assertEquals(3, result.size());
        assertTrue(result.containsKey("velvety/"));
        assertTrue(result.containsKey("bukkit.yml"));
        assertTrue(result.containsKey("paper/"));
        assertFalse(result.containsKey("velvety/velvety-global.yml"));
        assertFalse(result.containsKey("velvety/velvety-world-defaults.yml"));

        JsonObject velvety = result.get("velvety/").getAsJsonObject();
        assertEquals(2, velvety.size());
        assertEquals("true", velvety.getAsJsonObject("velvety-global.yml").get("global").getAsString());
        assertEquals("velvety/velvety-world-defaults.yml",
                velvety.getAsJsonObject("velvety-world-defaults.yml").get("file").getAsString());

        assertEquals("true", result.get("paper/").getAsJsonObject().get("nested").getAsString());
    }

}
