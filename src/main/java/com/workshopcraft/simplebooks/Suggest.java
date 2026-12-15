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
        /*// Wrapped in a custom suggestion that serializes as a literal list, not AskServer:
        // NeoForge rejects plain providers at login, and re-runs AskServer ones on the client command
        // source, which 26.4 refuses. Literal suggestions run on the client, where the books are known.
        @SuppressWarnings("unchecked")
        SuggestionProvider<S> wrapped = (SuggestionProvider<S>) new ClientList(ids).toBrigadier();
        return wrapped;
        *///?} else {
        return (c, b) -> suggest(ids.get(), b);
        //?}
    }

    //? if >=26.4 {
    /*private record ClientList(Supplier<? extends Iterable<String>> ids) implements net.minecraft.commands.suggestions.SerializableCustomSuggestion {
        @Override
        public net.minecraft.commands.suggestions.SerializableCustomSuggestion.Type<?> type() {
            return net.minecraft.commands.suggestions.SuggestLiteralString.TYPE;
        }

        @Override
        public net.minecraft.commands.suggestions.SerializableCustomSuggestion serializable() {
            List<String> values = new ArrayList<>();
            ids.get().forEach(values::add);
            return new net.minecraft.commands.suggestions.SuggestLiteralString(values);
        }

        @Override
        public CompletableFuture<Suggestions> generate(com.mojang.brigadier.context.CommandContext<? extends net.minecraft.commands.suggestions.SuggestionContext> context, SuggestionsBuilder builder) {
            return suggest(ids.get(), builder);
        }
    }
    *///?}
}
