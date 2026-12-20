package com.xlxyvergil.tcclib.weapon.api;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * 改装件扩展注册表：供其他模组为自己的 {@link WeaponModItem} 选择等级规则。
 *
 * <p>普通改装件只要继承 {@link WeaponModItem} 并注册物品就能安装；是否再登记到本表是可选的。
 * 未登记的物品保持原有行为：按物品稀有度走 {@link com.xlxyvergil.tcclib.fusion.EngineSettings}
 * （TCC 配置可调）的默认等级上限与 EBC。</p>
 *
 * <p>登记只保存物品引用与规则，不创建物品、不改物品注册；必须在客户端与服务端都会执行的
 * common 初始化代码里调用（通常在物品 {@code DeferredRegister} 建好之后）。</p>
 */
public final class WeaponModRegistry {

    public enum LevelMode {
        /** 不参与融合等级体系：不能强化，等级恒为 0。 */
        NONE,
        /** 沿用原版式默认口径：按稀有度由 EngineSettings.Provider 决定上限与 EBC。 */
        RARITY_DEFAULT,
        /** 固定等级上限；EBC 可显式指定，未指定时仍取该物品当前稀有度的默认 EBC。 */
        FIXED
    }

    /**
     * @param mode     等级模式
     * @param maxLevel FIXED 模式下的最大等级（1..30）；其他模式忽略
     * @param ebc      FIXED 模式下的基础消耗；0 表示沿用稀有度默认 EBC
     */
    public record LevelRule(LevelMode mode, int maxLevel, int ebc) {
        public LevelRule {
            Objects.requireNonNull(mode, "mode");
            if (mode == LevelMode.FIXED) {
                if (maxLevel < 1 || maxLevel > 30) {
                    throw new IllegalArgumentException("fixed maxLevel must be in 1..30, was " + maxLevel);
                }
                if (ebc < 0) {
                    throw new IllegalArgumentException("ebc must be >= 0, was " + ebc);
                }
            }
        }
    }

    private record Entry(Supplier<? extends Item> item, LevelRule rule) {
    }

    private static final List<Entry> ENTRIES = new CopyOnWriteArrayList<>();

    private WeaponModRegistry() {
    }

    /** 关闭融合等级：等级恒为 0，不进入强化/分解/出售的可升级改装件集合。 */
    public static LevelRule noLevels() {
        return new LevelRule(LevelMode.NONE, 0, 0);
    }

    /** 沿用原有按稀有度读取 EngineSettings 的等级上限与 EBC。 */
    public static LevelRule rarityDefault() {
        return new LevelRule(LevelMode.RARITY_DEFAULT, 0, 0);
    }

    /** 固定最大等级；升级消耗的基础 EBC 仍按该物品当前稀有度的默认值。 */
    public static LevelRule fixedLevels(int maxLevel) {
        return new LevelRule(LevelMode.FIXED, maxLevel, 0);
    }

    /**
     * 固定最大等级与基础 EBC：升到 target 级的累计消耗 = ebc × (2^target − 1)。
     * 适合自定义了原版 Rarity 之外稀有度、无法取默认 EBC 的改装件。
     */
    public static LevelRule fixedLevels(int maxLevel, int ebc) {
        if (ebc <= 0) {
            throw new IllegalArgumentException("explicit ebc must be > 0, was " + ebc);
        }
        return new LevelRule(LevelMode.FIXED, maxLevel, ebc);
    }

    /** 为已取得的物品实例登记等级规则（同一物品重复登记以最后一次为准）。 */
    public static void register(@Nullable Item item, @Nullable LevelRule rule) {
        if (item == null || rule == null) {
            return;
        }
        if (!(item instanceof WeaponModItem)) {
            throw new IllegalArgumentException("WeaponModRegistry only accepts WeaponModItem, got " + item);
        }
        register(() -> item, rule);
    }

    /**
     * 延迟登记：供应商可为 Forge {@code RegistryObject<Item>} / NeoForge {@code DeferredHolder} 或其他
     * 在注册表就绪后才能取到物品实例的 supplier。物品必须是 {@link WeaponModItem}。
     */
    public static void register(@Nullable Supplier<? extends Item> itemSupplier, @Nullable LevelRule rule) {
        if (itemSupplier == null || rule == null) {
            return;
        }
        ENTRIES.add(new Entry(itemSupplier, rule));
    }

    /** 查询一件物品显式登记的规则；未登记或供应商尚未就绪返回 null。后登记优先。 */
    @Nullable
    public static LevelRule ruleOf(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        Item target = stack.getItem();
        for (int i = ENTRIES.size() - 1; i >= 0; i--) {
            Entry entry = ENTRIES.get(i);
            Item item;
            try {
                item = entry.item().get();
            } catch (RuntimeException ignored) {
                continue;
            }
            if (item == target) {
                return target instanceof WeaponModItem ? entry.rule() : null;
            }
        }
        return null;
    }

    /** 解析该栈的封顶等级：显式规则优先，未登记沿用 fallback（EngineSettings 稀有度默认）。 */
    public static int resolveMaxLevel(ItemStack stack, int fallback) {
        int safeFallback = Math.max(0, fallback);
        LevelRule rule = ruleOf(stack);
        if (rule == null || rule.mode() == LevelMode.RARITY_DEFAULT) {
            return safeFallback;
        }
        if (rule.mode() == LevelMode.NONE) {
            return 0;
        }
        return rule.maxLevel();
    }

    /** 解析该栈的基础 EBC：FIXED 且显式 ebc > 0 时用显式值，否则沿用 fallback。 */
    public static int resolveEbc(ItemStack stack, int fallback) {
        int safeFallback = Math.max(0, fallback);
        LevelRule rule = ruleOf(stack);
        if (rule == null || rule.mode() != LevelMode.FIXED || rule.ebc() <= 0) {
            return safeFallback;
        }
        return rule.ebc();
    }
}
