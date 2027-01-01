package com.xlxyvergil.xlvlib.client.debug;

import net.minecraft.world.phys.AABB;

/**
 * 客户端 F3+B 爆头调试叠加层的纯几何辅助，不依赖渲染状态或平台类，可在无头环境下直接做回归校验。
 *
 * <p>叠加层的黄色线框经常与原版碰撞箱完全重合：弱点部件盒就是该部件自身的碰撞箱，小碰撞箱整箱
 * 兜底就是整箱，通用上部 1/3 的侧面也与碰撞箱侧面重合。重合的线会被原版（或其它模组）的线框
 * 覆盖，或在深度测试里互相遮挡而看不见。因此绘制前把每个黄色盒各轴向内收缩一小段，使其稳定
 * 落在原版线框内侧可见。收缩只作用于显示，不影响 {@code HeadshotRules} 的命中判定。</p>
 */
public final class HeadshotOverlayGeometry {

    /** 每侧内缩距离（格）。 */
    static final double INSET = 0.03D;

    /** 每轴单侧内缩不超过该轴尺寸的此比例，避免把很小的盒缩穿或反转。 */
    static final double MAX_INSET_RATIO = 0.1D;

    private HeadshotOverlayGeometry() { }

    /**
     * 把盒各轴向内收缩，返回居中的可见盒。{@code null} 或含非有限坐标的盒返回 {@code null}；
     * 单轴尺寸为 0 时该轴不收缩，保证结果不会反转或退化。
     */
    public static AABB inset(AABB box) {
        if (box == null || !finite(box)) return null;
        double dx = Math.min(INSET, box.getXsize() * MAX_INSET_RATIO);
        double dy = Math.min(INSET, box.getYsize() * MAX_INSET_RATIO);
        double dz = Math.min(INSET, box.getZsize() * MAX_INSET_RATIO);
        return new AABB(
                box.minX + dx, box.minY + dy, box.minZ + dz,
                box.maxX - dx, box.maxY - dy, box.maxZ - dz);
    }

    private static boolean finite(AABB box) {
        return Double.isFinite(box.minX) && Double.isFinite(box.minY) && Double.isFinite(box.minZ)
                && Double.isFinite(box.maxX) && Double.isFinite(box.maxY) && Double.isFinite(box.maxZ);
    }
}
