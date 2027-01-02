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

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import me.lucko.spark.common.platform.MetadataProvider;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Abstract implementation of {@link MetadataProvider} which
 * provides server configuration data.
 *
 * <p>This implementation is able to delete hidden paths from
 * the configurations before they are sent to the viewer.</p>
 */
public abstract class ServerConfigProvider implements MetadataProvider {

    protected static final Set<String> BASE_HIDDEN_PATHS = ImmutableSet.of(
            "server-ip",
            "motd",
            "resource-pack",
            "rcon<dot>password",
            "rcon<dot>ip",
            "level-seed",
            "management-server-secret",
            "management-server-tls-keystore-password"
    );

    private final Map<String, ConfigParser> files;
    private final ExcludedConfigFilter hiddenPathFilters;

    protected ServerConfigProvider(Map<String, ConfigParser> files, Collection<String> hiddenPaths) {
        this.files = files;
        this.hiddenPathFilters = new ExcludedConfigFilter(hiddenPaths);
    }

    @Override
    public final Map<String, JsonElement> get() {
        Map<String, JsonElement> entries = new LinkedHashMap<>();
        Map<String, JsonObject> directoryGroups = new LinkedHashMap<>();

        this.files.forEach((path, parser) -> {
            try {
                JsonElement json = parser.load(path, this.hiddenPathFilters);
                if (json == null) {
                    return;
                }

                int slash = path.lastIndexOf('/');
                if (slash > 0 && slash < path.length() - 1) {
                    String directory = path.substring(0, slash + 1);
                    String fileName = path.substring(slash + 1);
                    directoryGroups.computeIfAbsent(directory, k -> new JsonObject()).add(fileName, json);
                } else {
                    entries.put(path, json);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        });

        entries.putAll(directoryGroups);
        return ImmutableMap.copyOf(entries);
    }

    protected static List<String> getSystemPropertyList(String property) {
        String value = System.getProperty(property);
        return value == null
                ? Collections.emptyList()
                : Arrays.asList(value.split(","));
    }

}
