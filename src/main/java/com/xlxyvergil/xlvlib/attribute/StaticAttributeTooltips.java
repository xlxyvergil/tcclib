package com.xlxyvergil.xlvlib.attribute;

import com.google.gson.JsonObject;
import com.xlxyvergil.xlvlib.fusion.FusionData;
import com.xlxyvergil.xlvlib.util.AttributeHelper;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModTooltips;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 静态属性条目的统一 tooltip 渲染入口：各内容模组只声明
 * {@code xlvlib_attribute_modifiers}，均由此处按 display 元数据生成提示行。
 *
 * <p>字段省略（ABSENT）等同空数组，不产生行也不报错；解析失败时只产生 Lib 统一红字。</p>
 */
public final class StaticAttributeTooltips {

    /** 属性数据无效的统一提示键。 */
    public static final String INVALID_KEY = "tooltip.xlvlib.card_data_invalid";

    private StaticAttributeTooltips() {
    }

    /** 按静态属性声明生成 tooltip 行；INVALID 时返回一条统一红字，ABSENT 时返回空表。 */
    public static List<Component> lines(@Nullable ResourceLocation variantId, @Nullable JsonObject raw,
                                        @Nullable FusionData fusion) {
        StaticAttributeModifiers.Result result = StaticAttributeModifiers.resolveFromJson(variantId, raw, fusion);
        if (result.isAbsent()) {
            return List.of();
        }
        if (!result.isValid()) {
            return List.of(Component.translatable(INVALID_KEY).withStyle(ChatFormatting.RED));
        }
        List<Component> lines = new ArrayList<>(result.modifiers().size());
        for (StaticAttributeModifiers.Resolved resolved : result.modifiers()) {
            StaticAttributeModifiers.Declaration declaration = resolved.declaration();
            StaticAttributeModifiers.Display display = declaration.display();
            if (display == null || display.hidden()) {
                continue;
            }
            Holder<Attribute> attribute = AttributeHelper.resolveAttribute(declaration.attributeId().toString());
            if (attribute == null) {
                continue;
            }
            double value = resolved.amount() * display.scale();
            if (display.absolute()) {
                value = Math.abs(value);
            }
            lines.add(WeaponModTooltips.formatModifierTooltip(value, display.format(),
                            Component.translatable(attribute.value().getDescriptionId()))
                    .withStyle(WeaponModTooltips.color(display.color())));
        }
        return List.copyOf(lines);
    }
}
