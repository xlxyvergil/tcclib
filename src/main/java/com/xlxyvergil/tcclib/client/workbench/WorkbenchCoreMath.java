package com.xlxyvergil.tcclib.client.workbench;

import org.joml.Vector3f;

/**
 * 工作台悬浮核心的共享几何常量与轨道公式 —— BER（{@link SpinningCoreRenderer}）与
 * Photon 特效（{@code client.fx.WorkbenchPhotonEffects}）共用这一份：卫星立方体、
 * 几何细线路线环与光束终点都从同一份公式取高度/半径，逐帧严格一致。
 *
 * <p>所有坐标都是「相对方块原点（0..1）」的偏移：水平中心在 x=z=0.5，
 * {@link #satelliteOffset} / {@link #sourceOffset} 返回的 x/z 已含 0.5 居中偏置前的
 * 相对值（即调用方自己加 0.5），y 从方块底面起算。</p>
 *
 * <p>立柱/管线顶位置来自方块模型：四角柱中心在 2.5px / 13.5px（= 0.15625 / 0.84375 格），
 * 即相对中心 ±0.34375；柱顶 tip 上表面在 12px = 0.75 格。</p>
 */
public final class WorkbenchCoreMath {

    /** 核心中心基准高度（相对方块底面）。用户反馈上移更多：1.10 → 1.45。 */
    public static final float CENTER_Y = 1.45F;
    /** 核心上下浮动幅度与角频率（每 tick）。 */
    public static final float BOB_AMP = 0.045F;
    public static final float BOB_FREQ = 0.06F;

    /** 卫星轨道半径与半边长（格）。 */
    public static final float ORBIT_RADIUS = 0.36F;
    public static final float SATELLITE_HALF = 0.05F;
    /** 卫星公转角速度（度/tick）：常态 / 转换中。 */
    public static final float ORBIT_SPEED = 3.0F;
    public static final float ORBIT_SPEED_ACTIVE = 6.0F;
    /** 卫星竖直方向独立 bob：幅度、频率、相位间隔。 */
    public static final float SAT_BOB_AMP = 0.10F;
    public static final float SAT_BOB_FREQ = 0.09F;
    public static final float SAT_PHASE_STEP = 2.1F;

    /** 四角立柱/管线中心相对方块中心的水平偏移（模型 2.5px/13.5px → ±0.34375 格）。 */
    public static final float SOURCE_OFFSET = 0.34375F;
    /** 立柱/管线顶（tip 上表面）高度：模型 12px = 0.75 格。 */
    public static final float SOURCE_Y = 0.75F;
    /** .fx 里能量流初速的标定距离（格）：柱顶→核心约 0.6 格，运行时按实际距离缩放 root。 */
    public static final float STREAM_CALIBRATION_DIST = 0.6F;

    private WorkbenchCoreMath() {
    }

    /** 核心中心高度（含 bob）。t = gameTime + partialTick。 */
    public static float coreY(float t) {
        return CENTER_Y + (float) Math.sin(t * BOB_FREQ) * BOB_AMP;
    }

    /**
     * 第 index 颗卫星的位置偏移（相对方块中心 x/z=0.5，y 从底面起算，含核心 bob）。
     * 与 BER 的卫星平移逐字同式；路线环高亮短弧用同一角速度沿环滑动。
     */
    public static Vector3f satelliteOffset(float t, int index, float spinDirection, boolean converting) {
        double orbit = Math.toRadians(t * (converting ? ORBIT_SPEED_ACTIVE : ORBIT_SPEED) * spinDirection
                + index * 120.0D);
        float sx = (float) Math.cos(orbit) * ORBIT_RADIUS;
        float sz = (float) Math.sin(orbit) * ORBIT_RADIUS;
        float sy = (float) Math.sin(t * SAT_BOB_FREQ + index * SAT_PHASE_STEP) * SAT_BOB_AMP;
        return new Vector3f(sx, coreY(t) + sy, sz);
    }

    /** 第 corner 根立柱/管线顶的能量源点偏移（0:(-,-) 1:(+,-) 2:(-,+) 3:(+,+)）。 */
    public static Vector3f sourceOffset(int corner) {
        float x = (corner & 1) == 0 ? -SOURCE_OFFSET : SOURCE_OFFSET;
        float z = (corner & 2) == 0 ? -SOURCE_OFFSET : SOURCE_OFFSET;
        return new Vector3f(x, SOURCE_Y, z);
    }
}
