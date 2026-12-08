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

import java.util.Locale;
import java.util.function.Function;

/**
 * A read-only, string-based configuration implementation which reads values from the runtime environment.
 */
public enum RuntimeConfiguration implements Configuration, Configuration.ReadOnly, Configuration.StringBased {

    SYSTEM_PROPERTIES {
        @Override
        public String getString(String path, String def) {
            return System.getProperty("spark." + path, def);
        }
    },

    ENVIRONMENT_VARIABLES {
        @Override
        public String getString(String path, String def) {
            return getEnvironmentVariable(path, def, System::getenv);
        }
    };

    public static final Configuration INSTANCE = Configuration.combining(
            SYSTEM_PROPERTIES,
            ENVIRONMENT_VARIABLES
    );

    static String getEnvironmentVariable(String path, String def, Function<String, String> getenv) {
        String snakeCaseName = "SPARK_" + path
                .replaceAll("([A-Z])([A-Z][a-z])", "$1_$2")
                .replaceAll("([a-z0-9])([A-Z])", "$1_$2")
                .replace(".", "_")
                .replace("-", "_")
                .toUpperCase(Locale.ROOT);

        String value = getenv.apply(snakeCaseName);
        if (value != null) {
            return value;
        }

        String legacyName = "SPARK_" + path.replace(".", "_").replace("-", "_").toUpperCase();
        value = getenv.apply(legacyName);
        return value != null ? value : def;
    }

}
