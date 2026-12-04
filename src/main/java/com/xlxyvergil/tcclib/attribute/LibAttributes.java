package com.xlxyvergil.tcclib.attribute;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 本库共享的游戏属性。注册键的命名空间固定为 {@code tcclib}，
 * 名字形如 {@code tcclib:life_steal}；语言键形如 {@code attribute.name.tcclib.life_steal}。
 *
 * <p>{@link RangedAttribute} 的第一个参数是<b>完整</b>的翻译键（不是相对路径）——原版
 * {@code DefaultAttributes} 也是传完整键，这里与 1.20.1 版保持一致。</p>
 */
public final class LibAttributes {

    public static final DeferredRegister<Attribute> ATTRIBUTES =
            DeferredRegister.create(Registries.ATTRIBUTE, "tcclib");

    /** 生命偷取：造成伤害时按比例转化为自身治疗，1.0 = 100%。 */
    public static final DeferredHolder<Attribute, Attribute> LIFE_STEAL = ATTRIBUTES.register("life_steal",
            () -> new RangedAttribute("attribute.name.tcclib.life_steal", 0.0D, 0.0D, 10.0D).setSyncable(true));

    /** 过量治疗：造成伤害时按比例转化为伤害吸收，1.0 = 100%。 */
    public static final DeferredHolder<Attribute, Attribute> OVERHEAL = ATTRIBUTES.register("overheal",
            () -> new RangedAttribute("attribute.name.tcclib.overheal", 0.0D, 0.0D, 10.0D).setSyncable(true));

    private LibAttributes() {}

    /** 由主类在构造器里调用，把 DeferredRegister 挂到 mod 事件总线。 */
    public static void register(IEventBus modEventBus) {
        ATTRIBUTES.register(modEventBus);
    }
}
