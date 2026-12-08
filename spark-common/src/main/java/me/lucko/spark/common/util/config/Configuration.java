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

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public interface Configuration {

    static Configuration combining(Configuration... configurations) {
        return new CombinedConfiguration(configurations);
    }

    default void load() {

    }

    default void save() {

    }

    String getString(String path, String def);

    boolean getBoolean(String path, boolean def);

    int getInteger(String path, int def);

    List<String> getStringList(String path);

    void setString(String path, String value);

    void setBoolean(String path, boolean value);

    void setInteger(String path, int value);

    void setStringList(String path, List<String> value);

    boolean contains(String path);

    void remove(String path);

    /**
     * Extension of {@link Configuration} which provides default implementations for read-only configurations.
     */
    interface ReadOnly extends Configuration {

        @Override
        default void setString(String path, String value) {

        }

        @Override
        default void setBoolean(String path, boolean value) {

        }

        @Override
        default void setInteger(String path, int value) {

        }

        @Override
        default void setStringList(String path, List<String> value) {

        }

        @Override
        default void remove(String path) {

        }
    }

    /**
     * Extension of {@link Configuration} which provides default implementations for string-based configurations.
     */
    interface StringBased extends Configuration {

        @Override
        default boolean getBoolean(String path, boolean def) {
            return Boolean.parseBoolean(getString(path, Boolean.toString(def)));
        }

        @Override
        default int getInteger(String path, int def) {
            try {
                return Integer.parseInt(getString(path, Integer.toString(def)));
            } catch (NumberFormatException e) {
                return def;
            }
        }

        @Override
        default List<String> getStringList(String path) {
            String value = getString(path, "");
            if (value.isEmpty()) {
                return Collections.emptyList();
            }
            return Arrays.asList(value.split(","));
        }

        @Override
        default boolean contains(String path) {
            return getString(path, null) != null;
        }
    }
}
