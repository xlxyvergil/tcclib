package com.xlxyvergil.xlvlib.client.debug;

import net.minecraft.world.phys.AABB;

/**
 * 客户端 F3+B 爆头调试叠加层的纯几何辅助，不依赖渲染状态或平台类，可在无头环境下直接做回归校验。
 *
 * <p>叠加层只画原版单个实体框表示不了的弱点子区域（通用上部 1/3、{@code local} 头部盒、部分
 * {@code aabb} 范围盒），这些盒的侧面 / 顶面经常与原版碰撞箱重合（例如通用上部 1/3 的三个侧面
 * 和顶面就是碰撞箱的侧面和顶面）。重合的线会与原版（或其它模组）的线框在深度测试里互相遮挡而
 * 看不见。因此绘制前把每个黄色盒各轴向内收缩一小段，使其稳定落在原版线框内侧可见。收缩只作用于
 * 显示，不影响 {@code HeadshotRules} 的命中判定。</p>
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
