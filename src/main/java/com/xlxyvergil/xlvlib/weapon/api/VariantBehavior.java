package com.xlxyvergil.xlvlib.weapon.api;

import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import javax.annotation.Nullable;

/** Stateless behavior shared by any number of complete variant IDs. */
public interface VariantBehavior {
    default void collectModifiers(ItemStack stack, ItemVariantDefinition definition, WeaponModProfile profile,
                                  ModifierContext context, ModifierSink sink) {
        WeaponModDefaultData.collect(stack, definition, sink);
    }

    /** Display only; the default mirrors the actual modifier contribution. */
    default void collectPanelModifiers(ItemStack stack, ItemVariantDefinition definition, WeaponModProfile profile,
                                       ModifierContext context, ModifierSink sink) {
        collectModifiers(stack, definition, profile, context, sink);
    }

    default void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                               TooltipFlag flag, ItemVariantDefinition definition) {
        WeaponModDefaultData.appendTooltip(stack, definition, tooltip);
    }

    default void onHurt(OwnerHurtContext context) { }
    default void onLivingDeath(OwnerKillContext context) { }

    /** Installer eligibility, checked before capacity and weapon compatibility. */
    default boolean canBeInstalledBy(ItemStack stack, @Nullable Player player, ItemVariantDefinition definition) {
        return true;
    }

    /** Weapon-side eligibility for this exact definition; invoked after the shared type checks. */
    default boolean canBeInstalledOn(ItemStack stack, ItemStack weapon, ItemVariantDefinition definition) {
        return true;
    }

    /** Successful install transaction hook; returning false rolls the whole click back. */
    default boolean onInstalled(@Nullable Player installer, int ordinal, ItemStack installed,
                                ItemVariantDefinition definition) {
        return true;
    }
}
