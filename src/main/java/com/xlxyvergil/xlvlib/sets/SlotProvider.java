package com.xlxyvergil.xlvlib.sets;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Set;

/**
 * Runtime slot provider for set membership.
 *
 * <p>Each provider is owned by one mod and exposes slots under its mod id as
 * {@code <modId>:<slot>}. {@link #contents} returns the member keys (for example card variant IDs
 * or item registry IDs) currently present in that slot. Register during mod construction via
 * {@link SetEffects#registerProvider(SlotProvider)}. Providers are queried on the server thread
 * only and must not mutate equipment.</p>
 */
public interface SlotProvider {

    /** Owning mod id; also the namespace of every slot key this provider exposes. */
    String modId();

    /**
     * Local slot paths exposed by this provider (for example {@code "main_hand"}, {@code "equipped"}).
     * Providers whose slots are only known at runtime (for example Curios slot types loaded from data
     * packs) may return an empty set and override {@link #provides(String)}.
     */
    Set<String> slots();

    /** Whether this provider handles the given local slot path; defaults to the static {@link #slots()} set. */
    default boolean provides(String slot) {
        return slots().contains(slot);
    }

    /** Member keys currently present in the given local slot for this player. */
    Set<ResourceLocation> contents(ServerPlayer player, String slot);
}
