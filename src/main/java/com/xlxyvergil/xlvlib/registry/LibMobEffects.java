package com.xlxyvergil.xlvlib.registry;

import com.xlxyvergil.xlvlib.util.AttributeHelper;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.core.Holder;
import java.util.UUID;
import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.effect.ArgonScopeEffect;
import com.xlxyvergil.xlvlib.effect.FragmentShotEffect;
import com.xlxyvergil.xlvlib.effect.GildedArgonScopeEffect;
import com.xlxyvergil.xlvlib.effect.GildedArgonScopeKillEffect;
import com.xlxyvergil.xlvlib.effect.GildedBulletSpreadEffect;
import com.xlxyvergil.xlvlib.effect.GildedHydraulicCrosshairEffect;
import com.xlxyvergil.xlvlib.effect.GildedHydraulicCrosshairKillEffect;
import com.xlxyvergil.xlvlib.effect.GildedInfernalChamberEffect;
import com.xlxyvergil.xlvlib.effect.GildedSplitChamberEffect;
import com.xlxyvergil.xlvlib.effect.GildedSteelSlashEffect;
import com.xlxyvergil.xlvlib.effect.HeavenFireApocalypseBuffEffect;
import com.xlxyvergil.xlvlib.effect.HydraulicCrosshairEffect;
import com.xlxyvergil.xlvlib.effect.LaserScopeEffect;
import com.xlxyvergil.xlvlib.effect.QiXiZheBiEffect;
import com.xlxyvergil.xlvlib.effect.SharpAmmoEffect;
import com.xlxyvergil.xlvlib.effect.SharpBulletEffect;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.function.Supplier;

/**
 * xlvlib 移动状态效果的单点注册表。
 *
 * <p><b>唯一注册点</b>：所有 {@code xlvlib:} 命名空间的效果 id 都在这里产出，
 * 效果类里不允许出现任何 {@code Registry.register} / {@code DeferredRegister} 调用。
 * 字段名与 id 一一对应（id 为蛇形，字段名为其全大写）。</p>
 *
 * <p>DeferredRegister 在 47.x 只有 {@code register(String, Supplier)} 一个重载，没有
 * {@code ResourceLocation} 版本；这里仍然先经 {@link Xlvlib#id(String)} 生成完整 id，
 * 校验命名空间后再把 {@code getPath()} 交给 register，保证「id 一律出自 Xlvlib.id」这一约束
 * 在代码里可验证，而不是靠人工约定。</p>
 */
public final class LibMobEffects {

    /** 移动状态效果注册表，命名空间固定为 {@code xlvlib}。 */
    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
        DeferredRegister.create(Registries.MOB_EFFECT, Xlvlib.MODID);

    // ---- 瞄具类 ----
    public static final DeferredHolder<MobEffect, MobEffect> ARGON_SCOPE = reg("argon_scope", ArgonScopeEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> GILDED_ARGON_SCOPE = reg("gilded_argon_scope", GildedArgonScopeEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> GILDED_ARGON_SCOPE_KILL =
        reg("gilded_argon_scope_kill", GildedArgonScopeKillEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> LASER_SCOPE = reg("laser_scope", LaserScopeEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> HYDRAULIC_CROSSHAIR = reg("hydraulic_crosshair", HydraulicCrosshairEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> GILDED_HYDRAULIC_CROSSHAIR =
        reg("gilded_hydraulic_crosshair", GildedHydraulicCrosshairEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> GILDED_HYDRAULIC_CROSSHAIR_KILL =
        reg("gilded_hydraulic_crosshair_kill", GildedHydraulicCrosshairKillEffect::new);

    // ---- 弹药类 ----
    public static final DeferredHolder<MobEffect, MobEffect> SHARP_BULLET = reg("sharp_bullet", SharpBulletEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> SHARP_AMMO = reg("sharp_ammo", SharpAmmoEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> FRAGMENT_SHOT = reg("fragment_shot", FragmentShotEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> GILDED_SPLIT_CHAMBER =
        reg("gilded_split_chamber", GildedSplitChamberEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> GILDED_INFERNAL_CHAMBER =
        reg("gilded_infernal_chamber", GildedInfernalChamberEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> GILDED_BULLET_SPREAD =
        reg("gilded_bullet_spread", GildedBulletSpreadEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> GILDED_STEEL_SLASH =
        reg("gilded_steel_slash", GildedSteelSlashEffect::new);

    // ---- 天火系列 ----
    public static final DeferredHolder<MobEffect, MobEffect> HEAVEN_FIRE_APOCALYPSE_BUFF =
        reg("heaven_fire_apocalypse_buff", HeavenFireApocalypseBuffEffect::new);

    // ---- 潜行类 ----
    public static final DeferredHolder<MobEffect, MobEffect> QI_XI_ZHE_BI = reg("qi_xi_zhe_bi", QiXiZheBiEffect::new);

    private LibMobEffects() {
    }

    /** 挂到 mod 事件总线；由 {@link Xlvlib} 构造器调用一次。 */
    public static void register(IEventBus modBus) {
        MOB_EFFECTS.register(modBus);
    }

    /**
     * 统一入口：先按 {@link Xlvlib#id(String)} 造 id，校验命名空间后再注册。
     *
     * @param path     id 路径（蛇形，不含命名空间）
     * @param supplier 效果实例工厂
     */
    private static DeferredHolder<MobEffect, MobEffect> reg(String path, Supplier<? extends MobEffect> supplier) {
        ResourceLocation id = Xlvlib.id(path);
        if (!Xlvlib.MODID.equals(id.getNamespace())) {
            // 常量就是 MODID，走到这里说明有人改坏了 Xlvlib.id 的命名空间规则
            throw new IllegalStateException("xlvlib: 效果 id 必须使用 xlvlib 命名空间，实际为 " + id);
        }
        return MOB_EFFECTS.register(id.getPath(), supplier);
    }

    /** 注册表就绪后一次性声明，避免效果构造时提前解析跨模组属性。 */
    public static void bindAttributes() {
        bind(ARGON_SCOPE.get(), AttributeHelper.CRIT_CHANCE, ArgonScopeEffect.MODIFIER_UUID,
            ArgonScopeEffect.DEFAULT_VALUE_PER_LEVEL);
        bind(GILDED_ARGON_SCOPE.get(), AttributeHelper.CRIT_CHANCE, GildedArgonScopeEffect.MODIFIER_UUID,
            GildedArgonScopeEffect.DEFAULT_VALUE_PER_LEVEL);
        bind(GILDED_ARGON_SCOPE_KILL.get(), AttributeHelper.CRIT_CHANCE, GildedArgonScopeKillEffect.MODIFIER_UUID,
            GildedArgonScopeKillEffect.DEFAULT_VALUE_PER_LEVEL);
        bind(LASER_SCOPE.get(), AttributeHelper.CRIT_CHANCE, LaserScopeEffect.MODIFIER_UUID,
            LaserScopeEffect.DEFAULT_VALUE_PER_LEVEL);
        bind(HYDRAULIC_CROSSHAIR.get(), AttributeHelper.CRIT_CHANCE, HydraulicCrosshairEffect.MODIFIER_UUID,
            HydraulicCrosshairEffect.DEFAULT_VALUE_PER_LEVEL);
        bind(GILDED_HYDRAULIC_CROSSHAIR.get(), AttributeHelper.CRIT_CHANCE, GildedHydraulicCrosshairEffect.MODIFIER_UUID,
            GildedHydraulicCrosshairEffect.DEFAULT_VALUE_PER_LEVEL);
        bind(GILDED_HYDRAULIC_CROSSHAIR_KILL.get(), AttributeHelper.CRIT_CHANCE, GildedHydraulicCrosshairKillEffect.MODIFIER_UUID,
            GildedHydraulicCrosshairKillEffect.DEFAULT_VALUE_PER_LEVEL);
        bind(SHARP_BULLET.get(), AttributeHelper.CRIT_DAMAGE, SharpBulletEffect.MODIFIER_UUID,
            SharpBulletEffect.DEFAULT_VALUE_PER_LEVEL);
        bind(SHARP_AMMO.get(), AttributeHelper.CRIT_DAMAGE, SharpAmmoEffect.MODIFIER_UUID,
            SharpAmmoEffect.DEFAULT_VALUE_PER_LEVEL);
        bind(FRAGMENT_SHOT.get(), AttributeHelper.CRIT_DAMAGE, FragmentShotEffect.MODIFIER_UUID,
            FragmentShotEffect.DEFAULT_VALUE_PER_LEVEL);
        bind(GILDED_SPLIT_CHAMBER.get(), AttributeHelper.BULLET_COUNT, GildedSplitChamberEffect.MODIFIER_UUID,
            GildedSplitChamberEffect.DEFAULT_VALUE_PER_LEVEL);
        bind(GILDED_INFERNAL_CHAMBER.get(), AttributeHelper.BULLET_COUNT, GildedInfernalChamberEffect.MODIFIER_UUID,
            GildedInfernalChamberEffect.DEFAULT_VALUE_PER_LEVEL);
        bind(GILDED_BULLET_SPREAD.get(), AttributeHelper.BULLET_COUNT, GildedBulletSpreadEffect.MODIFIER_UUID,
            GildedBulletSpreadEffect.DEFAULT_VALUE_PER_LEVEL);
        bind(GILDED_STEEL_SLASH.get(), AttributeHelper.CRIT_DAMAGE, GildedSteelSlashEffect.MODIFIER_UUID,
            GildedSteelSlashEffect.DEFAULT_VALUE_PER_LEVEL);
        bind(HEAVEN_FIRE_APOCALYPSE_BUFF.get(), AttributeHelper.BULLET_GUNDAMAGE, HeavenFireApocalypseBuffEffect.MODIFIER_UUID,
            HeavenFireApocalypseBuffEffect.DEFAULT_VALUE_PER_LEVEL);
    }

    private static void bind(MobEffect effect, Holder<Attribute> attribute, String uuid, double amount) {
        // 未安装对应的枪械属性模组时，跳过缺失的属性。
        if (attribute != null) {
            effect.addAttributeModifier(attribute, AttributeHelper.modifierId(UUID.fromString(uuid)), amount,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        }
    }
}
