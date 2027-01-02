package com.xlxyvergil.xlvlib.client;

import com.xlxyvergil.xlvlib.riven.RivenData;
import com.xlxyvergil.xlvlib.riven.RivenDisplaySnapshot;
import com.xlxyvergil.xlvlib.riven.RivenItem;
import com.xlxyvergil.xlvlib.modding.ModCardItem;
import com.xlxyvergil.xlvlib.weapon.WeaponModNbt;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModHosts;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModModelPaths;
import java.util.HashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;

/** Discovers complete model IDs on each reload and decorates all registered card hosts. */
@EventBusSubscriber(modid = "xlvlib", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class WeaponModModels {
    private static volatile Set<ResourceLocation> hosts = Set.of();
    private WeaponModModels() { }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        Set<ResourceLocation> nextHosts = new HashSet<>();
        BuiltInRegistries.ITEM.forEach(item -> {
            if (item instanceof WeaponModItem || item instanceof ModCardItem) nextHosts.add(BuiltInRegistries.ITEM.getKey(item));
        });
        hosts = Set.copyOf(nextHosts);
        Minecraft.getInstance().getResourceManager().listResources("models/item", id -> {
            String path = id.getPath();
            return path.endsWith(".json") && (path.startsWith("models/" + WeaponModModelPaths.ORDINARY_PREFIX)
                    || path.startsWith("models/" + WeaponModModelPaths.RIVEN_PREFIX));
        }).keySet().forEach(file -> {
            String path = file.getPath();
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(file.getNamespace(), path.substring(7, path.length() - 5));
            if (WeaponModModelPaths.ordinaryDefinition(id) != null || WeaponModModelPaths.rivenType(id) != null) {
                event.register(ModelResourceLocation.standalone(id));
            }
        });
    }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult event) {
        for (ResourceLocation id : hosts) {
            ModelResourceLocation key = ModelResourceLocation.inventory(id);
            BakedModel model = event.getModels().get(key);
            if (model != null) event.getModels().put(key, new CardModel(model));
        }
    }

    private static final class CardModel extends BakedModelWrapper<BakedModel> {
        private final ItemOverrides overrides = new ItemOverrides() {
            @Override
            public BakedModel resolve(BakedModel original, ItemStack stack, @Nullable ClientLevel level,
                    @Nullable LivingEntity entity, int seed) {
                ResourceLocation id = WeaponModNbt.readVariantId(stack);
                ResourceLocation modelId = null;
                if (id != null && stack.getItem() instanceof RivenItem) {
                    boolean sample = RivenDisplaySnapshot.isDisplay(stack) && RivenDisplaySnapshot.snapshot().stream()
                            .anyMatch(entry -> entry.type().equals(id));
                    if ((sample || RivenData.from(stack) != null) && id.getNamespace().equals("xlvlib")) {
                        modelId = WeaponModModelPaths.riven(id);
                    }
                } else if (id != null && stack.getItem() instanceof WeaponModItem) {
                    if (WeaponModHosts.matches(stack, WeaponModHosts.header(id))) {
                        modelId = WeaponModModelPaths.ordinary(id);
                    }
                } else if (id != null && stack.getItem() instanceof ModCardItem card) {
                    var definition = card.modCardDefinition(stack);
                    if (definition != null && id.equals(definition.id())) {
                        modelId = WeaponModModelPaths.ordinary(id);
                    }
                }
                if (modelId != null) {
                    var manager = Minecraft.getInstance().getModelManager();
                    BakedModel selected = manager.getModel(ModelResourceLocation.standalone(modelId));
                    if (selected != null && selected != manager.getMissingModel()) {
                        BakedModel resolved = selected.getOverrides().resolve(selected, stack, level, entity, seed);
                        return resolved == null ? selected : resolved;
                    }
                }
                BakedModel fallback = originalModel.getOverrides().resolve(originalModel, stack, level, entity, seed);
                return fallback == null ? originalModel : fallback;
            }
        };
        CardModel(BakedModel original) { super(original); }
        @Override public ItemOverrides getOverrides() { return overrides; }
    }
}
