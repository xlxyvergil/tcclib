package com.xlxyvergil.xlvlib.effect;

import java.util.List;
import java.util.Map;

public final class StackEffectPreflightRegression {
    public static void main(String[] args) {
        var d = new StackEffectDefinitions.Definition("test", Map.of(0, "third:a", 1, "third:b"), 2, 20, false, List.of("third:legacy"));
        int[] mutations = {0};
        try {
            var prepared = StackEffectPreflight.resolve(d, 0, id -> id.equals("third:legacy") ? null : id);
            mutations[0] += prepared.mapped().size();
            throw new AssertionError("accepted unknown legacy");
        } catch (IllegalArgumentException expected) { }
        if (mutations[0] != 0) throw new AssertionError("partial mutation");
        var ready = StackEffectPreflight.resolve(d, 1, id -> id);
        if (!ready.selected().equals("third:b") || ready.legacy().size() != 1) throw new AssertionError("resolution");
        if (StackEffectPreflight.nextAmplifier(null, 2) != 0 || StackEffectPreflight.nextAmplifier(0, 2) != 1
                || StackEffectPreflight.nextAmplifier(1, 2) != 1 || StackEffectPreflight.nextAmplifier(-5, 2) != 0)
            throw new AssertionError("stack amplifier");
        System.out.println("StackEffectPreflightRegression passed");
    }
}
