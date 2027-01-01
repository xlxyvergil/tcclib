package com.xlxyvergil.xlvlib.weapon.api;

import com.google.gson.JsonObject;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantNbt;
import com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlots;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import javax.annotation.Nullable;

/** Strict ordinary-card host lookup and stack creation. */
public final class WeaponModHosts {
    private WeaponModHosts() { }

    @Nullable
    public static WeaponModDefinitionHeader header(ResourceLocation definitionId) {
        if (definitionId == null || WeaponModDefinitions.source().find(definitionId) == null) return null;
        JsonObject json = WeaponModDefinitions.source().rawJson(definitionId);
        if (json == null) return null;
        try { return WeaponModDefinitionHeader.parse(definitionId, json); }
        catch (RuntimeException invalid) { return null; }
    }

    @Nullable
    public static WeaponModItem host(WeaponModDefinitionHeader header) {
        if (header == null || WeaponModSlots.get(header.identity().slotGroupId()) == null) return null;
        ResourceLocation id = header.identity().hostItemId();
        Item item = ForgeRegistries.ITEMS.getValue(id);
        return item instanceof WeaponModItem host && !(host instanceof com.xlxyvergil.xlvlib.riven.RivenItem)
                && id.equals(ForgeRegistries.ITEMS.getKey(host)) ? host : null;
    }

    public static ItemStack create(ResourceLocation definitionId) {
        WeaponModDefinitionHeader header = header(definitionId);
        WeaponModItem host = host(header);
        if (host == null) return ItemStack.EMPTY;
        ItemVariantDefinition def = WeaponModDefinitions.source().find(definitionId);
        if (def == null) return ItemStack.EMPTY;
        ItemStack result = new ItemStack(host);
        ItemVariantNbt.write(result, definitionId, header.groupKey().getPath());
        return definitionId.equals(ItemVariantNbt.readVariantId(result)) ? result : ItemStack.EMPTY;
    }

    /** Ordinary cards conflict by their authoritative full group ID; legacy cards by item. */
    public static Object conflictKey(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (stack.getItem() instanceof com.xlxyvergil.xlvlib.riven.RivenItem
                && com.xlxyvergil.xlvlib.riven.RivenData.from(stack) != null) {
            return ResourceLocation.tryParse("xlvlib:riven");
        }
        WeaponModDefinitionHeader header = header(ItemVariantNbt.readVariantId(stack));
        return matches(stack, header) ? header.groupKey() : stack.getItem();
    }

    public static boolean conflicts(ItemStack first, ItemStack second) {
        Object key = conflictKey(first);
        return key != null && key.equals(conflictKey(second));
    }

    public static boolean matches(ItemStack stack, WeaponModDefinitionHeader header) {
        WeaponModItem host = host(header);
        if (stack == null || stack.isEmpty() || stack.getCount() != 1 || host == null
                || stack.getItem() != host || !header.identity().definitionId().equals(ItemVariantNbt.readVariantId(stack))) return false;
        net.minecraft.nbt.CompoundTag tag = com.xlxyvergil.xlvlib.util.ItemNbtHelper.getTag(stack);
        return tag.contains(ItemVariantNbt.KEY_SERIES, net.minecraft.nbt.Tag.TAG_STRING)
                && header.groupKey().getPath().equals(tag.getString(ItemVariantNbt.KEY_SERIES));
    }
}
