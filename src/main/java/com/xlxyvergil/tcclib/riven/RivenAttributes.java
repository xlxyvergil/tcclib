package com.xlxyvergil.tcclib.riven;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import javax.annotation.Nullable;

/** 属性名解析：原名、generic、player 三段回退。 */
public final class RivenAttributes {

    public static final RivenAttributeDef[] NONE = new RivenAttributeDef[0];

    private RivenAttributes() {
    }

    @Nullable
    public static Holder<Attribute> resolve(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        Holder<Attribute> direct = lookup(id);
        if (direct != null) {
            return direct;
        }
        if (id.startsWith("minecraft:")) {
            String path = id.substring("minecraft:".length());
            Holder<Attribute> generic = lookup("minecraft:generic." + path);
            if (generic != null) {
                return generic;
            }
            return lookup("minecraft:player." + path);
        }
        return null;
    }

    @Nullable
    private static Holder<Attribute> lookup(String id) {
        var location = net.minecraft.resources.ResourceLocation.tryParse(id);
        if (location == null) {
            return null;
        }
        // 1.21.1：属性注册表是 BuiltInRegistries.ATTRIBUTE，对外以 Holder<Attribute> 暴露
        return BuiltInRegistries.ATTRIBUTE.getHolder(location).map(h -> (Holder<Attribute>) h).orElse(null);
    }

    /** 占位类型，实际属性走 Attribute。 */
    public record RivenAttributeDef(Attribute attribute, AttributeModifier.Operation operation) {
    }
}
