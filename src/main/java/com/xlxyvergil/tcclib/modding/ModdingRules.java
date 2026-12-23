package com.xlxyvergil.tcclib.modding;

import net.minecraft.resources.ResourceLocation;

/**
 * TCCLib 通用卡槽规则配置（两侧通用的公共入口）。
 *
 * <p>改装框架的默认口径来自原卡牌模组：未催化容量 30、催化后 60、三个槽组（normal / special / arcane，
 * 前两者计入容量）。这些数值与槽组角色都可以由接入模组在构造期通过本类改写；任何注册了
 * {@code tcclib_modding} 元数据的内容命名空间都按同一套规则计费。</p>
 */
public final class ModdingRules {

    /** 未催化时计入容量的上限默认值。 */
    public static final long DEFAULT_BASE_CAPACITY = 30L;
    /** 永久催化后计入容量的上限默认值。 */
    public static final long DEFAULT_CATALYZED_CAPACITY = 60L;

    private static volatile long baseCapacity = DEFAULT_BASE_CAPACITY;
    private static volatile long catalyzedCapacity = DEFAULT_CATALYZED_CAPACITY;

    private ModdingRules() {
    }

    /** 配置未催化/已催化两档容量上限（必须在数据包加载前调用）。 */
    public static void configureCapacities(long base, long catalyzed) {
        if (base < 1L || catalyzed < 1L || catalyzed < base) {
            throw new IllegalArgumentException("invalid modding capacities: base=" + base + ", catalyzed=" + catalyzed);
        }
        baseCapacity = Math.min(base, ModdingCapacity.MAX_COST);
        catalyzedCapacity = Math.min(catalyzed, ModdingCapacity.MAX_COST);
    }

    public static long baseCapacity() {
        return baseCapacity;
    }

    public static long catalyzedCapacity() {
        return catalyzedCapacity;
    }

    /** 某槽组是否计入容量。 */
    public static boolean isCountedGroup(ResourceLocation groupId) {
        return ModdingSlots.isCountedGroup(groupId);
    }

    /** 改写某个槽组角色的计入容量开关（角色常量见 {@link ModdingSlots}）。 */
    public static void setCountedGroup(int role, boolean counted) {
        ModdingSlots.setCounted(role, counted);
    }

    /** 声明某内容命名空间的 {@code WeaponModItem} 定义必须携带 {@code tcclib_modding} 元数据（缺失即 fail-closed）。 */
    public static void requireMetadataFor(String namespace) {
        ModdingMetadataResolver.requireMetadataFor(namespace);
    }

    /** 重置为默认口径（主要供测试使用）。 */
    public static void resetDefaults() {
        baseCapacity = DEFAULT_BASE_CAPACITY;
        catalyzedCapacity = DEFAULT_CATALYZED_CAPACITY;
        ModdingSlots.resetDefaults();
    }
}
