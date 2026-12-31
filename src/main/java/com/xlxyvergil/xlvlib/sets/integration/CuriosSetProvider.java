package com.xlxyvergil.xlvlib.sets.integration;

import com.xlxyvergil.xlvlib.sets.SetEffects;
import com.xlxyvergil.xlvlib.sets.SlotProvider;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantNbt;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.HashSet;
import java.util.Set;

/**
 * Optional Curios bridge for the set system. Exposes every Curios slot type as
 * {@code curios:<slot>} and returns member keys of the equipped curio stacks:
 * a stack with a variant tag yields its variant ID, otherwise its item registry ID.
 * Only loaded when Curios is installed; Curios slot types are dynamic (data-pack driven),
 * so {@link #provides} accepts any non-empty local slot path.
 */
public final class CuriosSetProvider implements SlotProvider {
    public static final String MOD_ID = "curios";

    public static void register() {
        SetEffects.registerProvider(new CuriosSetProvider());
    }

    @Override public String modId() { return MOD_ID; }
    @Override public Set<String> slots() { return Set.of(); }
    @Override public boolean provides(String slot) { return slot != null && !slot.isEmpty(); }

    @Override public Set<ResourceLocation> contents(ServerPlayer player, String slot) {
        if (player == null || slot == null || slot.isEmpty()) return Set.of();
        var inventory = CuriosApi.getCuriosInventory(player).resolve();
        if (inventory.isEmpty()) return Set.of();
        var handler = inventory.get().getStacksHandler(slot).orElse(null);
        if (handler == null) return Set.of();
        var stacks = handler.getStacks();
        Set<ResourceLocation> ids = new HashSet<>();
        for (int i = 0; i < stacks.getSlots(); i++) {
            ItemStack stack = stacks.getStackInSlot(i);
            if (stack == null || stack.isEmpty()) continue;
            ResourceLocation variant = ItemVariantNbt.readVariantId(stack);
            if (variant != null) {
                ids.add(variant);
                continue;
            }
            ResourceLocation item = ForgeRegistries.ITEMS.getKey(stack.getItem());
            if (item != null) ids.add(item);
        }
        return Set.copyOf(ids);
    }
}
