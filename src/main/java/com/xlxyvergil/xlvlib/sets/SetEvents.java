package com.xlxyvergil.xlvlib.sets;

import com.mojang.logging.LogUtils;
import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.weapon.WeaponMods;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.io.IOException;
import java.util.*;

@Mod.EventBusSubscriber(modid = Xlvlib.MODID)
public final class SetEvents {
    private static final String DIR = "xlvlib_set_effects";
    private SetEvents() {}

    @SubscribeEvent public static void listeners(AddReloadListenerEvent event) {
        var owned = SetEffects.freeze();
        event.addListener(new SimplePreparableReloadListener<Map<ResourceLocation, SetDefinition>>() {
            @Override protected Map<ResourceLocation, SetDefinition> prepare(ResourceManager manager, ProfilerFiller profiler) {
                Map<ResourceLocation, SetDefinition> next = new HashMap<>();
                // One effective resource per path, including normal higher-priority datapack overrides.
                manager.listResources(DIR, key -> key.getPath().endsWith(".json")).forEach((path, resource) -> {
                    String file = path.getPath();
                    ResourceLocation id = path.withPath(file.substring(DIR.length() + 1, file.length() - 5));
                    if (!owned.contains(id)) {
                        LogUtils.getLogger().warn("Skipping unowned set {} in {}", path, resource.sourcePackId());
                        return;
                    }
                    try (var reader = resource.openAsReader()) {
                        next.put(id, SetDefinition.parse(reader));
                    } catch (IOException | RuntimeException ex) {
                        LogUtils.getLogger().error("Invalid set {} in {}", path, resource.sourcePackId(), ex);
                    }
                });
                return Map.copyOf(next);
            }
            @Override protected void apply(Map<ResourceLocation, SetDefinition> next, ResourceManager manager, ProfilerFiller profiler) {
                SetEffects.replace(next);
            }
        });
    }

    // Reload all players only after variant sources have also applied. A single login has its own event.
    @SubscribeEvent(priority = EventPriority.HIGH) public static void sync(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) event.getPlayers().forEach(SetEffects::refresh);
    }
    @SubscribeEvent(priority = EventPriority.HIGH) public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) SetEffects.refresh(player);
    }
    @SubscribeEvent(priority = EventPriority.HIGH) public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) SetEffects.refresh(player);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) SetEffects.logout(player);
    }
    private static Object mods(ItemStack stack) {
        return WeaponMods.hasModsKey(stack) ? stack.getTag().get(WeaponMods.KEY) : null;
    }
    @SubscribeEvent public static void equipment(LivingEquipmentChangeEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getSlot() != EquipmentSlot.MAINHAND && event.getSlot() != EquipmentSlot.OFFHAND) return;
        // Equipment changes include NBT-only writes. Ignore durability/ammo changes with identical installs.
        if (!Objects.equals(mods(event.getFrom()), mods(event.getTo()))) SetEffects.refresh(player);
    }
}
