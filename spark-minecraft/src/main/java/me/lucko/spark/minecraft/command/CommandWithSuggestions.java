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
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.server.MinecraftServer;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Combines {@link Command} and {@link SuggestionProvider} into a single interface.
 *
 * @param <S> the type of the command source
 */
public interface CommandWithSuggestions<S> extends Command<S>, SuggestionProvider<S>, ServerOnlyCustomSuggestion {

    /**
     * Registers a command/suggestion provider to the command dispatcher with the given aliases.
     *
     * @param dispatcher the command dispatcher
     * @param aliases the command aliases
     */
    static <S> void registerCommand(CommandDispatcher<S> dispatcher, Command<S> command, SuggestionProvider<S> suggestions, String... aliases) {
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

    /**
     * Registers this command to the given command dispatcher with the given aliases.
     *
     * @param dispatcher the command dispatcher
     * @param aliases the command aliases
     */
    default void registerToCommandDispatcher(CommandDispatcher<S> dispatcher, String... aliases) {
        registerCommand(dispatcher, this, this, aliases);
    }

    @Override
    default CompletableFuture<Suggestions> generate(MinecraftServer server, CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) throws CommandSyntaxException {
        return generate(context, builder);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Override
    default CompletableFuture<Suggestions> generate(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) throws CommandSyntaxException {
        SuggestionContext source = context.getSource();
        S commandSource = convertSuggestionContextToCommandSource(source);
        if (commandSource == null) {
            return Suggestions.empty();
        }

        CommandContext<S> converted = ((CommandContext) context).copyFor(commandSource);
        return getSuggestions(converted, builder);
    }

    S convertSuggestionContextToCommandSource(SuggestionContext source);

    /**
     * An implementation of {@link CommandWithSuggestions} which forwards to another command.
     */
    class Forwarding<S> implements CommandWithSuggestions<S> {
        private final Supplier<CommandWithSuggestions<S>> delegateSupplier;

        public Forwarding(Supplier<CommandWithSuggestions<S>> delegateSupplier) {
            this.delegateSupplier = delegateSupplier;
        }

        private CommandWithSuggestions<S> delegate() {
            return Objects.requireNonNull(this.delegateSupplier.get(), "delegate supplier returned null");
        }

        @Override
        public int run(CommandContext<S> context) throws CommandSyntaxException {
            return delegate().run(context);
        }

        @Override
        public CompletableFuture<Suggestions> getSuggestions(CommandContext<S> context, SuggestionsBuilder builder) throws CommandSyntaxException {
            return delegate().getSuggestions(context, builder);
        }

        @Override
        public CompletableFuture<Suggestions> generate(MinecraftServer server, CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) throws CommandSyntaxException {
            return delegate().generate(server, context, builder);
        }

        @Override
        public CompletableFuture<Suggestions> generate(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) throws CommandSyntaxException {
            return delegate().generate(context, builder);
        }

        @Override
        public S convertSuggestionContextToCommandSource(SuggestionContext source) {
            return delegate().convertSuggestionContextToCommandSource(source);
        }
    }

    /**
     * Similar to {@link Forwarding}, but registers the suggestion provider with {@link SuggestionProviders#serverOnly(ServerOnlyCustomSuggestion)}.
     */
    class ForwardingServer extends Forwarding<CommandSourceStack> {
        public ForwardingServer(Supplier<CommandWithSuggestions<CommandSourceStack>> delegateSupplier) {
            super(delegateSupplier);
        }

        @Override
        public void registerToCommandDispatcher(CommandDispatcher<CommandSourceStack> dispatcher, String... aliases) {
            registerCommand(dispatcher, this, SuggestionProviders.serverOnly(this), aliases);
        }
    }

}
