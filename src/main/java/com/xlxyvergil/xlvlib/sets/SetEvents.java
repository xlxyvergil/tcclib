package com.xlxyvergil.xlvlib.sets;

import com.mojang.logging.LogUtils;
import com.xlxyvergil.xlvlib.Xlvlib;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import java.io.IOException;
import java.util.*;

/** Loads and validates owned set definitions. No gameplay events or player state are managed here. */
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
                        SetDefinition parsed = SetDefinition.parse(reader);
                        next.put(id, parsed.resolve(
                                modId -> ModList.get() != null && ModList.get().isLoaded(modId),
                                SetEffects::hasSource));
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
}
