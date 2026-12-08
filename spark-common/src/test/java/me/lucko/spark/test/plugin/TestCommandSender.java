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

package me.lucko.spark.test.plugin;

import me.lucko.spark.common.command.sender.CommandSender;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.ansi.ANSIComponentSerializer;

import java.util.UUID;
import java.util.function.Predicate;

public class TestCommandSender implements CommandSender {

    private static final UUID UNIQUE_ID = new UUID(0, 0);

    public static final TestCommandSender INSTANCE = new TestCommandSender(permission -> true);

    private final Predicate<String> permissionChecker;

    public TestCommandSender(Predicate<String> permissionChecker) {
        this.permissionChecker = permissionChecker;
    }

    @Override
    public String getName() {
        return "Test";
    }

    @Override
    public UUID getUniqueId() {
        return UNIQUE_ID;
    }

    @Override
    public void sendMessage(Component message) {
        System.out.println(ANSIComponentSerializer.ansi().serialize(message));
    }

    @Override
    public boolean hasPermission(String permission) {
        return this.permissionChecker.test(permission);
    }
}
