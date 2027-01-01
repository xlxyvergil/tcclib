package com.xlxyvergil.xlvlib.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.xlxyvergil.xlvlib.bow.HeadshotRules;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.entity.PartEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 复用原版 F3+B 的碰撞箱渲染本身，只把颜色改成黄色：位置、帧插值、姿态栈与线条批次全部走原版
 * {@code EntityRenderDispatcher.renderHitbox} 的代码，不再由本库另画一份线框。仅客户端加载（列在
 * mixin 配置的 {@code client} 列表）。
 *
 * <ul>
 *   <li>实体自身碰撞箱（原版白色）：整箱都是弱点（小碰撞箱整箱规则，或配置的 {@code head_ranges}
 *       正好覆盖整个归一化碰撞箱）时改为黄色；多部位实体自身的整体框、以及只有局部弱点区域
 *       （通用上部 1/3、{@code local} 头部盒等）的实体保持原版颜色，局部区域仍由客户端叠加层绘制。</li>
 *   <li>多部位实体的部件框（原版绿色）：{@link HeadshotRules#isWeakPointPart(PartEntity)} 判定为弱点的
 *       部件改为黄色（末影龙的 {@code head} 等），其余部件保持原版绿色。若某个部件实体被单独渲染，
 *       同样走实体框分支判定。</li>
 * </ul>
 */
@Mixin(EntityRenderDispatcher.class)
abstract class ClientHitboxColorMixin {

    private static final float XLVLIB_YELLOW_RED = 1.0F;
    private static final float XLVLIB_YELLOW_GREEN = 1.0F;
    private static final float XLVLIB_YELLOW_BLUE = 0.0F;
    private static final float XLVLIB_YELLOW_ALPHA = 1.0F;

    /** 原版绘制实体自身碰撞箱的调用（renderHitbox 里 AABB 重载的第 0 次调用，白色）。 */
    @WrapOperation(method = "renderHitbox", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLineBox(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/phys/AABB;FFFF)V",
            ordinal = 0))
    private static void xlvlib$colorEntityBox(PoseStack poseStack, VertexConsumer consumer, AABB box,
            float red, float green, float blue, float alpha, Operation<Void> original,
            @Local(argsOnly = true) Entity entity) {
        boolean yellow = entity instanceof PartEntity<?> part
                ? HeadshotRules.isWeakPointPart(part)
                : HeadshotRules.isWholeBoxWeakPoint(entity);
        if (yellow) {
            original.call(poseStack, consumer, box, XLVLIB_YELLOW_RED, XLVLIB_YELLOW_GREEN,
                    XLVLIB_YELLOW_BLUE, XLVLIB_YELLOW_ALPHA);
        } else {
            original.call(poseStack, consumer, box, red, green, blue, alpha);
        }
    }

    /** 原版绘制多部位实体各个部件碰撞箱的调用（renderHitbox 里 AABB 重载的第 1 次调用，绿色）。 */
    @WrapOperation(method = "renderHitbox", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLineBox(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/phys/AABB;FFFF)V",
            ordinal = 1))
    private static void xlvlib$colorPartBox(PoseStack poseStack, VertexConsumer consumer, AABB box,
            float red, float green, float blue, float alpha, Operation<Void> original,
            @Local PartEntity<?> part) {
        if (part != null && HeadshotRules.isWeakPointPart(part)) {
            original.call(poseStack, consumer, box, XLVLIB_YELLOW_RED, XLVLIB_YELLOW_GREEN,
                    XLVLIB_YELLOW_BLUE, XLVLIB_YELLOW_ALPHA);
        } else {
            original.call(poseStack, consumer, box, red, green, blue, alpha);
        }
    }
}
