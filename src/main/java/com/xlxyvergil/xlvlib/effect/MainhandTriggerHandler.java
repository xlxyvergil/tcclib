package com.xlxyvergil.xlvlib.effect;

import com.xlxyvergil.xlvlib.weapon.WeaponMods;
import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMod;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Generic server-side dispatch for the built-in {@link TriggeredEffects#ON_EQUIP} trigger:
 * whenever a player's main hand changes, every card installed on the new main-hand stack gets a
 * chance to fire its {@code on_equip} definitions. Works for any {@code WeaponModItem}, with or
 * without TaCZ.
 */
@Mod.EventBusSubscriber(modid = "xlvlib")
public final class MainhandTriggerHandler {
    private MainhandTriggerHandler() { }

    @SubscribeEvent
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (event.getSlot() != EquipmentSlot.MAINHAND) return;
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) return;
        ItemStack weapon = event.getTo();
        if (weapon == null || weapon.isEmpty()) return;
        for (InstalledWeaponMod installed : WeaponMods.readInstalled(weapon)) {
            TriggeredEffects.apply(player, installed.stack(), TriggeredEffects.ON_EQUIP);
        }
    }
}
