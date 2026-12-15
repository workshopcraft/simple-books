package com.workshopcraft.simplebooks;

import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;

/** Command suggestions. 26.4 dropped SharedSuggestionProvider and only sends wrapped suggestion providers to clients. */
public final class Suggest {
    private Suggest() {}

    //? if >=26.4 {
    /*public static CompletableFuture<Suggestions> suggest(Iterable<String> ids, SuggestionsBuilder b) {
        return net.minecraft.commands.suggestions.SuggestionContext.suggest(ids, b);
    }

    public static SuggestionProvider<CommandSourceStack> server(Function<Collection<String>, Iterable<String>> ids) {
        return net.minecraft.commands.suggestions.SuggestionProviders.serverOnly((server, c, b) -> suggest(ids.apply(c.getSource().onlinePlayerNames()), b));
    }
    *///?} else {
    public static CompletableFuture<Suggestions> suggest(Iterable<String> ids, SuggestionsBuilder b) {
        return net.minecraft.commands.SharedSuggestionProvider.suggest(ids, b);
    }

    public static SuggestionProvider<CommandSourceStack> server(Function<Collection<String>, Iterable<String>> ids) {
        return (c, b) -> suggest(ids.apply(c.getSource().getOnlinePlayerNames()), b);
    }
    //?}

    public static SuggestionProvider<CommandSourceStack> server(Supplier<? extends Iterable<String>> ids) {
        return server(online -> ids.get());
    }

    public static SuggestionProvider<CommandSourceStack> players() {
        return server(online -> online);
    }

    public static SuggestionProvider<CommandSourceStack> playersAnd(Supplier<? extends Collection<String>> extra) {
        return server(online -> {
            List<String> names = new ArrayList<>(extra.get());
            names.addAll(online);
            return names;
        });
    }

    public static <S> SuggestionProvider<S> any(Supplier<? extends Iterable<String>> ids) {
        //? if >=26.4 {
        /*// Wrapped as server-only: NeoForge sends AskServer for it when merging client commands,
        // and the client then completes it locally from its own command tree.
        @SuppressWarnings("unchecked")
        SuggestionProvider<S> wrapped = (SuggestionProvider<S>) net.minecraft.commands.suggestions.SuggestionProviders.serverOnly((server, c, b) -> suggest(ids.get(), b));
        return wrapped;
        *///?} else {
        return (c, b) -> suggest(ids.get(), b);
        //?}
    }
}
