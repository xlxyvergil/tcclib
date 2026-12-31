package com.xlxyvergil.xlvlib.sets;

import com.google.common.collect.MapMaker;
import com.mojang.logging.LogUtils;
import com.xlxyvergil.xlvlib.weapon.WeaponModNbt;
import com.xlxyvergil.xlvlib.weapon.WeaponMods;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Register during construction/common setup. Queries, source reads and notifications are server-thread only. */
public final class SetEffects {
    public record Result(Set<ResourceLocation> members, int total) {
        public Result { members = Set.copyOf(members); }
        public int count() { return members.size(); }
    }
    private static final Result ABSENT = new Result(Set.of(), 0);
    private static final Map<ResourceLocation, Function<ServerPlayer, Set<ResourceLocation>>> SOURCES = new HashMap<>();
    private static final Map<ResourceLocation, BiConsumer<ServerPlayer, Result>> OWNERS = new TreeMap<>();
    private static final State<ServerPlayer> STATE = new State<>();
    private static volatile Map<ResourceLocation, SetDefinition> definitions = Map.of();
    private static boolean frozen;

    static {
        registerSource(new ResourceLocation("xlvlib:main_hand"), p -> installed(p.getMainHandItem()));
        registerSource(new ResourceLocation("xlvlib:off_hand"), p -> installed(p.getOffhandItem()));
    }
    private SetEffects() {}

    /** A provider reports only actual installed IDs. Never mutate equipment in a provider or listener. */
    public static synchronized void registerSource(ResourceLocation slot, Function<ServerPlayer, Set<ResourceLocation>> source) {
        if (frozen || SOURCES.putIfAbsent(Objects.requireNonNull(slot), Objects.requireNonNull(source)) != null)
            throw new IllegalStateException("Late or duplicate set source: " + slot);
    }

    /** Exactly one owner per full definition ID; notified after publication, including transition to absent. */
    public static synchronized void registerOwner(ResourceLocation id, BiConsumer<ServerPlayer, Result> listener) {
        if (frozen || OWNERS.putIfAbsent(Objects.requireNonNull(id), Objects.requireNonNull(listener)) != null)
            throw new IllegalStateException("Late or duplicate set owner: " + id);
    }

    static synchronized Set<ResourceLocation> freeze() {
        frozen = true;
        return Set.copyOf(OWNERS.keySet());
    }
    static void replace(Map<ResourceLocation, SetDefinition> next) { definitions = Map.copyOf(next); }
    static void logout(ServerPlayer player) { STATE.results.remove(player); }

    private static Set<ResourceLocation> installed(ItemStack weapon) {
        if (!WeaponMods.hasModsKey(weapon)) return Set.of();
        Set<ResourceLocation> ids = new HashSet<>();
        for (var entry : WeaponMods.readInstalled(weapon)) {
            ResourceLocation id = WeaponModNbt.readVariantId(entry.stack());
            if (id != null) ids.add(id);
        }
        return Set.copyOf(ids);
    }

    public static Result result(ServerPlayer player, ResourceLocation id) { return STATE.result(player, id); }

    /** Call after committing an equipped-source change. No scanning in result(), callbacks or tick hooks. */
    public static void refresh(ServerPlayer player) {
        if (!OWNERS.isEmpty()) STATE.refresh(player, definitions, SOURCES, OWNERS);
    }

    static final class State<P> {
        // Weak identity keys: mutable entity IDs must not orphan results. Values never reference players.
        private final Map<P, Map<ResourceLocation, Result>> results = new MapMaker().weakKeys().makeMap();
        private final Set<P> refreshing = Collections.newSetFromMap(new IdentityHashMap<>());

        Result result(P player, ResourceLocation id) { return results.getOrDefault(player, Map.of()).getOrDefault(id, ABSENT); }

        void refresh(P player, Map<ResourceLocation, SetDefinition> definitions,
                     Map<ResourceLocation, Function<P, Set<ResourceLocation>>> sources,
                     Map<ResourceLocation, BiConsumer<P, Result>> owners) {
            if (!refreshing.add(player)) return;
            try {
                Map<ResourceLocation, Set<ResourceLocation>> sampled = new HashMap<>();
                Map<ResourceLocation, Result> next = new HashMap<>();
                definitions.forEach((id, definition) -> next.put(id, definition.count(slot -> sampled.computeIfAbsent(slot, key -> {
                    var provider = sources.get(key);
                    if (provider == null) return Set.of();
                    try { return Set.copyOf(provider.apply(player)); }
                    catch (RuntimeException ex) {
                        LogUtils.getLogger().error("Set source {} unavailable", key, ex);
                        return Set.of();
                    }
                }))));
                var previous = results.put(player, Map.copyOf(next));
                owners.forEach((id, listener) -> {
                    Result value = next.getOrDefault(id, ABSENT);
                    if (previous == null || !value.equals(previous.getOrDefault(id, ABSENT))) listener.accept(player, value);
                });
            } finally { refreshing.remove(player); }
        }
    }
}
