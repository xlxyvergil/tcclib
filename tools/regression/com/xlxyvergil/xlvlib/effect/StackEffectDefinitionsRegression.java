package com.xlxyvergil.xlvlib.effect;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;

/** Standalone parser checks; invoke explicitly with JavaExec, not as a JUnit test. */
public final class StackEffectDefinitionsRegression {
    private static final String ENTRY = "{\"trigger\":\"melee_kill\",\"effects_by_rank\":{\"0\":\"thirdparty:first\",\"1\":\"other:second\"},\"max_stacks\":256,\"duration_seconds\":0.01,\"legacy_effects\":[\"thirdparty:legacy\"]}";

    public static void main(String[] args) {
        List<StackEffectDefinitions.Definition> parsed = parse(ENTRY, 1);
        if (parsed.size() != 1 || parsed.get(0).maxStacks() != 256 || parsed.get(0).durationTicks() != 1
                || !parsed.get(0).effectsByRank().get(1).equals("other:second")) throw new AssertionError("valid third-party definition");
        reject(ENTRY.replace("\"1\":\"other:second\"", "\"2\":\"other:second\""), 1);
        reject(ENTRY.replace("other:second", "thirdparty:first"), 1);
        reject(ENTRY.replace("other:second", "bad_id"), 1);
        reject(ENTRY.replace("thirdparty:legacy", "other:second"), 1);
        reject(ENTRY.replace("\"max_stacks\":256", "\"max_stacks\":257"), 1);
        reject(ENTRY.replace("0.01", "1e999"), 1);
        reject(ENTRY.replace("0.01", "107374183"), 1);
        reject(ENTRY.replace("melee_kill", "unknown"), 1);
        reject(ENTRY.replace("\"max_stacks\":256", "\"max_stacks\":256,\"effect\":\"x:y\""), 1);
        reject(ENTRY.replace("\"1\":\"other:second\"", "\"01\":\"other:second\""), 1);
        if (!StackEffectDefinitions.parse(new JsonObject(), 1, s -> false).isEmpty()) throw new AssertionError("absent");
        System.out.println("StackEffectDefinitionsRegression passed");
    }
    private static List<StackEffectDefinitions.Definition> parse(String entry, int max) {
        return StackEffectDefinitions.parse(JsonParser.parseString("{\"xlvlib_stack_effects\":[" + entry + "]}").getAsJsonObject(), max, "melee_kill"::equals);
    }
    private static void reject(String entry, int max) {
        try { parse(entry, max); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("accepted invalid entry: " + entry);
    }
}
