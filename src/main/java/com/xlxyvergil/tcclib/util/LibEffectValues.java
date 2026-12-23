package com.xlxyvergil.tcclib.util;

import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.config.LibConfig;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.core.registries.BuiltInRegistries;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * 本库效果数值的唯一读取入口，以及效果属性修饰符的施加/移除帮助方法。
 *
 * <h2>为什么数值不能烘焙进效果实例</h2>
 * <p>效果在注册期构造，那一刻配置还没载入，所以旧的写法只能是
 * {@code public static final double VALUE_PER_LEVEL} 这样的常量。
 * 现在要支持配置，就得把数值的读取推迟到<b>施加效果时</b>：
 * 效果类里只留 {@code DEFAULT_VALUE_PER_LEVEL} 作基线与兜底，真正的数值每次施加时从这里取。</p>
 *
 * <h2>两端同源</h2>
 * <p>服务端登录时把 {@code tcclib-common.toml} 全文下发给客户端，客户端写盘并灌进自己的
 * {@code ModConfigSpec}（见 {@link LibConfig#applySynced(String)}）。此后<b>两端读的是同一份配置</b>，
 * 所以这里只有一条读取路径：{@link LibConfig#effectValue(String)}。不再有「客户端缓存值」这一层。</p>
 */
public final class LibEffectValues {

    /** 氩晶瞄具：暴击率。 */
    public static final String KEY_ARGON_SCOPE = "argon_scope";
    /** 破片弹：暴击伤害。 */
    public static final String KEY_FRAGMENT_SHOT = "fragment_shot";
    /** 镀金氩晶瞄具：暴击率。 */
    public static final String KEY_GILDED_ARGON_SCOPE = "gilded_argon_scope";
    /** 镀金氩晶瞄具（击杀）：暴击率。 */
    public static final String KEY_GILDED_ARGON_SCOPE_KILL = "gilded_argon_scope_kill";
    /** 镀金散射弹：弹丸数量。 */
    public static final String KEY_GILDED_BULLET_SPREAD = "gilded_bullet_spread";
    /** 镀金液压准星：暴击率。 */
    public static final String KEY_GILDED_HYDRAULIC_CROSSHAIR = "gilded_hydraulic_crosshair";
    /** 镀金液压准星（击杀）：暴击率。 */
    public static final String KEY_GILDED_HYDRAULIC_CROSSHAIR_KILL = "gilded_hydraulic_crosshair_kill";
    /** 镀金炼狱膛室：弹丸数量。 */
    public static final String KEY_GILDED_INFERNAL_CHAMBER = "gilded_infernal_chamber";
    /** 镀金分裂膛室：弹丸数量。 */
    public static final String KEY_GILDED_SPLIT_CHAMBER = "gilded_split_chamber";
    /** 镀金钢刃斩：暴击伤害。 */
    public static final String KEY_GILDED_STEEL_SLASH = "gilded_steel_slash";
    /** 天火天罚增益：枪械伤害。 */
    public static final String KEY_HEAVEN_FIRE_APOCALYPSE_BUFF = "heaven_fire_apocalypse_buff";
    /** 液压准星：暴击率。 */
    public static final String KEY_HYDRAULIC_CROSSHAIR = "hydraulic_crosshair";
    /** 激光瞄具：暴击率。 */
    public static final String KEY_LASER_SCOPE = "laser_scope";
    /** 锐利弹药：暴击伤害。 */
    public static final String KEY_SHARP_AMMO = "sharp_ammo";
    /** 锐利弹头：暴击伤害。 */
    public static final String KEY_SHARP_BULLET = "sharp_bullet";

    /**
     * 全部 15 个效果 key，顺序与 {@code LibConfig} 里的登记顺序一致。
     * <p>这个顺序与 {@code tcclib-common.toml} 里 {@code [effect_value]} 段的键顺序相同，
     * 出问题时可以直接按顺序对着配置文件核对。</p>
     */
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

    /**
     * key → 编译期默认值。
     * <p>必须与各 effect 类的 {@code DEFAULT_VALUE_PER_LEVEL} 以及
     * {@code LibConfig} 里 {@code defineInRange} 的默认值三者一致——这是存档与平衡的基线。
     * 这里不再引用效果类，避免 util 与 effect 互相依赖。</p>
     */
    private static final Map<String, Double> DEFAULTS;

    static {
        Map<String, Double> defaults = new LinkedHashMap<>(32);
        defaults.put(KEY_ARGON_SCOPE, 0.15D);
        defaults.put(KEY_FRAGMENT_SHOT, 0.11D);
        defaults.put(KEY_GILDED_ARGON_SCOPE, 0.11D);
        defaults.put(KEY_GILDED_ARGON_SCOPE_KILL, 0.033D);
        defaults.put(KEY_GILDED_BULLET_SPREAD, 0.025D);
        defaults.put(KEY_GILDED_HYDRAULIC_CROSSHAIR, 0.11D);
        defaults.put(KEY_GILDED_HYDRAULIC_CROSSHAIR_KILL, 0.033D);
        defaults.put(KEY_GILDED_INFERNAL_CHAMBER, 0.025D);
        defaults.put(KEY_GILDED_SPLIT_CHAMBER, 0.025D);
        defaults.put(KEY_GILDED_STEEL_SLASH, 0.025D);
        defaults.put(KEY_HEAVEN_FIRE_APOCALYPSE_BUFF, 0.5D);
        defaults.put(KEY_HYDRAULIC_CROSSHAIR, 0.15D);
        defaults.put(KEY_LASER_SCOPE, 0.13D);
        defaults.put(KEY_SHARP_AMMO, 0.08D);
        defaults.put(KEY_SHARP_BULLET, 0.13D);
        DEFAULTS = Collections.unmodifiableMap(defaults);
    }

    private LibEffectValues() {
    }

    /**
     * 有效值：读本端配置里的 {@code effect_value.<key>}。
     *
     * <p>两端同源——客户端登录后会被服务端下发的配置覆盖，所以这里不需要区分物理端。</p>
     *
     * @param key 效果 key，见 {@link #KEYS}
     * @return 该效果每级的加成数值；未知 key 返回 {@code 0.0}
     */
    public static double value(String key) {
        return LibConfig.effectValue(key);
    }

    /**
     * 编译期默认值（存档/平衡基线）。
     *
     * @param key 效果 key，见 {@link #KEYS}
     * @return 默认值；未知 key 返回 {@code 0.0}
     */
    public static double defaultValue(String key) {
        Double value = key == null ? null : DEFAULTS.get(key);
        return value == null ? 0.0D : value;
    }

    /** 该效果是否属于本库（注册名命名空间为 {@code tcclib}）。 */
    public static boolean isLibEffect(@Nullable MobEffect effect) {
        if (effect == null) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.MOB_EFFECT.getKey(effect);
        return id != null && Tcclib.MODID.equals(id.getNamespace());
    }

    /**
     * 同 {@link #isLibEffect(MobEffect)}，但收 1.21.1 的效果指针 {@code Holder<MobEffect>}。
     *
     * <p>{@code MobEffectInstance#getEffect()} 在 1.21.1 返回的是 Holder，所以遍历在线玩家
     * 身上效果的那几处（配置同步、效果刷新）走这个重载，避免每次 holder → value → 反查 key。</p>
     */
    public static boolean isLibEffect(@Nullable Holder<MobEffect> effect) {
        if (effect == null) {
            return false;
        }
        return effect.unwrapKey()
            .map(key -> Tcclib.MODID.equals(key.location().getNamespace()))
            .orElse(false);
    }

    /**
     * 按当前有效值为实体施加效果属性修饰符。
     *
     * <p>调用点只应该是效果的 {@code addAttributeModifiers}。每次施加都会先按 UUID 移除同一条旧修饰符，
     * 再按新数值重建：这样配置重载或客户端同步到新值后重施一遍不会叠加出双份修饰符，
     * 等级变化时也不会残留上一级的数值。</p>
     *
     * @param entity       效果载体的实体（可为 null）；两端读同一份配置，故不再用它区分取值来源
     * @param attributeMap 实体属性表
     * @param attribute    目标属性（1.21.1 为 {@code Holder<Attribute>}）
     * @param modifierUuid 修饰符 UUID 字符串，<b>必须保持固定不变</b>，否则存档里已存在的同名修饰符会叠加而不是被替换
     * @param modifierName 修饰符显示名；1.21.1 的 {@code AttributeModifier} 已无名字字段，此参数仅为保持调用点不变而保留
     * @param key          效果 key，见 {@link #KEYS}
     * @param amplifier    效果等级（0 基），最终数值 = 每级数值 × (amplifier + 1)
     */
    public static void applyModifier(@Nullable LivingEntity entity, @Nullable AttributeMap attributeMap,
                                     @Nullable Holder<Attribute> attribute, @Nullable String modifierUuid,
                                     Supplier<String> modifierName, String key, int amplifier) {
        if (attributeMap == null || attribute == null) {
            return;
        }
        AttributeInstance instance = attributeMap.getInstance(attribute);
        if (instance == null) {
            return;
        }
        UUID uuid = parseUuid(modifierUuid);
        if (uuid == null) {
            return;
        }
        ResourceLocation id = AttributeHelper.modifierId(uuid);
        // 两端同源：客户端登录后配置已被服务端那份覆盖，所以这里只有一条读取路径
        double amount = value(key) * (amplifier + 1);

        AttributeModifier existing = instance.getModifier(id);
        if (amount == 0.0D) {
            // 配置成 0 等价于「不生效」，不注册零值修饰符（省掉无意义的属性重算与同步）
            if (existing != null) {
                instance.removeModifier(id);
            }
            return;
        }
        if (existing != null && existing.amount() == amount
            && existing.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE) {
            // 数值与运算方式都没变（例如反复刷新同一个效果）：保留现有修饰符
            return;
        }
        if (existing != null) {
            instance.removeModifier(id);
        }
        instance.addTransientModifier(
            new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    /**
     * 按 UUID 移除效果属性修饰符；没有这条修饰符时静默返回。
     *
     * <p>调用点只应该是效果的 {@code removeAttributeModifiers}。这里用 UUID 而不是修饰符实例来删，
     * 因为重施过之后实例已经换了新对象，按 UUID 删才能确保旧值不残留。</p>
     */
    public static void removeModifier(@Nullable AttributeMap attributeMap, @Nullable Holder<Attribute> attribute,
                                      @Nullable String modifierUuid) {
        if (attributeMap == null || attribute == null) {
            return;
        }
        AttributeInstance instance = attributeMap.getInstance(attribute);
        if (instance == null) {
            return;
        }
        UUID uuid = parseUuid(modifierUuid);
        if (uuid == null) {
            return;
        }
        instance.removeModifier(AttributeHelper.modifierId(uuid));
    }

    /**
     * 解析修饰符 UUID。
     *
     * @return 解析失败或入参为空时返回 {@code null}，由调用方跳过施加——宁可不加成也不抛异常打断玩家登录
     */
    @Nullable
    private static UUID parseUuid(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            Tcclib.LOGGER.warn("tcclib: 效果修饰符 UUID 为空，已跳过");
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            Tcclib.LOGGER.warn("tcclib: 效果修饰符 UUID 非法，已跳过: {}", raw);
            return null;
        }
    }
}
