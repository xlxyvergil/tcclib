package com.xlxyvergil.xlvlib.sets;

import com.mojang.logging.LogUtils;
import com.xlxyvergil.xlvlib.weapon.WeaponModNbt;
import com.xlxyvergil.xlvlib.weapon.WeaponMods;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Set registry and slot-source registry only. Lib loads/validates set definitions and answers
 * membership queries; it owns no triggers, effects, refresh events, attributes or potions.
 * Content mods register their slots/sets during construction and implement trigger logic themselves.
 * Server-thread only except registration.
 */
public final class SetEffects {
    public record Result(Set<ResourceLocation> members, int total) {
        public Result { members = Set.copyOf(members); }
        public int count() { return members.size(); }
    }
    /**
     * One resolved set that uses a given source slot. {@code total} is the resolved member count and
     * {@code translationKey} is the set JSON {@code translationKey} field, or a
     * {@code gui.<namespace>.set.<path>} fallback when the JSON does not declare one.
     */
    public record SetInfo(ResourceLocation id, String translationKey, int total) {
    }
    private static final Result ABSENT = new Result(Set.of(), 0);
    private static final Map<String, SlotProvider> PROVIDERS = new LinkedHashMap<>();
    private static final Set<ResourceLocation> DECLARED = new TreeSet<>();
    private static volatile Map<ResourceLocation, SetDefinition> definitions = Map.of();
    private static boolean frozen;

    static {
        registerProvider(new HandSlots());
    }
    private SetEffects() {}

    /**
     * Register a slot provider during mod construction. The provider exposes slots under
     * {@code <modId>:<slot>}; its {@link SlotProvider#contents} returns the member keys currently
     * installed in that slot. Never mutate equipment in a provider.
     */
    public static synchronized void registerProvider(SlotProvider provider) {
        Objects.requireNonNull(provider, "provider");
        if (frozen) throw new IllegalStateException("Late set provider: " + provider.modId());
        String modId = provider.modId();
        if (modId == null || !modId.matches("[a-z][a-z0-9_.-]{1,63}"))
            throw new IllegalArgumentException("Invalid slot provider mod id: " + modId);
        if (PROVIDERS.containsKey(modId)) throw new IllegalStateException("Duplicate slot provider: " + modId);
        Set<String> slots = provider.slots();
        if (slots == null) throw new IllegalArgumentException("Slot provider returned null slots: " + modId);
        for (String slot : slots) {
            if (slot == null || slot.isEmpty()) throw new IllegalArgumentException("Invalid slot path in provider " + modId);
            ResourceLocation key = ResourceLocation.tryParse(modId + ":" + slot);
            if (key == null || !key.getPath().equals(slot))
                throw new IllegalArgumentException("Invalid slot key " + modId + ":" + slot);
        }
        PROVIDERS.put(modId, provider);
    }

    /**
     * Declare ownership of a set whose data file is {@code data/<namespace>/xlvlib_set_effects/<path>.json}.
     * No listener is registered: the owning mod triggers and applies its own effect.
     */
    public static synchronized void registerSet(ResourceLocation id) {
        if (frozen || !DECLARED.add(Objects.requireNonNull(id)))
            throw new IllegalStateException("Late or duplicate set declaration: " + id);
    }

    static synchronized boolean hasSource(ResourceLocation slot) {
        if (slot == null) return false;
        SlotProvider provider = PROVIDERS.get(slot.getNamespace());
        return provider != null && provider.provides(slot.getPath());
    }

    static synchronized Set<ResourceLocation> freeze() {
        frozen = true;
        return Set.copyOf(DECLARED);
    }
    static void replace(Map<ResourceLocation, SetDefinition> next) { definitions = Map.copyOf(next); }

    private static Set<ResourceLocation> installed(ItemStack weapon) {
        if (!WeaponMods.hasModsKey(weapon)) return Set.of();
        Set<ResourceLocation> ids = new HashSet<>();
        for (var entry : WeaponMods.readInstalled(weapon)) {
            ResourceLocation id = WeaponModNbt.readVariantId(entry.stack());
            if (id != null) ids.add(id);
        }
        return Set.copyOf(ids);
    }

    /**
     * On-demand membership query. Reads the current sources every call: no cached state, no refresh
     * and no owner callback. Missing sources (for example an absent content mod's slot) contribute nothing.
     */
    public static Result live(ServerPlayer player, ResourceLocation id) {
        if (player == null || id == null) return ABSENT;
        SetDefinition definition = definitions.get(id);
        if (definition == null) return ABSENT;
        Map<ResourceLocation, Set<ResourceLocation>> sampled = new HashMap<>();
        return definition.count(slot -> sampled.computeIfAbsent(slot, key -> {
            SlotProvider provider = PROVIDERS.get(key.getNamespace());
            if (provider == null || !provider.provides(key.getPath())) return Set.of();
            try {
                Set<ResourceLocation> value = provider.contents(player, key.getPath());
                return value == null ? Set.of() : Set.copyOf(value);
            } catch (RuntimeException ex) {
                LogUtils.getLogger().error("Set source {} unavailable", key, ex);
                return Set.of();
            }
        }));
    }

    /**
     * All currently resolved sets that contain at least one member allowed in {@code slot}.
     * Listed in id order; used by content mods that present "sets touching this slot" in their UI.
     */
    public static List<SetInfo> setsUsing(ResourceLocation slot) {
        if (slot == null) return List.of();
        List<SetInfo> result = new ArrayList<>();
        for (Map.Entry<ResourceLocation, SetDefinition> entry : definitions.entrySet()) {
            SetDefinition definition = entry.getValue();
            boolean uses = false;
            for (SetDefinition.Member member : definition.members()) {
                if (member.slots().contains(slot)) {
                    uses = true;
                    break;
                }
            }
            if (!uses) continue;
            String key = definition.translationKey();
            if (key == null || key.isBlank()) {
                ResourceLocation id = entry.getKey();
                key = "gui." + id.getNamespace() + ".set." + id.getPath();
            }
            result.add(new SetInfo(entry.getKey(), key, definition.memberCount()));
        }
        result.sort(Comparator.comparing(SetInfo::id));
        return List.copyOf(result);
    }

    /** Built-in provider for cards installed on the player's held items. */
    private static final class HandSlots implements SlotProvider {
        @Override public String modId() { return "xlvlib"; }
        @Override public Set<String> slots() { return Set.of("main_hand", "off_hand"); }
        @Override public Set<ResourceLocation> contents(ServerPlayer player, String slot) {
            return switch (slot) {
                case "main_hand" -> installed(player.getMainHandItem());
                case "off_hand" -> installed(player.getOffhandItem());
                default -> Set.of();
            };
        }
    }
}
