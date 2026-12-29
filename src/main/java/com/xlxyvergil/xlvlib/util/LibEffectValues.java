package com.xlxyvergil.xlvlib.util;

import com.xlxyvergil.xlvlib.Xlvlib;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;

import javax.annotation.Nullable;
import java.util.List;

/** 供内容模组查询原版效果声明使用的固定每级数值；本库效果已无固定每级数值。 */
public final class LibEffectValues {

    /** 本库当前不提供任何固定每级数值键。 */
    public static final List<String> KEYS = List.of();

    private LibEffectValues() {
    }

    public static double value(String key) {
        return 0.0D;
    }

    public static double defaultValue(String key) {
        return 0.0D;
    }

    public static boolean isLibEffect(@Nullable MobEffect effect) {
        if (effect == null) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.MOB_EFFECT.getKey(effect);
        return id != null && Xlvlib.MODID.equals(id.getNamespace());
    }
}
