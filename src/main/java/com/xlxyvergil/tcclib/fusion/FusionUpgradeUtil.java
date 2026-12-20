package com.xlxyvergil.tcclib.fusion;

import com.xlxyvergil.tcclib.registry.LibRarities;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.weapon.api.WeaponModItem;
import com.xlxyvergil.tcclib.weapon.api.WeaponModRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

import javax.annotation.Nullable;

/**
 * 融合升级规则的唯一实现（TCCLib 0.3.0 自 TCC 下沉）：NBT 读写、等级上限、EBC、成长公式、
 * level_scale_blacklist、升级消耗、分解产出与出售估值。
 *
 * <p>数值由 {@link EngineSettings.Provider} 提供（TCC 注册读取自身配置的适配器；无注册时用库默认值）。</p>
 *
 * <p>1.21.1：自定义 NBT 走 {@link ItemNbtHelper}（{@code minecraft:custom_data} 组件）；稀有度取
 * {@link ItemStack#getRarity()}（物品栈的 {@code minecraft:rarity} 组件）。</p>
 */
public class FusionUpgradeUtil {

    private static final String NBT_KEY_LEVEL = "tcclib_fusion_level";

    private FusionUpgradeUtil() {
    }

    // NBT 读写

    /** 读取改装件当前等级；无 NBT 标签时为 0，并夹到 [0, 稀有度封顶等级]。 */
    public static int getLevel(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        int level = 0;
        if (tag.contains(NBT_KEY_LEVEL)) {
            level = tag.getInt(NBT_KEY_LEVEL);
        }
        level = Math.max(0, level);
        int maxLevel = getMaxLevel(stack);
        if (maxLevel <= 0) {
            // 关闭等级的物品恒为 0，手工写入的旧/伪造等级也不生效
            return 0;
        }
        return Math.min(level, maxLevel);
    }

    public static void setLevel(ItemStack stack, int level) {
        ItemNbtHelper.updateTag(stack, tag -> tag.putInt(NBT_KEY_LEVEL, Math.max(0, level)));
    }

    // 配置读取（经 EngineSettings.Provider）

    /** 指定稀有度的封顶等级；只有 COMMON/UNCOMMON/RARE/EPIC 与 RIFT 参与升级体系，其余返回 0。 */
    public static int getMaxLevel(@Nullable Rarity rarity) {
        if (rarity == null) {
            return 0;
        }
        if (!isKnownRarity(rarity)) {
            return 0;
        }
        int fallback = EngineSettings.defaultMaxLevel(rarity);
        try {
            return Math.max(0, EngineSettings.provider().maxLevel(rarity, fallback));
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    /**
     * 该物品栈实际生效的封顶等级：优先取 {@link WeaponModRegistry} 登记的物品级规则
     * （关闭等级返回 0、固定等级返回指定值），未登记或沿用稀有度时回退 {@link #getMaxLevel(Rarity)}。
     */
    public static int getMaxLevel(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        Rarity rarity = stack.getRarity();
        return WeaponModRegistry.resolveMaxLevel(stack, getMaxLevel(rarity));
    }

    /** 指定稀有度的 EBC（基础内融核心消耗）。 */
    public static int getEBC(@Nullable Rarity rarity) {
        if (rarity == null) {
            return 0;
        }
        if (!isKnownRarity(rarity)) {
            return 0;
        }
        int fallback = EngineSettings.defaultEbc(rarity);
        try {
            return Math.max(0, EngineSettings.provider().ebc(rarity, fallback));
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    /** 该物品栈实际生效的基础 EBC：固定等级规则显式指定了 EBC 时优先，否则回退稀有度默认口径。 */
    public static int getEBC(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        Rarity rarity = stack.getRarity();
        return WeaponModRegistry.resolveEbc(stack, getEBC(rarity));
    }

    private static boolean isKnownRarity(Rarity rarity) {
        return rarity == LibRarities.RIFT || rarity == Rarity.COMMON || rarity == Rarity.UNCOMMON
                || rarity == Rarity.RARE || rarity == Rarity.EPIC;
    }

    // 分解判定

    /**
     * 是否可作为内融核心分解 / 升级 / 出售对象：{@link WeaponModItem}（含裂罅）且稀有度在升级体系内。
     */
    public static boolean isDecomposable(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (!(stack.getItem() instanceof WeaponModItem)) {
            return false;
        }
        return FusionData.from(stack).isUpgradeable();
    }

    /** 单件分解 / 出售产出；{@code <= 0} 视为不可出售。 */
    public static int sellValue(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        // 内融容器：卖掉等于把里面的核心倒回工作台池；空容器不值钱。
        if (stack.getItem() instanceof FusionVesselItem) {
            return Math.max(0, FusionVesselItem.getFusionCount(stack));
        }
        if (!isDecomposable(stack)) {
            return 0;
        }
        FusionData data = FusionData.from(stack);
        return Math.max(0, getDecompositionOutput(data.rarity(), data.level()));
    }

    // 公式计算

    public static double getActualValue(double baseValue, FusionData data) {
        return getActualValue(baseValue, data.level(), data.rarity());
    }

    /**
     * 实际值 = 0 级基础值 × (等级 + 1)，截断到 4 位小数（不是四舍五入）。
     * rarity 为 null（非可升级改装件）时直接返回基础值。
     */
    public static double getActualValue(double baseValue, int level, @Nullable Rarity rarity) {
        if (rarity == null) {
            return baseValue;
        }
        double raw = baseValue * (level + 1);
        return (int) (raw * 10000.0) / 10000.0;
    }

    /** 带属性注册名的等级缩放：属性在 level_scale_blacklist 中时原样返回基础值。 */
    public static double getActualValue(double baseValue, int level, @Nullable Rarity rarity, @Nullable String attributeId) {
        if (attributeId != null && rarity != null && isLevelScaleExcluded(attributeId)) {
            return baseValue;
        }
        return getActualValue(baseValue, level, rarity);
    }

    public static boolean isLevelScaleExcluded(@Nullable String attributeId) {
        if (attributeId == null) {
            return false;
        }
        try {
            for (String id : EngineSettings.provider().levelScaleBlacklist()) {
                if (attributeId.equals(id)) {
                    return true;
                }
            }
        } catch (Exception ignored) {
            // 配置未加载时按不排除处理
        }
        return false;
    }

    /** 从 0 级升至 targetLevel 所需内融核心总数：EBC × (2^targetLevel - 1)；targetLevel ≤ 0 返回 0。 */
    public static int getUpgradeCost(int targetLevel, Rarity rarity) {
        if (targetLevel <= 0) {
            return 0;
        }
        int ebc = getEBC(rarity);
        return cumulativeCost(targetLevel, ebc);
    }

    /** 按该栈实际生效的 EBC（含物品级固定等级规则）计算从 0 升到 targetLevel 的累计消耗。 */
    public static int getUpgradeCost(int targetLevel, FusionData data) {
        if (targetLevel <= 0 || data == null) {
            return 0;
        }
        return cumulativeCost(targetLevel, data.ebc());
    }

    /** 累计消耗 = EBC × (2^target − 1)，用 long 计算并夹到 int 上限，避免自定义高等级溢出。 */
    private static int cumulativeCost(int targetLevel, int ebc) {
        if (targetLevel <= 0 || ebc <= 0) {
            return 0;
        }
        if (targetLevel >= 31) {
            return Integer.MAX_VALUE;
        }
        long cost = (long) ebc * ((1L << targetLevel) - 1L);
        return cost >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) cost;
    }

    /** 分解产出：COMMON (10/3)×L+5，UNCOMMON 7.5×L+10，RARE 12.5×L+15，EPIC/RIFT (1+L)×20。 */
    public static int getDecompositionOutput(@Nullable Rarity rarity, int level) {
        if (rarity == null) {
            return 0;
        }
        if (rarity == LibRarities.RIFT) {
            return (1 + level) * 20;
        }
        if (rarity == Rarity.COMMON) {
            return (int) Math.floor((10.0 / 3.0) * level + 5);
        }
        if (rarity == Rarity.UNCOMMON) {
            return (int) Math.floor(7.5 * level + 10);
        }
        if (rarity == Rarity.RARE) {
            return (int) Math.floor(12.5 * level + 15);
        }
        if (rarity == Rarity.EPIC) {
            return (1 + level) * 20;
        }
        return 0;
    }
}
