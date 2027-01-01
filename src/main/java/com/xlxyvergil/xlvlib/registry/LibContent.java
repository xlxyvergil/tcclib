package com.xlxyvergil.xlvlib.registry;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.fusion.FusionVesselItem;
import com.xlxyvergil.xlvlib.modding.FormaItem;
import com.xlxyvergil.xlvlib.modding.LibBlockItem;
import com.xlxyvergil.xlvlib.modding.LibItem;
import com.xlxyvergil.xlvlib.modding.OrokinCatalystItem;
import com.xlxyvergil.xlvlib.riftsilver.RiftSilverItem;
import com.xlxyvergil.xlvlib.riven.RivenItem;
import com.xlxyvergil.xlvlib.recipe.FusionVesselCombineRecipe;
import com.xlxyvergil.xlvlib.recipe.FusionVesselCombineRecipeSerializer;
import com.xlxyvergil.xlvlib.recipe.KuvaConversionManager;
import com.xlxyvergil.xlvlib.recipe.KuvaConversionRecipe;
import com.xlxyvergil.xlvlib.recipe.KuvaConversionRecipeSerializer;
import com.xlxyvergil.xlvlib.recipe.ShopCatalogManager;
import com.xlxyvergil.xlvlib.recipe.ShopEntryRecipe;
import com.xlxyvergil.xlvlib.recipe.ShopEntryRecipeSerializer;
import com.xlxyvergil.xlvlib.workbench.RivenWorkbenchBlock;
import com.xlxyvergil.xlvlib.workbench.RivenWorkbenchBlockEntity;
import com.xlxyvergil.xlvlib.workbench.TeshinWorkbenchBlock;
import com.xlxyvergil.xlvlib.workbench.WorkbenchCoreBlockEntity;
import com.xlxyvergil.xlvlib.workbench.loot.SetFusionCountFunction;
import com.xlxyvergil.xlvlib.workbench.menu.RivenWorkbenchMenu;
import com.xlxyvergil.xlvlib.workbench.menu.TeshinShopMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * XLVLib 公共道具 / 方块 / 方块实体 / 菜单 / 配方类型与序列化器 / 战利品函数 的统一注册表。
 *
 * <p>全部注册在 {@code xlvlib:} 命名空间下：融合容器、泰辛工作台、裂罅工作台，以及基础父卡
 * {@code xlvlib:riven}（通用型）与未揭秘模型物品 {@code xlvlib:riven_unidentified}。
 * 具体的 8 类型定制裂罅卡由内容扩展注册（更高优先级成为主宿主）。</p>
 *
 * <p><b>1.21.1（NeoForge 21.1.x）迁移</b>：注册表用 {@code DeferredRegister.create(Registries.X, MODID)} 与
 * {@link DeferredHolder}；菜单工厂用 {@link IMenuTypeExtension#create}；战利品函数类型改为
 * {@code LootItemFunctionType<SetFusionCountFunction>} + {@code MapCodec} 构造。</p>
 */
public final class LibContent {

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(Registries.BLOCK, Xlvlib.MODID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(Registries.ITEM, Xlvlib.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Xlvlib.MODID);
    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(Registries.MENU, Xlvlib.MODID);
    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, Xlvlib.MODID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, Xlvlib.MODID);
    public static final DeferredRegister<LootItemFunctionType<?>> LOOT_FUNCTIONS =
            DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, Xlvlib.MODID);

    // ---------------- 方块 ----------------

    public static final DeferredHolder<Block, Block> TESHIN_WORKBENCH = BLOCKS.register("teshin_workbench",
            () -> new TeshinWorkbenchBlock(BlockBehaviour.Properties.of()
                    .strength(3.0F, 6.0F)
                    .lightLevel(state -> 8)
                    .noOcclusion()));

    public static final DeferredHolder<Block, Block> RIVEN_WORKBENCH = BLOCKS.register("riven_workbench",
            () -> new RivenWorkbenchBlock(BlockBehaviour.Properties.of()
                    .strength(3.0F, 6.0F)
                    .requiresCorrectToolForDrops()
                    .lightLevel(state -> 7)
                    .noOcclusion()));

    public static final DeferredHolder<Item, Item> TESHIN_WORKBENCH_ITEM = ITEMS.register("teshin_workbench",
            () -> new LibBlockItem(TESHIN_WORKBENCH.get(), new Item.Properties().rarity(Rarity.RARE)));

    public static final DeferredHolder<Item, Item> RIVEN_WORKBENCH_ITEM = ITEMS.register("riven_workbench",
            () -> new LibBlockItem(RIVEN_WORKBENCH.get(), new Item.Properties().stacksTo(1).rarity(LibRarities.RIFT)));

    // ---------------- 物品 ----------------

    /** Slot-group owners register ordinary card hosts under the same full IDs. */
    public static final DeferredHolder<Item, Item> NORMAL = ITEMS.register("normal",
            () -> new com.xlxyvergil.xlvlib.weapon.api.WeaponModItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> SPECIAL = ITEMS.register("special",
            () -> new com.xlxyvergil.xlvlib.weapon.api.WeaponModItem(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Item, Item> ARCANE = ITEMS.register("arcane",
            () -> new com.xlxyvergil.xlvlib.weapon.api.WeaponModItem(new Item.Properties().stacksTo(1)));

    /** 融合容器（内融核心承载物）。 */
    public static final DeferredHolder<Item, Item> FUSION_VESSEL = ITEMS.register("fusion_vessel",
            () -> new FusionVesselItem(new Item.Properties().stacksTo(64).rarity(Rarity.RARE)));

    public static final DeferredHolder<Item, Item> RIFT_SILVER = ITEMS.register("rift_silver",
            () -> new RiftSilverItem(new Item.Properties().rarity(LibRarities.RIFT)));

    /** 未揭秘裂罅（库提供模型与基础物品）。 */
    public static final DeferredHolder<Item, Item> RIVEN_UNIDENTIFIED = ITEMS.register("riven_unidentified",
            () -> new LibItem(new Item.Properties().stacksTo(64).rarity(LibRarities.RIFT)));

    /** 基础父卡宿主（默认仅通用型 riven_general；扩展注册的 8 类型定制卡优先级更高）。 */
    public static final DeferredHolder<Item, Item> RIVEN = ITEMS.register("riven",
            () -> new RivenItem(RivenItem.defaultProperties()));

    /** 奥罗金催化剂（xlvlib:orokin_catalyst）：可堆叠 64 的改装材料，用于永久催化装备（容量 30 → 60）。 */
    public static final DeferredHolder<Item, Item> OROKIN_CATALYST = ITEMS.register("orokin_catalyst",
            () -> new OrokinCatalystItem(new Item.Properties().stacksTo(64).rarity(Rarity.RARE)));

    /** Forma（xlvlib:forma）：可堆叠 64 的改装材料，用于把空改装槽设置为指定极性。 */
    public static final DeferredHolder<Item, Item> FORMA = ITEMS.register("forma",
            () -> new FormaItem(new Item.Properties().stacksTo(64).rarity(Rarity.RARE)));

    // ---------------- 方块实体 ----------------

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RivenWorkbenchBlockEntity>> RIVEN_WORKBENCH_BE =
            BLOCK_ENTITIES.register("riven_workbench",
                    () -> BlockEntityType.Builder.of(RivenWorkbenchBlockEntity::new, RIVEN_WORKBENCH.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WorkbenchCoreBlockEntity>> TESHIN_WORKBENCH_BE =
            BLOCK_ENTITIES.register("teshin_workbench",
                    () -> BlockEntityType.Builder.of(WorkbenchCoreBlockEntity::new, TESHIN_WORKBENCH.get()).build(null));

    // ---------------- 菜单 ----------------

    public static final DeferredHolder<MenuType<?>, MenuType<RivenWorkbenchMenu>> RIVEN_WORKBENCH_MENU =
            MENU_TYPES.register("riven_workbench",
                    () -> IMenuTypeExtension.create((windowId, inv, data) ->
                            new RivenWorkbenchMenu(windowId, inv, data.readBlockPos())));

    public static final DeferredHolder<MenuType<?>, MenuType<TeshinShopMenu>> TESHIN_SHOP =
            MENU_TYPES.register("teshin_shop",
                    () -> IMenuTypeExtension.create((windowId, inv, data) ->
                            new TeshinShopMenu(windowId, inv, data.readBlockPos())));

    // ---------------- 配方类型 / 序列化器 ----------------

    public static final DeferredHolder<RecipeType<?>, RecipeType<KuvaConversionRecipe>> KUVA_CONVERSION_TYPE =
            RECIPE_TYPES.register("kuva_conversion", () -> new RecipeType<KuvaConversionRecipe>() {
                @Override
                public String toString() {
                    return "xlvlib:kuva_conversion";
                }
            });

    public static final DeferredHolder<RecipeType<?>, RecipeType<ShopEntryRecipe>> SHOP_ENTRY_TYPE =
            RECIPE_TYPES.register("shop_entry", () -> new RecipeType<ShopEntryRecipe>() {
                @Override
                public String toString() {
                    return "xlvlib:shop_entry";
                }
            });

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<FusionVesselCombineRecipe>> FUSION_VESSEL_COMBINE =
            RECIPE_SERIALIZERS.register("fusion_vessel_combine", FusionVesselCombineRecipeSerializer::new);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<KuvaConversionRecipe>> KUVA_CONVERSION =
            RECIPE_SERIALIZERS.register("kuva_conversion", KuvaConversionRecipeSerializer::new);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ShopEntryRecipe>> SHOP_ENTRY =
            RECIPE_SERIALIZERS.register("shop_entry", ShopEntryRecipeSerializer::new);

    // ---------------- 战利品函数 ----------------

    public static final DeferredHolder<LootItemFunctionType<?>, LootItemFunctionType<SetFusionCountFunction>> SET_FUSION_COUNT =
            LOOT_FUNCTIONS.register("set_fusion_count",
                    () -> new LootItemFunctionType<>(SetFusionCountFunction.CODEC));

    /** 全部 Lib 注册的改装件宿主：三个普通槽组宿主与已揭示裂罅（供 JEI 等遍历）。 */
    public static List<DeferredHolder<Item, Item>> ordered() {
        List<DeferredHolder<Item, Item>> out = new ArrayList<>();
        out.add(NORMAL);
        out.add(SPECIAL);
        out.add(ARCANE);
        out.add(RIVEN);
        return out;
    }

    private LibContent() {
    }

    /** 全部 DeferredRegister 挂到 mod 事件总线（顺序：方块 → 物品 → 方块实体 → 菜单 → 配方 → 战利品）。 */
    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        MENU_TYPES.register(bus);
        RECIPE_TYPES.register(bus);
        RECIPE_SERIALIZERS.register(bus);
        LOOT_FUNCTIONS.register(bus);
    }

    /** 客户端配方表来源（KuvaConversionManager / ShopCatalogManager）由库自己登记。 */
    public static void registerClientRecipeSources(Supplier<net.minecraft.world.item.crafting.RecipeManager> source) {
        KuvaConversionManager.registerClientSource(source);
        ShopCatalogManager.registerClientSource(source);
    }
}
