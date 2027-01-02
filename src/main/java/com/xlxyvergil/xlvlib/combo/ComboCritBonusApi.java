package com.xlxyvergil.xlvlib.combo;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.server.level.ServerPlayer;

/**
 * XLVLib 暴击判定的通用扩展点：内容模组注册 provider，按玩家当前状态返回额外加算暴击率。
 * 回调只在近战直接命中且连击倍率 &gt; 0 的暴击事件内被调用，所有已注册 provider 的结果加算合并。
 */
public final class ComboCritBonusApi {
    @FunctionalInterface
    public interface Provider {
        /** 返回本次需要加算到暴击判定的暴击率（0.1 = +10%）；异常或无效值按 0 处理。 */
        double bonus(ServerPlayer player, int comboMultiplier);
    }

    private static final List<Provider> PROVIDERS = new CopyOnWriteArrayList<>();

    private ComboCritBonusApi() { }

    public static void register(Provider provider) {
        if (provider != null) PROVIDERS.add(provider);
    }

    /** 汇总所有已注册 provider 的加算暴击率；单个 provider 失败不影响其他加成。 */
    public static double sum(ServerPlayer player, int comboMultiplier) {
        double total = 0.0;
        for (Provider provider : PROVIDERS) {
            try {
                double value = provider.bonus(player, comboMultiplier);
                if (Double.isFinite(value) && value > 0.0) total += value;
            } catch (RuntimeException ignored) {
                // 单个内容模组的 provider 出错时跳过，不阻断本次暴击结算。
            }
        }
        return Double.isFinite(total) ? total : 0.0;
    }
}
