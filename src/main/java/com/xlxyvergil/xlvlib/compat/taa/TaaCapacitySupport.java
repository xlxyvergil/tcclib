package com.xlxyvergil.xlvlib.compat.taa;

import com.mojang.logging.LogUtils;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

/**
 * TAA 弹药容量能力的可用性闸门（不直接引用任何 TAA 类型，可在没有 TAA 的 JVM 中安全加载）。
 *
 * <p>只有同时满足下列条件才进入 {@link TaaAmmoCapacity}：</p>
 * <ol>
 *   <li>加载器报告 mod {@code taa} 已加载（{@code ModList.isLoaded("taa")}），且能取到其 mod 容器/版本；</li>
 *   <li>版本数值部分不低于 {@value #MIN_VERSION}（按 major.minor.patch 数值比较；依赖 TAA 的内容模组 TOML 同样要求
 *       {@code [1.4.10,)}，例如 {@code 1.4.9-1.20.1} 判为不满足，{@code 1.10.0} 判为满足）；</li>
 *   <li>类 {@code com.xlxyvergil.taa.util.AmmoCapacityHelper} 上存在
 *       {@code getEffectiveCapacity(ItemStack, GunData, LivingEntity)} 公开静态方法。</li>
 * </ol>
 *
 * <p>任一条件不满足（缺失、版本过低/无法解析、API 不匹配）时 {@link #isAvailable()} 返回 false，调用方优雅禁用
 * TAA 容量能力：不猜测、不手算替代容量，TaCZ 基础分类与通用改装逻辑不受影响。判定结果按 JVM 生命周期缓存；
 * 若适配类调用时仍发生 {@link LinkageError} 等不兼容异常，{@link #markUnavailable(String)} 会永久关闭能力。</p>
 */
public final class TaaCapacitySupport {

    /** TAA 的 modId。 */
    public static final String TAA_MOD_ID = "taa";
    /** 最低兼容 TAA 版本（数值部分）。 */
    public static final String MIN_VERSION = "1.4.10";
    public static final int MIN_MAJOR = 1;
    public static final int MIN_MINOR = 4;
    public static final int MIN_PATCH = 10;

    private static final String HELPER_CLASS = "com.xlxyvergil.taa.util.AmmoCapacityHelper";
    private static final String GUN_DATA_CLASS = "com.tacz.guns.resource.pojo.data.gun.GunData";
    private static final String CAPACITY_METHOD = "getEffectiveCapacity";
    private static final Logger LOGGER = LogUtils.getLogger();

    private enum State {
        UNKNOWN,
        AVAILABLE,
        UNAVAILABLE
    }

    private static volatile State state = State.UNKNOWN;
    private static volatile String unavailableReason = "not evaluated";

    private TaaCapacitySupport() {
    }

    /** TAA 容量能力当前是否可用（缺失、版本不满足或 API 不兼容均为 false）。 */
    public static boolean isAvailable() {
        State current = state;
        if (current == State.UNKNOWN) {
            synchronized (TaaCapacitySupport.class) {
                current = state;
                if (current == State.UNKNOWN) {
                    current = evaluate() ? State.AVAILABLE : State.UNAVAILABLE;
                    state = current;
                }
            }
        }
        return state == State.AVAILABLE;
    }

    /** 最近一次判定为不可用的原因（诊断/测试用；可用时返回 {@code "available"}）。 */
    public static String unavailableReason() {
        return state == State.AVAILABLE ? "available" : unavailableReason;
    }

    /** 适配类调用遇到不兼容/异常时调用：永久关闭能力并记录原因（只记一次日志）。 */
    public static void markUnavailable(String reason) {
        boolean wasAvailable = state == State.AVAILABLE;
        unavailableReason = reason == null ? "incompatible" : reason;
        state = State.UNAVAILABLE;
        if (wasAvailable) {
            LOGGER.warn("xlvlib: TAA 弹药容量能力已禁用（{}）；TaCZ 基础分类与通用改装不受影响。", unavailableReason);
        }
    }

    private static boolean evaluate() {
        try {
            Object modList = net.minecraftforge.fml.ModList.get();
            if (modList == null || !net.minecraftforge.fml.ModList.get().isLoaded(TAA_MOD_ID)) {
                unavailableReason = "taa mod not loaded";
                return false;
            }
            var container = net.minecraftforge.fml.ModList.get().getModContainerById(TAA_MOD_ID).orElse(null);
            if (container == null) {
                unavailableReason = "taa mod container missing";
                return false;
            }
            String version = String.valueOf(container.getModInfo().getVersion());
            if (!isVersionSupported(version)) {
                unavailableReason = "taa version " + version + " is below " + MIN_VERSION;
                return false;
            }
            ClassLoader loader = TaaCapacitySupport.class.getClassLoader();
            Class<?> helper = Class.forName(HELPER_CLASS, false, loader);
            Class<?> gunData = Class.forName(GUN_DATA_CLASS, false, loader);
            helper.getMethod(CAPACITY_METHOD, ItemStack.class, gunData, LivingEntity.class);
            unavailableReason = "available";
            return true;
        } catch (Throwable incompatible) {
            unavailableReason = "taa capacity API unavailable: " + incompatible.getClass().getSimpleName();
            return false;
        }
    }

    /**
     * 纯函数：判断给定 TAA 版本字符串的数值部分是否不低于 {@value #MIN_VERSION}。
     * 只读取开头的 {@code major.minor.patch}（允许后接 {@code -}/{@code +}/{@code .} 等后缀）；
     * 无法解析出三段非负十进制整数的版本一律视为不满足。
     */
    public static boolean isVersionSupported(String version) {
        if (version == null) {
            return false;
        }
        String trimmed = version.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        int[] parts = new int[3];
        int index = 0;
        int start = 0;
        int length = trimmed.length();
        while (index < 3) {
            if (start >= length) {
                return false;
            }
            char c = trimmed.charAt(start);
            if (c < '0' || c > '9') {
                return false;
            }
            long value = 0L;
            int digits = 0;
            while (start < length) {
                c = trimmed.charAt(start);
                if (c < '0' || c > '9') {
                    break;
                }
                value = value * 10L + (c - '0');
                if (value > Integer.MAX_VALUE) {
                    return false;
                }
                digits++;
                start++;
            }
            if (digits == 0) {
                return false;
            }
            parts[index++] = (int) value;
            if (index < 3) {
                if (start >= length || trimmed.charAt(start) != '.') {
                    return false;
                }
                start++;
            }
        }
        if (parts[0] != MIN_MAJOR) {
            return parts[0] > MIN_MAJOR;
        }
        if (parts[1] != MIN_MINOR) {
            return parts[1] > MIN_MINOR;
        }
        return parts[2] >= MIN_PATCH;
    }
}
