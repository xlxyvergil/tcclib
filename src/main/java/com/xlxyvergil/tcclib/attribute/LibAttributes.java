package com.xlxyvergil.tcclib.attribute;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraftforge.event.entity.EntityAttributeModificationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 本库共享的游戏属性。注册键的命名空间固定为 {@code tcclib}，
 * 名字形如 {@code tcclib:life_steal}；语言键形如 {@code attribute.name.tcclib.life_steal}。
 */
public final class LibAttributes {

    public static final DeferredRegister<Attribute> ATTRIBUTES =
            DeferredRegister.create(Registries.ATTRIBUTE, "tcclib");

    /**
     * 生命偷取：造成伤害时按比例转化为自身治疗，1.0 = 100%。
     * <p>使用原版 {@code RangedAttribute} 中性回退：不引用 TAA / attributeslib 的类，未安装 TAA 时核心属性照常注册。</p>
     */
    public static final RegistryObject<Attribute> LIFE_STEAL = ATTRIBUTES.register("life_steal",
            () -> new RangedAttribute("attribute.name.tcclib.life_steal", 0.0D, 0.0D, 10.0D).setSyncable(true));

    /** 过量治疗：造成伤害时按比例转化为伤害吸收，1.0 = 100%。 */
    public static final RegistryObject<Attribute> OVERHEAL = ATTRIBUTES.register("overheal",
            () -> new RangedAttribute("attribute.name.tcclib.overheal", 0.0D, 0.0D, 10.0D).setSyncable(true));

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
        event.getTypes().forEach(type -> {
            event.add(type, LIFE_STEAL.get());
            event.add(type, OVERHEAL.get());
        });
    }
}
