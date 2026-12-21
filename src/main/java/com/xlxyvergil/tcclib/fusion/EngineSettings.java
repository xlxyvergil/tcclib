package com.xlxyvergil.tcclib.fusion;

import com.xlxyvergil.tcclib.registry.LibRarities;
import net.minecraft.world.item.Rarity;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 融合升级 / 裂罅 / 融合容器的数值配置面。
 *
 * <p>算法在 TCCLib 内，数值由 {@link Provider} 提供：默认实现即 0.3.0 的出厂默认值；
 * 内容模组（TCC）可在入口用 {@link #setProvider(Provider)} 注册读取自身配置文件的适配器，
 * 原有配置键继续生效。库单独加载时使用默认值。</p>
 */
public final class EngineSettings {

    public interface Provider {
        int maxLevel(@Nullable Rarity rarity, int defaultMaxLevel);

        int ebc(@Nullable Rarity rarity, int defaultEbc);

        List<? extends String> levelScaleBlacklist();

        int rivenCostBase();

        int rivenCostIncrement();

        int rivenCostMaxIncrements();

        int rivenCostCap();

        int rivenMaxLocks();

        double rivenRollNegativeChance();

        int fusionVesselCapacity();

        /**
         * 融合等级的显示偏移（纯呈现层，默认 0 = 显示内部 0-based 等级）。
         *
         * <p>只影响 {@link FusionData} 的显示换算与强化页的呈现边界；不改变内部等级、NBT、
         * 属性倍率、费用或任何网络字段。default 方法保证旧的 {@code Provider} 实现源码/二进制兼容。</p>
         */
        default int displayRankOffset() {
            return 0;
        }
    }

    /** 0.3.0 出厂默认值（与 TCC 原配置默认值一致）。 */
    private static final Provider DEFAULTS = new Provider() {
        @Override
        public int maxLevel(@Nullable Rarity rarity, int defaultMaxLevel) {
            return defaultMaxLevel;
        }

        @Override
        public int ebc(@Nullable Rarity rarity, int defaultEbc) {
            return defaultEbc;
        }

        @Override
        public List<? extends String> levelScaleBlacklist() {
            return List.of("taa:explosion_enabled", "taa:ignitefire", "taa:silencenew",
                    "taa:explosion_knockbacknew", "taa:explosion_destroy_blocknew");
        }

        @Override
        public int rivenCostBase() {
            return 900;
        }

        @Override
        public int rivenCostIncrement() {
            return 260;
        }

        @Override
        public int rivenCostMaxIncrements() {
            return 10;
        }

        @Override
        public int rivenCostCap() {
            return 3500;
        }

        @Override
        public int rivenMaxLocks() {
            return 3;
        }

        @Override
        public double rivenRollNegativeChance() {
            return 0.30D;
        }

        @Override
        public int fusionVesselCapacity() {
            return 655200;
        }
    };

    private static volatile Provider provider = DEFAULTS;

    private EngineSettings() {
    }

    public static void setProvider(Provider newProvider) {
        provider = newProvider == null ? DEFAULTS : newProvider;
    }

    public static Provider provider() {
        return provider;
    }

    /**
     * 当前生效的融合等级显示偏移。读取 provider 的 {@link Provider#displayRankOffset()}；
     * 旧实现、空 provider 或读取抛异常时一律回退 0（旧行为）。
     */
    public static int displayRankOffset() {
        try {
            Provider current = provider;
            return current == null ? 0 : current.displayRankOffset();
        } catch (RuntimeException | LinkageError failure) {
            return 0;
        }
    }

    /** 默认稀有度等级上限（内置口径：COMMON/UNCOMMON 10，RARE/EPIC 12，RIFT 12）。 */
    public static int defaultMaxLevel(@Nullable Rarity rarity) {
        if (rarity == null) {
            return 0;
        }
        if (rarity == LibRarities.RIFT) {
            return 12;
        }
        if (rarity == Rarity.COMMON || rarity == Rarity.UNCOMMON) {
            return 10;
        }
        if (rarity == Rarity.RARE || rarity == Rarity.EPIC) {
            return 12;
        }
        return 0;
    }

    /** 默认 EBC（COMMON 10 / UNCOMMON 20 / RARE 30 / EPIC 40 / RIFT 40）。 */
    public static int defaultEbc(@Nullable Rarity rarity) {
        if (rarity == null) {
            return 0;
        }
        if (rarity == LibRarities.RIFT || rarity == Rarity.EPIC) {
            return 40;
        }
        if (rarity == Rarity.RARE) {
            return 30;
        }
        if (rarity == Rarity.UNCOMMON) {
            return 20;
        }
        if (rarity == Rarity.COMMON) {
            return 10;
        }
        return 0;
    }
}
