package com.xlxyvergil.tcclib.attribute;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StaticAttributeModifiersTest {
    private static final ResourceLocation VARIANT = ResourceLocation.tryParse("example:card");
    private static final String ITEM = "{\"id\":\"example:card/speed\",\"key\":\"speed\",\"attribute\":\"minecraft:generic.movement_speed\",\"operation\":\"add_value\",\"base\":-0.25,\"scaling\":\"flat\"}";
    private static JsonObject json(String value) { return JsonParser.parseString(value).getAsJsonObject(); }
    private static StaticAttributeModifiers.Parsed parse(String entries) {
        return StaticAttributeModifiers.parse(json("{\"tcclib_attribute_modifiers\":" + entries + "}"), VARIANT);
    }
    private static String withDisplay(String display) {
        return "[" + ITEM.replace("}", ",\"display\":" + display + "}") + "]";
    }
    @Test void validAndImmutable() {
        var result = parse("[" + ITEM + "]");
        assertEquals(StaticAttributeModifiers.Status.VALID, result.status());
        assertEquals(-0.25, result.declarations().get(0).base());
        assertThrows(UnsupportedOperationException.class, () -> result.declarations().clear());
    }
    @Test void absentAndEmpty() {
        assertEquals(StaticAttributeModifiers.Status.ABSENT, StaticAttributeModifiers.parse(json("{}"), VARIANT).status());
        var empty = parse("[]");
        assertEquals(StaticAttributeModifiers.Status.VALID, empty.status());
        assertTrue(empty.declarations().isEmpty());
    }
    @Test void rejectsMalformedGroups() {
        String[] invalid = {"null", "{}", "[null]", "[" + ITEM + "," + ITEM + "]",
                "[" + ITEM.replace("-0.25", "\"1\"") + "]",
                "[" + ITEM.replace("-0.25", "1e999") + "]",
                "[" + ITEM.replace("speed\",\"attribute", "SPEED\",\"attribute") + "]",
                "[" + ITEM.replace("example:card/speed", "example:other/speed") + "]",
                "[" + ITEM.replace("minecraft:generic.movement_speed", "movement_speed") + "]",
                "[" + ITEM.replace("add_value", "addition") + "]",
                "[" + ITEM.replace("flat", "unknown") + "]",
                "[" + ITEM.replace("\"base\":-0.25", "\"base\":-0.25,\"foo\":1") + "]"};
        for (String input : invalid) assertEquals(StaticAttributeModifiers.Status.INVALID, parse(input).status(), input);
    }
    @Test void supportsOperationsAndScaling() {
        for (String operation : new String[]{"add_value", "add_multiplied_base", "add_multiplied_total"}) {
            for (String scaling : new String[]{"flat", "fusion_rank"}) {
                assertEquals(StaticAttributeModifiers.Status.VALID, parse("[" + ITEM.replace("add_value", operation).replace("flat", scaling) + "]").status());
            }
        }
    }
    @Test void acceptsValidDisplay() {
        String[] valid = {
                "{\"format\":\"%.0f%%\",\"scale\":100,\"color\":\"gold\"}",
                "{\"format\":\"%.1f\",\"scale\":1,\"color\":\"white\",\"absolute\":true}",
                "{\"hidden\":true}",
                "{\"hidden\":true,\"scale\":100}",
                "{\"hidden\":true,\"format\":\"%.0f%%\",\"color\":\"gold\"}",
                "{\"format\":\"%.1f\",\"scale\":1,\"color\":\"aqua\",\"absolute\":false,\"hidden\":false}"
        };
        for (String display : valid) {
            assertEquals(StaticAttributeModifiers.Status.VALID, parse(withDisplay(display)).status(), display);
        }
    }
    @Test void rejectsInvalidDisplay() {
        String[] invalid = {
                "{\"format\":\"%s\"}",
                "{\"format\":\"%.2f\"}",
                "{\"color\":\"red\"}",
                "{\"color\":\"dark_blue\"}",
                "{\"foo\":1}",
                "{\"scale\":0}",
                "{\"scale\":-1}",
                "{\"scale\":\"1\"}",
                "{\"scale\":1e999}",
                "{\"absolute\":\"yes\"}",
                "{\"hidden\":1}",
                "{\"scale\":100}",
                "{\"format\":\"%.0f%%\"}",
                "{\"color\":\"gold\"}",
                "{\"format\":\"%.0f%%\",\"scale\":100}",
                "{\"color\":\"gold\",\"scale\":100}",
                "{\"hidden\":false}",
                "1",
                "\"x\""
        };
        for (String display : invalid) {
            assertEquals(StaticAttributeModifiers.Status.INVALID, parse(withDisplay(display)).status(), display);
        }
    }
    @Test void displayFieldsAreParsed() {
        var result = parse(withDisplay("{\"format\":\"%.0f%%\",\"scale\":100,\"color\":\"gold\",\"absolute\":true,\"hidden\":false}"));
        assertEquals(StaticAttributeModifiers.Status.VALID, result.status());
        var display = result.declarations().get(0).display();
        assertNotNull(display);
        assertEquals("%.0f%%", display.format());
        assertEquals(100.0, display.scale());
        assertEquals(StaticAttributeModifiers.Color.GOLD, display.color());
        assertTrue(display.absolute());
        assertFalse(display.hidden());
    }
    @Test void absentDisplayIsNull() {
        var result = parse("[" + ITEM + "]");
        assertEquals(StaticAttributeModifiers.Status.VALID, result.status());
        assertNull(result.declarations().get(0).display());
    }
    @Test void hiddenDisplayMayOmitFormatAndColor() {
        var result = parse(withDisplay("{\"hidden\":true}"));
        assertEquals(StaticAttributeModifiers.Status.VALID, result.status());
        var display = result.declarations().get(0).display();
        assertNotNull(display);
        assertTrue(display.hidden());
        assertNull(display.format());
        assertNull(display.color());
    }
    @Test void cacheIsIdentityScopedAndRetainsInvalidResults() throws Exception {
        var cached = StaticAttributeModifiers.class.getDeclaredMethod("cached", JsonObject.class, ResourceLocation.class);
        cached.setAccessible(true);
        var raw = json("{\"tcclib_attribute_modifiers\":[" + ITEM + "]}");
        var first = (StaticAttributeModifiers.Parsed) cached.invoke(null, raw, VARIANT);
        assertSame(first, cached.invoke(null, raw, VARIANT));
        raw.addProperty("tcclib_attribute_modifiers", "invalid");
        assertSame(first, cached.invoke(null, raw, VARIANT), "same raw instance is a cached snapshot");
        var changed = json("{\"tcclib_attribute_modifiers\":\"invalid\"}");
        var invalid = (StaticAttributeModifiers.Parsed) cached.invoke(null, changed, VARIANT);
        assertEquals(StaticAttributeModifiers.Status.INVALID, invalid.status());
        assertNotNull(invalid.error());
        assertSame(invalid, cached.invoke(null, changed, VARIANT));
        var replacement = json("{\"tcclib_attribute_modifiers\":[" + ITEM + "]}");
        assertNotSame(first, cached.invoke(null, replacement, VARIANT));
        assertEquals(first, cached.invoke(null, replacement, VARIANT));
    }
    @Test void resolvesFusionPerCallAndReplacedRaw() throws Exception {
        var source = new com.xlxyvergil.tcclib.variant.plain.ItemVariantDatapackSource("static_test");
        var rawField = source.getClass().getDeclaredField("rawById");
        rawField.setAccessible(true);
        var raw = json("{\"tcclib_attribute_modifiers\":[" + ITEM.replace("flat", "fusion_rank") + "]}");
        rawField.set(source, java.util.Map.of(VARIANT, raw));
        com.xlxyvergil.tcclib.variant.plain.ItemVariantDatapackSource.register(source);
        assertEquals(StaticAttributeModifiers.Status.INVALID, StaticAttributeModifiers.require(VARIANT, null).status());
        var fusion0 = new com.xlxyvergil.tcclib.fusion.FusionData(0, null, 5, 0);
        var fusion2 = new com.xlxyvergil.tcclib.fusion.FusionData(2, null, 5, 0);
        assertEquals(fusion0.getActualValue(-0.25), StaticAttributeModifiers.require(VARIANT, fusion0).find("speed").amount());
        assertEquals(fusion2.getActualValue(-0.25), StaticAttributeModifiers.require(VARIANT, fusion2).find("speed").amount());
        rawField.set(source, java.util.Map.of(VARIANT, json("{\"tcclib_attribute_modifiers\":[]}")));
        var empty = StaticAttributeModifiers.require(VARIANT, fusion0);
        assertEquals(StaticAttributeModifiers.Status.VALID, empty.status());
        assertTrue(empty.modifiers().isEmpty());
        rawField.set(source, java.util.Map.of(VARIANT, json("{}")));
        assertTrue(StaticAttributeModifiers.resolve(VARIANT, null).isAbsent());
        assertEquals(StaticAttributeModifiers.Status.INVALID, StaticAttributeModifiers.require(VARIANT, null).status());
    }
    @Test void invalidResultNeverEmitsAndIsImmutable() {
        var result = new StaticAttributeModifiers.Result(StaticAttributeModifiers.Status.INVALID, java.util.List.of(), "error");
        assertNull(result.find("speed"));
        assertEquals(0, StaticAttributeModifiers.emit(result, (attribute, operation, amount, key) -> fail("must not emit")));
        assertEquals(0, StaticAttributeModifiers.emit(null, null));
    }
}
