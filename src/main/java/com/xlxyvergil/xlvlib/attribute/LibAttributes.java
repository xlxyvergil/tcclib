package com.xlxyvergil.xlvlib.attribute;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraftforge.event.entity.EntityAttributeModificationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 本库共享的游戏属性。注册键的命名空间固定为 {@code xlvlib}，
 * 名字形如 {@code xlvlib:life_steal}；语言键形如 {@code attribute.name.xlvlib.life_steal}。
 */
public final class LibAttributes {

    public static final DeferredRegister<Attribute> ATTRIBUTES =
            DeferredRegister.create(Registries.ATTRIBUTE, "xlvlib");

    /**
     * 生命偷取：造成伤害时按比例转化为自身治疗，1.0 = 100%。
     * <p>使用原版 {@code RangedAttribute} 中性回退：不引用 TAA / attributeslib 的类，未安装 TAA 时核心属性照常注册。</p>
     */
    public static final RegistryObject<Attribute> LIFE_STEAL = ATTRIBUTES.register("life_steal",
            () -> new RangedAttribute("attribute.name.xlvlib.life_steal", 0.0D, 0.0D, 10.0D).setSyncable(true));

    /** 过量治疗：造成伤害时按比例转化为伤害吸收，1.0 = 100%。 */
    public static final RegistryObject<Attribute> OVERHEAL = ATTRIBUTES.register("overheal",
            () -> new RangedAttribute("attribute.name.xlvlib.overheal", 0.0D, 0.0D, 10.0D).setSyncable(true));

    /** Bow multipliers default to one; bonuses below are additive. */
    public static final RegistryObject<Attribute> BOW_DRAW_SPEED = ATTRIBUTES.register("bow_draw_speed",
            () -> new RangedAttribute("attribute.name.xlvlib.bow_draw_speed", 1.0D, 0.05D, 21.0D).setSyncable(true));
    public static final RegistryObject<Attribute> BOW_PROJECTILE_SPEED = ATTRIBUTES.register("bow_projectile_speed",
            () -> new RangedAttribute("attribute.name.xlvlib.bow_projectile_speed", 1.0D, 0.0D, 21.0D).setSyncable(true));
    public static final RegistryObject<Attribute> BOW_PIERCE = ATTRIBUTES.register("bow_pierce",
            () -> new RangedAttribute("attribute.name.xlvlib.bow_pierce", 0.0D, 0.0D, 127.0D).setSyncable(true));
    public static final RegistryObject<Attribute> BOW_HEADSHOT_DAMAGE = ATTRIBUTES.register("bow_headshot_damage",
            () -> new RangedAttribute("attribute.name.xlvlib.bow_headshot_damage", 0.0D, 0.0D, 100.0D).setSyncable(true));

    public static final RegistryObject<Attribute> INITIAL_COMBO = ATTRIBUTES.register("initial_combo",
            () -> new RangedAttribute("attribute.name.xlvlib.initial_combo", 0.0D, 0.0D, Double.MAX_VALUE).setSyncable(true));
    public static final RegistryObject<Attribute> COMBO_DURATION = ATTRIBUTES.register("combo_duration",
            () -> new RangedAttribute("attribute.name.xlvlib.combo_duration", 2.0D, 0.0D, Double.MAX_VALUE).setSyncable(true));

    public static final RegistryObject<Attribute> SHIELD_CAPACITY = ATTRIBUTES.register("shield_capacity",
            () -> new RangedAttribute("attribute.name.xlvlib.shield_capacity", 0.0D, 0.0D, 1_000_000.0D).setSyncable(true));
    public static final RegistryObject<Attribute> SHIELD_REGEN_MULTIPLIER = ATTRIBUTES.register("shield_regen_multiplier",
            () -> new RangedAttribute("attribute.name.xlvlib.shield_regen_multiplier", 1.0D, 0.0D, 10_000.0D).setSyncable(true));
    public static final RegistryObject<Attribute> SHIELD_REGEN_DELAY = ATTRIBUTES.register("shield_regen_delay",
            () -> new RangedAttribute("attribute.name.xlvlib.shield_regen_delay", 1.0D, 0.0D, 86_400.0D).setSyncable(true));
    public static final RegistryObject<Attribute> SHIELD_BREAK_EXTRA_DELAY = ATTRIBUTES.register("shield_break_extra_delay",
            () -> new RangedAttribute("attribute.name.xlvlib.shield_break_extra_delay", 3.0D, 0.0D, 86_400.0D).setSyncable(true));
    public static final RegistryObject<Attribute> SHIELD_DAMAGE_REDUCTION = ATTRIBUTES.register("shield_damage_reduction",
            () -> new RangedAttribute("attribute.name.xlvlib.shield_damage_reduction", 0.0D, 0.0D, 1.0D).setSyncable(true));

    private LibAttributes() {}

    /** 由主类在构造器里调用，把 DeferredRegister 挂到 mod 事件总线。 */
    public static void register(IEventBus modEventBus) {
        ATTRIBUTES.register(modEventBus);
    }

    /**
     * 把本库属性注入所有实体类型（不是只注入玩家）。
     * <p>{@code LifeStealOverhealHandler} 订阅的是通用 {@code LivingHurtEvent}，任何生物当攻击者都会走到，
     * 缺少属性的生物（狼、僵尸、骷髅…）会在读属性时抛 {@code Can't find attribute}。</p>
     */
    public static void injectIntoEntities(EntityAttributeModificationEvent event) {
        event.add(net.minecraft.world.entity.EntityType.PLAYER, INITIAL_COMBO.get());
        event.add(net.minecraft.world.entity.EntityType.PLAYER, COMBO_DURATION.get());
        event.getTypes().forEach(type -> {
            event.add(type, LIFE_STEAL.get());
            event.add(type, OVERHEAL.get());
            event.add(type, BOW_DRAW_SPEED.get());
            event.add(type, BOW_PROJECTILE_SPEED.get());
            event.add(type, BOW_PIERCE.get());
            event.add(type, BOW_HEADSHOT_DAMAGE.get());
            event.add(type, SHIELD_CAPACITY.get());
            event.add(type, SHIELD_REGEN_MULTIPLIER.get());
            event.add(type, SHIELD_REGEN_DELAY.get());
            event.add(type, SHIELD_BREAK_EXTRA_DELAY.get());
            event.add(type, SHIELD_DAMAGE_REDUCTION.get());
        });
    }
}
