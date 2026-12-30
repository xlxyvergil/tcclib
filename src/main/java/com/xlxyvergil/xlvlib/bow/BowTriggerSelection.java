package com.xlxyvergil.xlvlib.bow;

import com.xlxyvergil.xlvlib.effect.EffectLevels;
import java.util.Objects;

/** Pure matching rules for a source captured at shot time and its current installed definition. */
public final class BowTriggerSelection {
    private BowTriggerSelection() { }
    public record Source(String group, int index, String variant, String definition, String type, boolean headshotOnly) { }
    /** Identity means item type plus source coordinates, not ItemStack object identity. */
    public static boolean matchesItem(String expected, String actual) {
        return expected != null && !expected.isEmpty() && expected.equals(actual);
    }
    public static boolean matches(Source source, String group, int index, String variant, String definition, String type, boolean headshot) {
        return source != null && (!source.headshotOnly() || headshot) && source.index() == index
                && Objects.equals(source.group(), group) && Objects.equals(source.variant(), variant)
                && Objects.equals(source.definition(), definition) && Objects.equals(source.type(), type);
    }
    public static int currentAmplifier(int baseLevel, int levelsPerRank, int rank) {
        return EffectLevels.displayLevel(baseLevel, levelsPerRank, rank) - 1;
    }
}
