package com.xlxyvergil.xlvlib.effect;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Resolve every declared target before the caller is allowed to mutate entity effects. */
public final class StackEffectPreflight {
    private StackEffectPreflight() { }
    public record Resolved<T>(List<T> mapped, List<T> legacy, T selected) { }
    public static <T> Resolved<T> resolve(StackEffectDefinitions.Definition definition, int rank, Function<String, T> resolver) {
        List<T> mapped = new ArrayList<>();
        for (int i = 0; i < definition.effectsByRank().size(); i++) mapped.add(require(resolver, definition.effectsByRank().get(i)));
        List<T> legacy = new ArrayList<>();
        for (String id : definition.legacyEffects()) legacy.add(require(resolver, id));
        if (rank < 0 || rank >= mapped.size()) throw new IllegalArgumentException("invalid rank");
        return new Resolved<>(List.copyOf(mapped), List.copyOf(legacy), mapped.get(rank));
    }
    private static <T> T require(Function<String, T> resolver, String id) {
        T result = resolver.apply(id);
        if (result == null) throw new IllegalArgumentException("unknown effect " + id);
        return result;
    }
    public static int nextAmplifier(Integer oldAmplifier, int cap) {
        return oldAmplifier == null ? 0 : (int) Math.max(0L, Math.min((long) cap - 1, (long) oldAmplifier + 1));
    }
}
