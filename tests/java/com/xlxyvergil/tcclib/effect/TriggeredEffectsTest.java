package com.xlxyvergil.tcclib.effect;

import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TriggeredEffectsTest {
    private static final String ENTRY = "{\"id\":\"test:one\",\"type\":\"on_headshot\",\"effect\":\"test:effect\",\"baseLevel\":2,\"levelsPerRank\":3,\"params\":{\"durationSeconds\":4}}";
    private TriggeredEffects.Parsed parse(String json) {
        return TriggeredEffects.parse(JsonParser.parseString(json).getAsJsonObject(), ResourceLocation.tryParse("test:variant"), id -> fail("No registry lookup expected"));
    }
    private TriggeredEffects.Parsed array(String value) { return parse("{\"tcclib_triggered_effects\":" + value + "}"); }
    @Test void absenceAndEmptyAreDistinct() {
        assertEquals(TriggeredEffects.Status.ABSENT, parse("{}").status());
        assertEquals(TriggeredEffects.Status.VALID, array("[]").status());
        assertTrue(array("[]").definitions().isEmpty());
    }
    @Test void ranksAndCap() {
        var decoded = TriggeredEffects.decode(JsonParser.parseString("[" + ENTRY + "]"));
        assertEquals(1, decoded.size());
        var spec = decoded.get(0);
        assertEquals(ResourceLocation.tryParse("test:effect"), spec.effectId());
        assertEquals(TriggeredEffects.Type.ON_HEADSHOT, spec.type());
        assertEquals(4, spec.durationSeconds());
        var def = new TriggeredEffects.Definition(spec.id(), spec.type(), spec.effectId(), null,
                spec.baseLevel(), spec.levelsPerRank(), spec.durationSeconds());
        assertEquals(2, TriggeredEffects.displayLevel(def, 0));
        assertEquals(5, TriggeredEffects.displayLevel(def, 1));
        assertEquals(128, TriggeredEffects.displayLevel(def, Integer.MAX_VALUE));
    }
    @Test void invalidDefinitionsFailClosed() {
        for (String value : new String[]{"null", "{}", "[4]", "[" + ENTRY + "," + ENTRY + "]",
                "[" + ENTRY.replace("\"baseLevel\":2", "\"baseLevel\":\"2\"") + "]",
                "[" + ENTRY.replace("\"baseLevel\":2", "\"baseLevel\":129") + "]",
                "[" + ENTRY.replace("\"levelsPerRank\":3", "\"levelsPerRank\":128") + "]",
                "[" + ENTRY.replace("\"durationSeconds\":4", "\"durationSeconds\":107374183") + "]",
                "[" + ENTRY.replace("\"type\":\"on_headshot\"", "\"type\":\"unknown\"") + "]",
                "[" + ENTRY.replace("\"id\":\"test:one\"", "\"id\":\"INVALID\"") + "]",
                "[" + ENTRY.replace("\"params\":{", "\"extra\":1,\"params\":{") + "]"}) {
            var result = array(value);
            assertEquals(TriggeredEffects.Status.INVALID, result.status(), value);
            assertTrue(result.definitions().isEmpty());
        }
    }
    @Test void missingRegistryEffectIsInvalid() {
        var raw = JsonParser.parseString("{\"tcclib_triggered_effects\":[" + ENTRY + "]}").getAsJsonObject();
        assertEquals(TriggeredEffects.Status.INVALID, TriggeredEffects.parse(raw, null, id -> null).status());
    }
}
