package com.xlxyvergil.tcclib.client.workbench;

import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.workbench.RivenWorkbenchBlock;
import com.xlxyvergil.tcclib.workbench.RivenWorkbenchBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 方块上方悬浮自旋的核心立方体 + 环绕能量卫星（光柱/能量流改由 Photon 承担）。
 *
 * <p>核心本体：两个对角顶点分别朝上、朝下，绕竖直对角轴自转，并随时间轻微上下浮动。
 * 泰辛台用淡蓝动画贴图，裂罅台用淡红动画贴图（{@code .png.mcmeta} 逐帧脉动）。</p>
 *
 * <p>环绕卫星：三颗小立方体沿轨道绕核心公转，各自反向自转，颜色与主题一致。
 * 轨道公式抽到 {@link WorkbenchCoreMath}。旧的手绘光柱 {@code drawPillarQuad} 已删除。
 * 立方体层用 {@code entityTranslucent}（写深度、背面不剔除），避免加色混合闪白 /
 * 多层 alpha 遮挡错乱的老问题。</p>
 *
 * <p>几何细线环（取代旧粒子光刃环 / 卫星拖尾）：泰辛主环（半径 0.52）+ 两台的
 * 卫星轨道路线环（半径 {@link WorkbenchCoreMath#ORBIT_RADIUS}），用
 * {@link RenderType#lines()} 画 ~1px 细线圆，高度 = coreY 随核心 bob 逐帧同步，
 * 卫星立方体骑在路线环上；alpha 缓慢呼吸 + 一段沿环滑动的高亮短弧（与卫星同角速度），
 * 保持「线」的观感，不做粒子刃。线环不走加法混合 / bloom，克制不抢戏。</p>
 *
 * <p>裂罅工作台转换中（{@code active}）：自转 4 倍、核心染红、卫星公转加速。</p>
 *
 * <p>1.21.1 顶点写入 API：{@link VertexConsumer#addVertex} 起头，链 {@code setColor} /
 * {@code setUv} / {@code setOverlay} / {@code setLight} / {@code setNormal}，无 {@code endVertex()}；
 * 线环 {@code RenderType.lines()} 为 POSITION_COLOR_NORMAL 格式，只写位置/颜色/法线。
 * 渲染包围盒由渲染器提供（{@link #getRenderBoundingBox}）。</p>
 *
 * @param <T> 该渲染器服务的方块实体类型
 */
public class SpinningCoreRenderer<T extends BlockEntity> implements BlockEntityRenderer<T> {

    public static final ResourceLocation RIVEN_CORE =
            ResourceLocation.fromNamespaceAndPath(Tcclib.MODID, "textures/block/riven_workbench_core.png");
    public static final ResourceLocation TESHIN_CORE =
            ResourceLocation.fromNamespaceAndPath(Tcclib.MODID, "textures/block/teshin_workbench_core.png");

    /** 核心半边长（格）。 */
    private static final float HALF = 0.1875F;
    /** 核心中心基准高度 / bob / 卫星轨道：全部抽到 {@link WorkbenchCoreMath}，与细线环共用。 */
    private static final float DEGREES_PER_TICK = 1.6F;
    private static final float DIAGONAL_TILT = -54.7356F;
    private static final int FULL_LIGHT = 0xF000F0;
    private static final int ALPHA = 217;

    private static final float CONVERTING_SPIN_MULTIPLIER = 4.0F;
    private static final int CONVERTING_RED = 255;
    private static final int CONVERTING_GREEN = 120;
    private static final int CONVERTING_BLUE = 108;

    /** 卫星半边长与缩放（轨道半径等公式见 {@link WorkbenchCoreMath}）。 */
    private static final float SATELLITE_HALF = WorkbenchCoreMath.SATELLITE_HALF;
    private static final float SATELLITE_SCALE = SATELLITE_HALF / HALF;

    /** 泰辛主环半径（原粒子光刃环同半径）；细线圆分段数（64 段在 0.5 格半径下已平滑）。 */
    private static final float MAIN_RING_RADIUS = 0.52F;
    private static final int RING_SEGMENTS = 64;
    /** 路线环高亮短弧的弧长（弧度）：一段沿环滑动的亮线，读作「能量在环上流动」。 */
    private static final float RUNNER_ARC = 0.45F;

    private static final float[][] CORNERS = {
            {-HALF, -HALF, -HALF}, {HALF, -HALF, -HALF}, {HALF, HALF, -HALF}, {-HALF, HALF, -HALF},
            {-HALF, -HALF, HALF}, {HALF, -HALF, HALF}, {HALF, HALF, HALF}, {-HALF, HALF, HALF}
    };
    private static final int[][] FACES = {
            {4, 5, 6, 7}, {1, 0, 3, 2}, {5, 1, 2, 6}, {0, 4, 7, 3}, {7, 6, 2, 3}, {0, 1, 5, 4}
    };
    private static final float[][] NORMALS = {
            {0, 0, 1}, {0, 0, -1}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}
    };
    private static final float[][] UVS = {{0, 1}, {1, 1}, {1, 0}, {0, 0}};

    private final ResourceLocation texture;
    private final float spinDirection;
    /** 主题色（卫星）：裂罅红、泰辛蓝。 */
    private final boolean riven;

    private final Map<BlockEntity, SpinState> spinStates = new WeakHashMap<>();

    public SpinningCoreRenderer(BlockEntityRendererProvider.Context context, ResourceLocation texture,
                                float spinDirection) {
        this.texture = texture;
        this.spinDirection = spinDirection;
        this.riven = RIVEN_CORE.equals(texture);
    }

    /** 1.21.1 的渲染包围盒由渲染器提供：核心略高于方块顶面，放宽包裹盒避免部分视角被裁掉。 */
    @Override
    public AABB getRenderBoundingBox(T blockEntity) {
        double extra = blockEntity instanceof com.xlxyvergil.tcclib.workbench.WorkbenchCoreBlockEntity ? 1.7D : 1.6D;
        return new AABB(blockEntity.getBlockPos()).inflate(0.5D).expandTowards(0.0D, extra, 0.0D);
    }

    @Override
    public void render(T blockEntity, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        Level level = blockEntity.getLevel();
        long gameTime = level == null ? 0L : level.getGameTime();
        boolean converting = isConverting(blockEntity);
        float speed = DEGREES_PER_TICK * (converting ? CONVERTING_SPIN_MULTIPLIER : 1.0F);
        float angle = this.nextAngle(blockEntity, gameTime, partialTick, speed);

        float t = gameTime + partialTick;
        float coreY = WorkbenchCoreMath.coreY(t);

        int themeR = riven ? 255 : 120;
        int themeG = riven ? 110 : 200;
        int themeB = riven ? 90 : 255;

        // 光柱已改由 Photon 承担（client.fx.WorkbenchPhotonEffects），手绘 drawPillarQuad 删除。

        // ── 核心本体 ──
        pose.pushPose();
        pose.translate(0.5D, coreY, 0.5D);
        pose.mulPose(Axis.YP.rotationDegrees(angle));
        pose.mulPose(Axis.XP.rotationDegrees(DIAGONAL_TILT));
        pose.mulPose(Axis.YP.rotationDegrees(45.0F));
        if (converting) {
            renderCube(pose, buffers.getBuffer(RenderType.entityTranslucent(this.texture)),
                    1.0F, CONVERTING_RED, CONVERTING_GREEN, CONVERTING_BLUE, 235, overlay);
        } else {
            renderCube(pose, buffers.getBuffer(RenderType.entityTranslucent(this.texture)),
                    1.0F, 255, 255, 255, ALPHA, overlay);
        }
        pose.popPose();

        // ── 三颗环绕卫星：轨道公转 + 自身反向自转，骑在下面的路线环上 ──
        for (int i = 0; i < 3; i++) {
            Vector3f off = WorkbenchCoreMath.satelliteOffset(t, i, this.spinDirection, converting);
            pose.pushPose();
            pose.translate(0.5D + off.x, off.y, 0.5D + off.z);
            pose.mulPose(Axis.YP.rotationDegrees(-angle * 2.0F + i * 60.0F));
            pose.mulPose(Axis.XP.rotationDegrees(35.0F));
            renderCube(pose, buffers.getBuffer(RenderType.entityTranslucent(this.texture)),
                    SATELLITE_SCALE, themeR, themeG, themeB, 220, overlay);
            pose.popPose();
        }

        // ── 几何细线环：泰辛主环 + 卫星轨道路线环（高度随 coreY 逐帧同步）──
        renderLineRings(pose, buffers, t, coreY, converting);
    }

    /**
     * 细线圆环：{@link RenderType#lines()}（POSITION_COLOR_NORMAL、默认 ~1px 线宽、
     * 半透明、写深度），不用粒子 / 拖尾 / 加法 bloom。alpha 缓慢呼吸保持「能量线」
     * 的活感；路线环上再叠一段与卫星同角速度滑动的高亮短弧。
     */
    private void renderLineRings(PoseStack pose, MultiBufferSource buffers, float t, float coreY,
                                 boolean converting) {
        float breath = (float) Math.sin(t * 0.05F);
        // 卫星路线环（两台都有）：泰辛蓝 / 裂罅深赤红
        int orbitR = riven ? 190 : 127;
        int orbitG = riven ? 30 : 196;
        int orbitB = riven ? 38 : 255;
        int orbitAlpha = (int) (150 + 40 * breath);
        drawLineArc(pose, buffers, WorkbenchCoreMath.ORBIT_RADIUS, coreY,
                0.0F, (float) (Math.PI * 2), RING_SEGMENTS, orbitR, orbitG, orbitB, orbitAlpha);
        // 高亮短弧：与卫星同一份角速度公式，读作沿路线环流动的能量
        float speed = converting ? WorkbenchCoreMath.ORBIT_SPEED_ACTIVE : WorkbenchCoreMath.ORBIT_SPEED;
        float runner = (float) Math.toRadians(t * speed * this.spinDirection);
        int runnerAlpha = Math.min(255, orbitAlpha + 70);
        drawLineArc(pose, buffers, WorkbenchCoreMath.ORBIT_RADIUS, coreY,
                runner, runner + RUNNER_ARC, 8,
                riven ? 230 : 255, riven ? 70 : 225, riven ? 50 : 160, runnerAlpha);
        // 泰辛主环（金色，相位错开的呼吸）：裂罅不画主环，保持赤毒柱的视觉焦点
        if (!riven) {
            int mainAlpha = (int) (120 + 30 * (float) Math.sin(t * 0.05F + 1.7F));
            drawLineArc(pose, buffers, MAIN_RING_RADIUS, coreY,
                    0.0F, (float) (Math.PI * 2), RING_SEGMENTS, 255, 210, 122, mainAlpha);
        }
        // 线环立即提交，避免与后续半透明层批次交错
        if (buffers instanceof MultiBufferSource.BufferSource bufferSource) {
            bufferSource.endBatch(RenderType.lines());
        }
    }

    /** 画一段细线圆弧（startRad..endRad，segments 段）；整圆即 start=0 / end=2π。 */
    private static void drawLineArc(PoseStack pose, MultiBufferSource buffers, float radius, float y,
                                    float startRad, float endRad, int segments,
                                    int red, int green, int blue, int alpha) {
        pose.pushPose();
        pose.translate(0.5D, y, 0.5D);
        Matrix4f matrix = pose.last().pose();
        VertexConsumer consumer = buffers.getBuffer(RenderType.lines());
        for (int i = 0; i < segments; i++) {
            float a0 = startRad + (endRad - startRad) * i / segments;
            float a1 = startRad + (endRad - startRad) * (i + 1) / segments;
            consumer.addVertex(matrix, (float) Math.cos(a0) * radius, 0.0F, (float) Math.sin(a0) * radius)
                    .setColor(red, green, blue, alpha).setNormal(pose.last(), 0.0F, 1.0F, 0.0F);
            consumer.addVertex(matrix, (float) Math.cos(a1) * radius, 0.0F, (float) Math.sin(a1) * radius)
                    .setColor(red, green, blue, alpha).setNormal(pose.last(), 0.0F, 1.0F, 0.0F);
        }
        pose.popPose();
    }

    private static void renderCube(PoseStack pose, VertexConsumer consumer, float scale,
                                   int red, int green, int blue, int alpha, int overlay) {
        Matrix4f matrix = pose.last().pose();
        for (int face = 0; face < FACES.length; face++) {
            float[] normal = NORMALS[face];
            for (int corner = 0; corner < 4; corner++) {
                float[] offset = CORNERS[FACES[face][corner]];
                consumer.addVertex(matrix, offset[0] * scale, offset[1] * scale, offset[2] * scale)
                        .setColor(red, green, blue, alpha)
                        .setUv(UVS[corner][0], UVS[corner][1])
                        .setOverlay(overlay)
                        .setLight(FULL_LIGHT)
                        .setNormal(pose.last(), normal[0], normal[1], normal[2]);
            }
        }
    }

    private float nextAngle(BlockEntity blockEntity, long gameTime, float partialTick, float speed) {
        SpinState state = this.spinStates.get(blockEntity);
        if (state == null) {
            state = new SpinState(gameTime, gameTime * DEGREES_PER_TICK * this.spinDirection);
            this.spinStates.put(blockEntity, state);
        }
        if (state.tick != gameTime) {
            state.angle += (gameTime - state.tick) * speed * this.spinDirection;
            state.tick = gameTime;
        }
        return state.angle + partialTick * speed * this.spinDirection;
    }

    private static boolean isConverting(BlockEntity blockEntity) {
        return blockEntity instanceof RivenWorkbenchBlockEntity
                && blockEntity.getBlockState().getValue(RivenWorkbenchBlock.ACTIVE);
    }

    private static final class SpinState {
        private long tick;
        private float angle;

        private SpinState(long tick, float angle) {
            this.tick = tick;
            this.angle = angle;
        }
    }
}