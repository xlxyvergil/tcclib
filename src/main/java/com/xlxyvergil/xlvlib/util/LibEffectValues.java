package com.xlxyvergil.xlvlib.util;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.effect.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.core.registries.BuiltInRegistries;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 供内容模组查询原版效果声明使用的固定每级数值。 */
public final class LibEffectValues {

    public static final String KEY_ARGON_SCOPE = "argon_scope";
    public static final String KEY_FRAGMENT_SHOT = "fragment_shot";
    public static final String KEY_GILDED_ARGON_SCOPE = "gilded_argon_scope";
    public static final String KEY_GILDED_ARGON_SCOPE_KILL = "gilded_argon_scope_kill";
    public static final String KEY_GILDED_BULLET_SPREAD = "gilded_bullet_spread";
    public static final String KEY_GILDED_HYDRAULIC_CROSSHAIR = "gilded_hydraulic_crosshair";
    public static final String KEY_GILDED_HYDRAULIC_CROSSHAIR_KILL = "gilded_hydraulic_crosshair_kill";
    public static final String KEY_GILDED_INFERNAL_CHAMBER = "gilded_infernal_chamber";
    public static final String KEY_GILDED_SPLIT_CHAMBER = "gilded_split_chamber";
    public static final String KEY_GILDED_STEEL_SLASH = "gilded_steel_slash";
    public static final String KEY_HEAVEN_FIRE_APOCALYPSE_BUFF = "heaven_fire_apocalypse_buff";
    public static final String KEY_HYDRAULIC_CROSSHAIR = "hydraulic_crosshair";
    public static final String KEY_LASER_SCOPE = "laser_scope";
    public static final String KEY_SHARP_AMMO = "sharp_ammo";
    public static final String KEY_SHARP_BULLET = "sharp_bullet";

    public static final List<String> KEYS = List.of(
        KEY_ARGON_SCOPE,
        KEY_FRAGMENT_SHOT,
        KEY_GILDED_ARGON_SCOPE,
        KEY_GILDED_ARGON_SCOPE_KILL,
        KEY_GILDED_BULLET_SPREAD,
        KEY_GILDED_HYDRAULIC_CROSSHAIR,
        KEY_GILDED_HYDRAULIC_CROSSHAIR_KILL,
        KEY_GILDED_INFERNAL_CHAMBER,
        KEY_GILDED_SPLIT_CHAMBER,
        KEY_GILDED_STEEL_SLASH,
        KEY_HEAVEN_FIRE_APOCALYPSE_BUFF,
        KEY_HYDRAULIC_CROSSHAIR,
        KEY_LASER_SCOPE,
        KEY_SHARP_AMMO,
        KEY_SHARP_BULLET);

    private static final Map<String, Double> DEFAULTS;

    static {
        Map<String, Double> defaults = new LinkedHashMap<>(32);
        defaults.put(KEY_ARGON_SCOPE, ArgonScopeEffect.DEFAULT_VALUE_PER_LEVEL);
        defaults.put(KEY_FRAGMENT_SHOT, FragmentShotEffect.DEFAULT_VALUE_PER_LEVEL);
        defaults.put(KEY_GILDED_ARGON_SCOPE, GildedArgonScopeEffect.DEFAULT_VALUE_PER_LEVEL);
        defaults.put(KEY_GILDED_ARGON_SCOPE_KILL, GildedArgonScopeKillEffect.DEFAULT_VALUE_PER_LEVEL);
        defaults.put(KEY_GILDED_BULLET_SPREAD, GildedBulletSpreadEffect.DEFAULT_VALUE_PER_LEVEL);
        defaults.put(KEY_GILDED_HYDRAULIC_CROSSHAIR, GildedHydraulicCrosshairEffect.DEFAULT_VALUE_PER_LEVEL);
        defaults.put(KEY_GILDED_HYDRAULIC_CROSSHAIR_KILL, GildedHydraulicCrosshairKillEffect.DEFAULT_VALUE_PER_LEVEL);
        defaults.put(KEY_GILDED_INFERNAL_CHAMBER, GildedInfernalChamberEffect.DEFAULT_VALUE_PER_LEVEL);
        defaults.put(KEY_GILDED_SPLIT_CHAMBER, GildedSplitChamberEffect.DEFAULT_VALUE_PER_LEVEL);
        defaults.put(KEY_GILDED_STEEL_SLASH, GildedSteelSlashEffect.DEFAULT_VALUE_PER_LEVEL);
        defaults.put(KEY_HEAVEN_FIRE_APOCALYPSE_BUFF, HeavenFireApocalypseBuffEffect.DEFAULT_VALUE_PER_LEVEL);
        defaults.put(KEY_HYDRAULIC_CROSSHAIR, HydraulicCrosshairEffect.DEFAULT_VALUE_PER_LEVEL);
        defaults.put(KEY_LASER_SCOPE, LaserScopeEffect.DEFAULT_VALUE_PER_LEVEL);
        defaults.put(KEY_SHARP_AMMO, SharpAmmoEffect.DEFAULT_VALUE_PER_LEVEL);
        defaults.put(KEY_SHARP_BULLET, SharpBulletEffect.DEFAULT_VALUE_PER_LEVEL);
        DEFAULTS = Collections.unmodifiableMap(defaults);
    }

    private LibEffectValues() {
    }

    public static double value(String key) {
        return defaultValue(key);
    }

    public static double defaultValue(String key) {
        Double value = key == null ? null : DEFAULTS.get(key);
        return value == null ? 0.0D : value;
    }

    public static boolean isLibEffect(@Nullable MobEffect effect) {
        if (effect == null) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.MOB_EFFECT.getKey(effect);
        return id != null && Xlvlib.MODID.equals(id.getNamespace());
    }
}
