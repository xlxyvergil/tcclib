package com.xlxyvergil.tcclib.registry;

import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.effect.ArgonScopeEffect;
import com.xlxyvergil.tcclib.effect.FragmentShotEffect;
import com.xlxyvergil.tcclib.effect.GildedArgonScopeEffect;
import com.xlxyvergil.tcclib.effect.GildedArgonScopeKillEffect;
import com.xlxyvergil.tcclib.effect.GildedBulletSpreadEffect;
import com.xlxyvergil.tcclib.effect.GildedHydraulicCrosshairEffect;
import com.xlxyvergil.tcclib.effect.GildedHydraulicCrosshairKillEffect;
import com.xlxyvergil.tcclib.effect.GildedInfernalChamberEffect;
import com.xlxyvergil.tcclib.effect.GildedSplitChamberEffect;
import com.xlxyvergil.tcclib.effect.GildedSteelSlashEffect;
import com.xlxyvergil.tcclib.effect.HeavenFireApocalypseBuffEffect;
import com.xlxyvergil.tcclib.effect.HeavenFireApocalypseDelayEffect;
import com.xlxyvergil.tcclib.effect.HeavenFireBleedingEffect;
import com.xlxyvergil.tcclib.effect.HydraulicCrosshairEffect;
import com.xlxyvergil.tcclib.effect.LaserScopeEffect;
import com.xlxyvergil.tcclib.effect.QiXiZheBiEffect;
import com.xlxyvergil.tcclib.effect.SharpAmmoEffect;
import com.xlxyvergil.tcclib.effect.SharpBulletEffect;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.function.Supplier;

/**
 * tcclib 移动状态效果的单点注册表。
 *
 * <p><b>唯一注册点</b>：所有 {@code tcclib:} 命名空间的效果 id 都在这里产出，
 * 效果类里不允许出现任何 {@code Registry.register} / {@code DeferredRegister} 调用。
 * 字段名与 id 一一对应（id 为蛇形，字段名为其全大写）。</p>
 *
 * <p>DeferredRegister 在 47.x 只有 {@code register(String, Supplier)} 一个重载，没有
 * {@code ResourceLocation} 版本；这里仍然先经 {@link Tcclib#id(String)} 生成完整 id，
 * 校验命名空间后再把 {@code getPath()} 交给 register，保证「id 一律出自 Tcclib.id」这一约束
 * 在代码里可验证，而不是靠人工约定。</p>
 */
public final class LibMobEffects {

    /** 移动状态效果注册表，命名空间固定为 {@code tcclib}。 */
    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
        DeferredRegister.create(Registries.MOB_EFFECT, Tcclib.MODID);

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
    public static final DeferredHolder<MobEffect, MobEffect> HEAVEN_FIRE_APOCALYPSE_DELAY =
        reg("heaven_fire_apocalypse_delay", HeavenFireApocalypseDelayEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> HEAVEN_FIRE_BLEEDING =
        reg("heaven_fire_bleeding", HeavenFireBleedingEffect::new);

    // ---- 潜行类 ----
    public static final DeferredHolder<MobEffect, MobEffect> QI_XI_ZHE_BI = reg("qi_xi_zhe_bi", QiXiZheBiEffect::new);

    private LibMobEffects() {
    }

    /** 挂到 mod 事件总线；由 {@link Tcclib} 构造器调用一次。 */
    public static void register(IEventBus modBus) {
        MOB_EFFECTS.register(modBus);
    }

    /**
     * 统一入口：先按 {@link Tcclib#id(String)} 造 id，校验命名空间后再注册。
     *
     * @param path     id 路径（蛇形，不含命名空间）
     * @param supplier 效果实例工厂
     */
    private static DeferredHolder<MobEffect, MobEffect> reg(String path, Supplier<? extends MobEffect> supplier) {
        ResourceLocation id = Tcclib.id(path);
        if (!Tcclib.MODID.equals(id.getNamespace())) {
            // 常量就是 MODID，走到这里说明有人改坏了 Tcclib.id 的命名空间规则
            throw new IllegalStateException("tcclib: 效果 id 必须使用 tcclib 命名空间，实际为 " + id);
        }
        return MOB_EFFECTS.register(id.getPath(), supplier);
    }
}
