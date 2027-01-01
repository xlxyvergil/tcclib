package com.xlxyvergil.xlvlib.client.debug;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.bow.HeadshotRules;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * 客户端调试叠加层：仅当原版 F3+B 碰撞箱调试开启时，在实体原版白色碰撞箱之外用黄色线框叠加当前
 * 生效的爆头/弱点区域，不与原版碰撞箱绘制互相干扰。
 *
 * <p>绘制规则来自 {@link HeadshotRules} 的只读调试视图（{@code displayRanges}/{@code hasConfiguredRanges}/
 * {@code isWeakPointPart}）：客户端保存了服务端同步的生效规则表快照时以该快照为准（与服务端判定所用规则
 * 一致）；尚未收到快照或断开连接已被清除时回退到客户端本地规则表。无论采用哪份快照，坐标约定相同：</p>
 * <ul>
 *   <li>非部件实体若配置了非空 {@code head_ranges}，逐个绘制其范围盒：{@code aabb} 盒按目标真实
 *       {@code getBoundingBox()} 的归一化比例换算；{@code local} 盒以实体脚底为原点，按
 *       {@code getYRot()} 绕 Y 轴旋转，使局部 +Z 与身体朝向一致（与 {@code HeadshotRules.toLocal}
 *       互逆）。</li>
 *   <li>没有配置范围盒的生物（{@link LivingEntity}）绘制兜底区域：真实碰撞箱小于 1×1×1 块
 *       （最大边长小于 1.0 格）时绘制整个碰撞箱，否则绘制真实碰撞箱上部 1/3。非生物只有在
 *       数据包显式配置了 {@code head_ranges} 时才绘制，物品、弹射物等不会被刷屏。</li>
 *   <li>多方块部件（{@link PartEntity}）仅在 {@link HeadshotRules#isWeakPointPart(PartEntity)}
 *       判定为弱点时绘制该部件自身的碰撞箱；非弱点部件不绘制，也不回退到通用上部 1/3。</li>
 *   <li>多部位实体（{@code entity.isMultipartEntity()}）自身不绘制任何整体碰撞箱范围盒（即使
 *       配置了 {@code head_ranges}），只按各部件的实际碰撞箱绘制弱点部件，与原版 F3+B 为每个
 *       部件单独画框的方式一致。</li>
 * </ul>
 *
 * <p>触发条件与原版 {@code EntityRenderDispatcher} 渲染碰撞箱一致：F3+B 开启
 * （{@code shouldRenderHitBoxes()}）、未开启精简调试信息（{@code showOnlyReducedInfo()}）且实体
 * 可见（{@code !entity.isInvisible()}）。颜色固定为黄色 RGBA (1, 1, 0, 1)，只画线框边，不填充面。
 * 本类只在物理客户端加载（{@code value = Dist.CLIENT}），服务端不会加载任何客户端类。</p>
 *
 * <p>黄色线框只是调试显示：每个盒绘制前都经 {@link HeadshotOverlayGeometry#inset(AABB)} 各轴向内收缩
 * （每侧 0.03 格，且不超过该轴尺寸的 1/10），避免与完全重合的原版白色/绿色碰撞箱线框在深度测试里
 * 互相遮挡而看不见；位置按 {@code partialTick} 对实体（含部件）插值平移，与原版 F3+B 的框保持同步。
 * 收缩与插值都不影响服务端的命中判定。</p>
 */
@EventBusSubscriber(modid = Xlvlib.MODID, value = Dist.CLIENT)
public final class HeadshotDebugRenderer {

    /** 黄色 RGBA，用于区分原版白色碰撞箱。 */
    private static final float YELLOW_RED = 1.0F;
    private static final float YELLOW_GREEN = 1.0F;
    private static final float YELLOW_BLUE = 0.0F;
    private static final float YELLOW_ALPHA = 1.0F;

    private HeadshotDebugRenderer() { }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.player == null) return;
        // 与 EntityRenderDispatcher 渲染原版碰撞箱的条件保持一致。
        if (!mc.getEntityRenderDispatcher().shouldRenderHitBoxes()) return;
        if (mc.showOnlyReducedInfo()) return;
        ClientLevel level = mc.level;
        Vec3 camera = event.getCamera().getPosition();
        // 1.21 起 getPartialTick() 是 DeltaTracker；取与实体渲染一致的游戏刻部分刻。
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer consumer = buffers.getBuffer(RenderType.lines());
        boolean drawn = false;
        for (Entity entity : level.entitiesForRendering()) {
            if (entity == null || entity.isInvisible()) continue;
            if (entity instanceof PartEntity<?> part) {
                if (drawPart(poseStack, consumer, camera, part, partialTick)) drawn = true;
                continue;
            }
            if (entity.isMultipartEntity()) {
                // 多部位实体跟随实际部位绘制：不画整体碰撞箱的范围盒，只标记弱点部件自身的框。
                PartEntity<?>[] parts = entity.getParts();
                if (parts != null) {
                    for (PartEntity<?> part : parts) {
                        if (part == null || part.isInvisible()) continue;
                        if (drawPart(poseStack, consumer, camera, part, partialTick)) drawn = true;
                    }
                }
                continue;
            }
            if (drawRanges(poseStack, consumer, camera, entity, partialTick)) drawn = true;
        }
        if (drawn) {
            // 立即提交线条批次，使叠加层与实体渲染同帧生效并恢复渲染状态。
            buffers.endBatch(RenderType.lines());
        }
    }

    /** 绘制普通实体（非部件）的全部弱点范围盒；没有可绘制内容时返回 false。 */
    private static boolean drawRanges(PoseStack poseStack, VertexConsumer consumer, Vec3 camera, Entity entity,
                                      float partialTick) {
        boolean configured = HeadshotRules.hasConfiguredRanges(entity);
        // 兜底区域（小碰撞箱整箱 / 通用上部 1/3）只给生物；非生物只有显式配置了 head_ranges 才绘制。
        if (!configured && !(entity instanceof LivingEntity)) return false;
        List<HeadshotRules.HeadRange> ranges = HeadshotRules.displayRanges(entity);
        if (ranges.isEmpty()) return false;
        AABB box = entity.getBoundingBox();
        if (box == null) return false;
        double originX = entity.getX();
        double originY = entity.getY();
        double originZ = entity.getZ();
        AABB relative = box.move(-originX, -originY, -originZ);
        // 与原版碰撞箱绘制一致：平移量按 partialTick 插值，盒本身保持当前刻的相对形状。
        double renderX = Mth.lerp(partialTick, entity.xOld, originX);
        double renderY = Mth.lerp(partialTick, entity.yOld, originY);
        double renderZ = Mth.lerp(partialTick, entity.zOld, originZ);
        float renderYRot = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
        boolean drawn = false;
        for (HeadshotRules.HeadRange range : ranges) {
            if (range == null) continue;
            poseStack.pushPose();
            // 以实体脚底为局部原点平移，顶点保持小坐标以避免远坐标下的浮点误差。
            poseStack.translate(renderX - camera.x, renderY - camera.y, renderZ - camera.z);
            AABB target;
            if (range.space() == HeadshotRules.Space.LOCAL) {
                // toLocal 把世界偏移按 +yaw 旋转到局部（局部 +Z 为身体朝向），
                // 因此局部盒还原到世界要绕 Y 轴旋转 -yaw。
                poseStack.mulPose(Axis.YP.rotationDegrees(-renderYRot));
                target = localBox(range);
            } else {
                target = fractionBox(relative, range);
            }
            AABB visible = HeadshotOverlayGeometry.inset(target);
            if (visible != null) {
                LevelRenderer.renderLineBox(poseStack, consumer, visible, YELLOW_RED, YELLOW_GREEN, YELLOW_BLUE, YELLOW_ALPHA);
                drawn = true;
            }
            poseStack.popPose();
        }
        return drawn;
    }

    /** 弱点部件绘制其自身碰撞箱；非弱点部件返回 false 且不绘制任何内容。 */
    private static boolean drawPart(PoseStack poseStack, VertexConsumer consumer, Vec3 camera, PartEntity<?> part,
                                    float partialTick) {
        if (!HeadshotRules.isWeakPointPart(part)) return false;
        AABB box = part.getBoundingBox();
        if (box == null) return false;
        double originX = part.getX();
        double originY = part.getY();
        double originZ = part.getZ();
        AABB relative = box.move(-originX, -originY, -originZ);
        // 原版 F3+B 用插值后的部件位置画绿色部件框，这里同样插值，让黄框跟它保持同步。
        double renderX = Mth.lerp(partialTick, part.xOld, originX);
        double renderY = Mth.lerp(partialTick, part.yOld, originY);
        double renderZ = Mth.lerp(partialTick, part.zOld, originZ);
        // 弱点部件盒与原版部件框完全重合，向内收缩后画在它内侧才看得见。
        AABB visible = HeadshotOverlayGeometry.inset(relative);
        if (visible == null) return false;
        poseStack.pushPose();
        poseStack.translate(renderX - camera.x, renderY - camera.y, renderZ - camera.z);
        LevelRenderer.renderLineBox(poseStack, consumer, visible, YELLOW_RED, YELLOW_GREEN, YELLOW_BLUE, YELLOW_ALPHA);
        poseStack.popPose();
        return true;
    }

    /** 把归一化 {@code [0,1]} 比例范围换算到真实碰撞箱（已平移到实体脚底原点）。 */
    private static AABB fractionBox(AABB box, HeadshotRules.HeadRange range) {
        AABB result = new AABB(
                lerp(range.minX(), box.minX, box.maxX),
                lerp(range.minY(), box.minY, box.maxY),
                lerp(range.minZ(), box.minZ, box.maxZ),
                lerp(range.maxX(), box.minX, box.maxX),
                lerp(range.maxY(), box.minY, box.maxY),
                lerp(range.maxZ(), box.minZ, box.maxZ));
        return finite(result) ? result : null;
    }

    /** 局部坐标盒（相对脚底，+Y 向上、+Z 身体朝向、+X 侧向）；非法数值返回 null。 */
    private static AABB localBox(HeadshotRules.HeadRange range) {
        AABB result = new AABB(
                Math.min(range.minX(), range.maxX()),
                Math.min(range.minY(), range.maxY()),
                Math.min(range.minZ(), range.maxZ()),
                Math.max(range.minX(), range.maxX()),
                Math.max(range.minY(), range.maxY()),
                Math.max(range.minZ(), range.maxZ()));
        return finite(result) ? result : null;
    }

    private static double lerp(double fraction, double from, double to) {
        return from + (to - from) * fraction;
    }

    private static boolean finite(AABB box) {
        return Double.isFinite(box.minX) && Double.isFinite(box.minY) && Double.isFinite(box.minZ)
                && Double.isFinite(box.maxX) && Double.isFinite(box.maxY) && Double.isFinite(box.maxZ);
    }
}
