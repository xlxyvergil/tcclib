package com.xlxyvergil.tcclib.mixin;

import com.xlxyvergil.tcclib.util.LibEffectGuard;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;
import java.util.Map;

/**
 * 效果保护入口 2：让 getActiveEffectsMap() / getActiveEffects() 返回受控视图。
 *
 * 不替换 activeEffects 字段，vanilla 的批量移除、到期、死亡、NBT 读档都按原版跑。
 * 覆盖 getActiveEffectsMap().remove(...)、getActiveEffects().clear() 这类直接改表。
 *
 * 两个方法都是 vanilla 的（SRG: m_21221_ / m_21220_），走默认 remap 交给 refmap。
 *
 * 注入位置刻意选在 getter 上而不是字段上：字段替换会连 vanilla 自己的清理逻辑一起拦死
 * （效果永远不到期、死亡后效果残留），getter 只影响外部拿到表之后的直接改动。
 */
@Mixin(value = LivingEntity.class, priority = 1500)
@SuppressWarnings({"rawtypes", "unchecked"})
public abstract class LivingEntityActiveEffectsGuardMixin {

    @Shadow
    @Final
    private Map<Holder<MobEffect>, MobEffectInstance> activeEffects;

    /**
     * getActiveEffectsMap() 的返回值换成受控视图；守卫关闭时 guarded() 原样返回原表，
     * 与 vanilla 的返回值一致，因此这里不设 return 也不改变语义。
     */
    @Inject(method = "getActiveEffectsMap", at = @At("RETURN"), cancellable = true)
    private void tcclib$guardEffectsMap(CallbackInfoReturnable<Map> cir) {
        Map<Holder<MobEffect>, MobEffectInstance> view =
                LibEffectGuard.guarded((LivingEntity) (Object) this, this.activeEffects);
        if (view != this.activeEffects) {
            cir.setReturnValue(view);
        }
    }

    /**
     * getActiveEffects() 返回的是 Collections.unmodifiableCollection(activeEffects.values())，
     * <b>只读语义不能无条件覆盖</b>：守卫关闭时若仍 setReturnValue，会把它降级成可写视图，
     * 于是「关掉开关」反而让本模组的效果更容易被第三方 mod 或牛奶桶摘掉。
     * 因此只有在拿到真正的受控视图（view 与字段不是同一实例）时才替换返回值。
     */
    @Inject(method = "getActiveEffects", at = @At("HEAD"), cancellable = true)
    private void tcclib$guardEffectsView(CallbackInfoReturnable<Collection> cir) {
        Map<Holder<MobEffect>, MobEffectInstance> view =
                LibEffectGuard.guarded((LivingEntity) (Object) this, this.activeEffects);
        if (view != this.activeEffects) {
            cir.setReturnValue(view.values());
        }
    }
}
