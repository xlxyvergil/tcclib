package com.xlxyvergil.xlvlib.combo;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.server.level.ServerPlayer;

/**
 * XLVLib 连击获取的通用扩展点：内容模组注册 provider，返回近战命中时额外增加的连击数。
 * 整数部分必定增加，小数部分按概率额外增加 1；异常或无效值按 0 处理。
 */
public final class ComboGainBonusApi {
    @FunctionalInterface
    public interface Provider {
        /** 返回额外连击值（0.2 = 20% 几率 +1，1.2 = 必加 1 且 20% 几率再加 1）。 */
        double bonus(ServerPlayer player);
    }

    private static final List<Provider> PROVIDERS = new CopyOnWriteArrayList<>();

    private ComboGainBonusApi() { }

    public static void register(Provider provider) {
        if (provider != null) PROVIDERS.add(provider);
    }

    /** 汇总所有已注册 provider 的额外连击值；单个 provider 失败不影响其他加成。 */
    public static double sum(ServerPlayer player) {
        double total = 0.0;
        for (Provider provider : PROVIDERS) {
            try {
                double value = provider.bonus(player);
                if (Double.isFinite(value) && value > 0.0) total += value;
            } catch (RuntimeException ignored) {
                // 单个内容模组的 provider 出错时跳过，不阻断本次命中结算。
            }
        }
        return Double.isFinite(total) ? total : 0.0;
    }
}
