package com.xlxyvergil.tcclib.riven;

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
    public static Attribute resolve(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        String normalized = id.startsWith("neoforge:")
                ? "forge:" + id.substring("neoforge:".length())
                : id;
        Attribute direct = lookup(normalized);
        if (direct != null) {
            return direct;
        }
        if (normalized.startsWith("minecraft:")) {
            String path = normalized.substring("minecraft:".length());
            Attribute generic = lookup("minecraft:generic." + path);
            if (generic != null) {
                return generic;
            }
            return lookup("minecraft:player." + path);
        }
        return null;
    }

    @Nullable
    private static Attribute lookup(String id) {
        var location = net.minecraft.resources.ResourceLocation.tryParse(id);
        if (location == null) {
            return null;
        }
        return net.minecraftforge.registries.ForgeRegistries.ATTRIBUTES.getValue(location);
    }

    /** 占位类型，实际属性走 Attribute。 */
    public record RivenAttributeDef(Attribute attribute, AttributeModifier.Operation operation) {
    }
}
