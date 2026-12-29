package com.xlxyvergil.xlvlib.registry;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.effect.QiXiZheBiEffect;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.function.Supplier;

/**
 * xlvlib 状态效果的单点注册表。
 *
 * <p>本库仅保留通用标记效果 {@code qi_xi_zhe_bi}；枪械、近战等内容专用状态效果
 * 已移入具体内容模组。</p>
 */
public final class LibMobEffects {

    /** 移动状态效果注册表，命名空间固定为 {@code xlvlib}。 */
    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
        DeferredRegister.create(Registries.MOB_EFFECT, Xlvlib.MODID);

    // ---- 潜行类 ----
    public static final DeferredHolder<MobEffect, MobEffect> QI_XI_ZHE_BI = reg("qi_xi_zhe_bi", QiXiZheBiEffect::new);

    private LibMobEffects() {
    }

    /** 挂到 mod 事件总线；由 {@link Xlvlib} 构造器调用一次。 */
    public static void register(IEventBus modBus) {
        MOB_EFFECTS.register(modBus);
    }

    private static DeferredHolder<MobEffect, MobEffect> reg(String path, Supplier<? extends MobEffect> supplier) {
        ResourceLocation id = Xlvlib.id(path);
        if (!Xlvlib.MODID.equals(id.getNamespace())) {
            throw new IllegalStateException("xlvlib: 效果 id 必须使用 xlvlib 命名空间，实际为 " + id);
        }
        return MOB_EFFECTS.register(id.getPath(), supplier);
    }
}
