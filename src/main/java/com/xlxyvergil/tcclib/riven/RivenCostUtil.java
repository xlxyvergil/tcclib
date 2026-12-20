package com.xlxyvergil.tcclib.riven;

import com.xlxyvergil.tcclib.fusion.EngineSettings;

/** 裂罅循环费用：步进累加到上限，每多锁一条翻倍（数值来自 {@link EngineSettings.Provider}）。 */
public final class RivenCostUtil {

    private RivenCostUtil() {
    }

    /** 单次循环费用，每多锁一条左移一位。 */
    public static int cost(int rolls, int locks) {
        EngineSettings.Provider cfg;
        try {
            cfg = EngineSettings.provider();
        } catch (RuntimeException exception) {
            cfg = null;
        }
        int base = cfg == null ? 900 : cfg.rivenCostBase();
        int increment = cfg == null ? 260 : cfg.rivenCostIncrement();
        int maxIncrements = Math.max(0, cfg == null ? 10 : cfg.rivenCostMaxIncrements());
        int cap = Math.max(1, cfg == null ? 3500 : cfg.rivenCostCap());
        int steps = Math.max(0, Math.min(rolls, maxIncrements));
        long x = Math.max(0L, Math.min((long) cap, (long) base + (long) increment * steps));
        int effectiveLocks = Math.max(0, Math.min(locks, 3));
        return (int) Math.min(Integer.MAX_VALUE, x << effectiveLocks);
    }

    /** 允许同时锁定的词条数，钳制到 [1,3]。 */
    public static int maxLocks() {
        try {
            return Math.max(1, Math.min(3, EngineSettings.provider().rivenMaxLocks()));
        } catch (RuntimeException exception) {
            return 3;
        }
    }
}
