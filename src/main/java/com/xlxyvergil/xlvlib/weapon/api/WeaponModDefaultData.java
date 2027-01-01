package com.xlxyvergil.xlvlib.weapon.api;

import com.xlxyvergil.xlvlib.attribute.StaticAttributeModifiers;
import com.xlxyvergil.xlvlib.card.DynamicCardValues;
import com.xlxyvergil.xlvlib.fusion.FusionData;
import com.xlxyvergil.xlvlib.util.AttributeHelper;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Default data-driven behavior for ordinary definition-backed hosts. */
public final class WeaponModDefaultData {
    private WeaponModDefaultData() { }

    public static StaticAttributeModifiers.Result attributes(ItemStack stack, ItemVariantDefinition definition) {
        return StaticAttributeModifiers.resolveFromJson(definition.id(),
                WeaponModDefinitions.source().rawJson(definition.id()), FusionData.from(stack));
    }

    public static void collect(ItemStack stack, ItemVariantDefinition definition, ModifierSink sink) {
        StaticAttributeModifiers.emit(attributes(stack, definition), sink);
    }

    /** Dynamic keys have content-specific meanings; effects and behaviors explicitly request them. */
    public static double dynamicValue(ItemStack stack, String key, double fallback) {
        ItemVariantDefinition definition = WeaponModItem.definitionOf(stack);
        if (definition == null) return fallback;
        return DynamicCardValues.resolveFromJson(definition.id(), WeaponModDefinitions.source().rawJson(definition.id()))
                .value(key, FusionData.from(stack), fallback);
    }

    public static void appendTooltip(ItemStack stack, ItemVariantDefinition definition, List<Component> tooltip) {
        var result = attributes(stack, definition);
        if (!result.isValid()) return;
        for (var resolved : result.modifiers()) {
            var declaration = resolved.declaration();
            var display = declaration.display();
            if (display == null || display.hidden()) continue;
            var attribute = AttributeHelper.resolveAttribute(declaration.attributeId().toString());
            if (attribute == null) continue;
            double amount = resolved.amount() * display.scale();
            if (display.absolute()) amount = Math.abs(amount);
            tooltip.add(WeaponModTooltips.formatModifierTooltip(amount, display.format(),
                    Component.translatable(attribute.value().getDescriptionId())).withStyle(WeaponModTooltips.color(display.color())));
        }
    }
}
