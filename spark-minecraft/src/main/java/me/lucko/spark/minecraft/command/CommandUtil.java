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

package me.lucko.spark.minecraft.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.minecraft.commands.arguments.StringArgument;

public enum CommandUtil {
    ;

    /**
     * Registers a command/suggestion provider to the command dispatcher with the given aliases.
     *
     * @param dispatcher the command dispatcher
     * @param aliases the command aliases
     */
    public static <S> void registerCommand(CommandDispatcher<S> dispatcher, Command<S> command, SuggestionProvider<S> suggestions, String... aliases) {
        if (aliases.length == 0) {
            return;
        }

        String mainName = aliases[0];
        LiteralArgumentBuilder<S> literal = LiteralArgumentBuilder.<S>literal(mainName)
                .executes(command)
                .then(RequiredArgumentBuilder.<S, String>argument("args", StringArgument.greedyString())
                        .suggests(suggestions)
                        .executes(command)
                );

        LiteralCommandNode<S> node = dispatcher.register(literal);
        for (int i = 1; i < aliases.length; i++) {
            dispatcher.register(LiteralArgumentBuilder.<S>literal(aliases[i]).redirect(node));
        }
    }
}
