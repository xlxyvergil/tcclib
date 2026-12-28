package com.xlxyvergil.xlvlib.loot;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.config.LibConfig;
import com.xlxyvergil.xlvlib.registry.LibContent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Set;

/**
 * XLVLib 自制改装材料（{@code xlvlib:orokin_catalyst} 与 {@code xlvlib:forma}）的战利品注入。
 *
 * <p>从 XLCC 迁入：出现范围与默认概率/数量保持原样——下界五张箱子表（下界要塞、堡垒遗迹四类）与末地城宝箱，
 * 各为独立低几率池，默认几率 0.05（5%）、每次命中 1 个；远古城市不追加。数据仍读 {@link LibConfig} 的
 * {@code orokin_catalyst_loot.*} / {@code forma_loot.*}（现有默认值与原 XLCC 配置相同）。</p>
 *
 * <p>XLCC 已删除同名池，同装时不会双倍注入；融合容器与未揭秘裂罅仍由内容模组的战利品处理器负责，本类不触碰。
 * 池名使用 {@code xlvlib_orokin_catalyst} / {@code xlvlib_forma}（新命名空间，无需兼容旧池名）。</p>
 */
@Mod.EventBusSubscriber(modid = Xlvlib.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class LibModdingLootHandler {

    /** 原版箱子表的稳定 id（纯字符串，不依赖世界）。 */
    public static final Set<ResourceLocation> NETHER_TABLES = Set.of(
            new ResourceLocation("minecraft", "chests/nether_bridge"),
            new ResourceLocation("minecraft", "chests/bastion_treasure"),
            new ResourceLocation("minecraft", "chests/bastion_other"),
            new ResourceLocation("minecraft", "chests/bastion_bridge"),
            new ResourceLocation("minecraft", "chests/bastion_hoglin_stable")
    );
    public static final ResourceLocation END_CITY_TABLE = new ResourceLocation("minecraft", "chests/end_city_treasure");

    /** 战利品目标区域分类（供注入逻辑与回归测试共用）。 */
    public enum Region {
        NETHER,
        END
    }

    private LibModdingLootHandler() {
    }

    /** 给定箱子表 id 是否属于本库的改装材料注入范围；不在范围内返回 {@code null}（远古城市等不追加）。 */
    @Nullable
    public static Region regionOf(@Nullable ResourceLocation id) {
        if (id == null) {
            return null;
        }
        if (NETHER_TABLES.contains(id)) {
            return Region.NETHER;
        }
        return END_CITY_TABLE.equals(id) ? Region.END : null;
    }

    /** 概率/数量是否构成有效掉落配置（与原 XLCC addItemPool 的校验一致）。 */
    public static boolean isValidDropConfig(float chance, int minCount, int maxCount) {
        return chance > 0.0F && minCount > 0 && minCount <= maxCount;
    }

    @SubscribeEvent
    public static void onLootTableLoad(LootTableLoadEvent event) {
        Region region = regionOf(event.getName());
        if (region == null) {
            return;
        }
        boolean nether = region == Region.NETHER;
        float catalystChance = nether ? LibConfig.orokinCatalystLootNetherChance() : LibConfig.orokinCatalystLootEndChance();
        int catalystMin = nether ? LibConfig.orokinCatalystLootNetherMin() : LibConfig.orokinCatalystLootEndMin();
        int catalystMax = nether ? LibConfig.orokinCatalystLootNetherMax() : LibConfig.orokinCatalystLootEndMax();
        float formaChance = nether ? LibConfig.formaLootNetherChance() : LibConfig.formaLootEndChance();
        int formaMin = nether ? LibConfig.formaLootNetherMin() : LibConfig.formaLootEndMin();
        int formaMax = nether ? LibConfig.formaLootNetherMax() : LibConfig.formaLootEndMax();
        addItemPool(event.getTable(), "xlvlib_orokin_catalyst", LibContent.OROKIN_CATALYST.get(),
                catalystChance, catalystMin, catalystMax);
        addItemPool(event.getTable(), "xlvlib_forma", LibContent.FORMA.get(),
                formaChance, formaMin, formaMax);
    }

    /**
     * 追加一个独立稀有物品池：沿用融合容器的 {@code UniformGenerator.between(2-n,1)} 低几率模型，
     * 每次命中随机产生 {@code min..max} 个普通可堆叠物品。
     */
    private static void addItemPool(LootTable table, String name, Item item, float chance, int minCount, int maxCount) {
        if (!isValidDropConfig(chance, minCount, maxCount)) {
            return;
        }
        int n = (int) Math.round(1.0 / chance);
        int minRoll = 2 - n;
        LootPool pool = LootPool.lootPool()
                .name(name)
                .setRolls(UniformGenerator.between(minRoll, 1))
                .add(LootItem.lootTableItem(item)
                        .apply(SetItemCountFunction.setCount(UniformGenerator.between(minCount, maxCount))))
                .build();
        table.addPool(pool);
    }
}
