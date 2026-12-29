package com.xlxyvergil.xlvlib.mixin;

import com.xlxyvergil.xlvlib.registry.LibMobEffects;

import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 「气息遮蔽」的基础隐身：可见度强制 + 护甲暴露面归零。
 *
 * <p>原版 {@code LivingEntity#updateInvisibilityStatus()} 每 tick 按「最近是否有生物看见自己」
 * 自行改写 {@code invisible} 标记；效果本身（{@code QiXiZheBiEffect}）只是一条标记、没有任何
 * tick 逻辑，必须在 TAIL 把结果按回隐身，才能覆盖原版当 tick 的判定结果。
 * 同理 {@code getArmorCoverPercentage()} 决定「护甲是否仍然暴露玩家」，是音波侦测与
 * 监守者一类机制的输入，不归零则隐身只对眼睛生效、对声音无效。</p>
 *
 * <p><b>只强制 true、绝不强制 false</b>：效果不在身时完全不改返回值，让原版继续计算可见性，
 * 避免把原版隐身药水或其他来源的隐身状态一并冲掉。脱战/破隐、索敌拦截、渲染等进阶行为
 * 仍由下游内容模组的处理器、mixin 与渲染处理负责，本类只负责基础隐身。</p>
 */
@Mixin(LivingEntity.class)
public abstract class QiXiZheBiMixin {

    /**
     * 原版每 tick 会重新判定可见度：只要附近有生物「看得见」自己就强制显形。
     * 效果在身时在 TAIL 把它按回隐身 —— 放在 TAIL 才能覆盖原版 tick 的判定结果。
     */
    @Inject(method = "updateInvisibilityStatus", at = @At("TAIL"))
    private void xlvlib$forceInvisible(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.hasEffect(LibMobEffects.QI_XI_ZHE_BI.get())) {
            self.setInvisible(true);
        }
    }

    /**
     * 盔甲覆盖面积归零：原版用它算「盔甲声/反光暴露」，幽灵类生物（如幻翼）就靠这条隐身。
     * 返回 0 后，穿甲的气息遮蔽玩家在音波与生物听觉里等同于裸身且无声。
     */
    @Inject(method = "getArmorCoverPercentage", at = @At("HEAD"), cancellable = true)
    private void xlvlib$noArmorExposure(CallbackInfoReturnable<Float> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.hasEffect(LibMobEffects.QI_XI_ZHE_BI.get())) {
            cir.setReturnValue(0.0F);
        }
    }
}
