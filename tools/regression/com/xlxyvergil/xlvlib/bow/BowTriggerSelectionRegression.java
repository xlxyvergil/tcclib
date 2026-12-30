package com.xlxyvergil.xlvlib.bow;

/** Pure source matching and live-rank checks; run with the regression JavaExec task. */
public final class BowTriggerSelectionRegression {
    public static void main(String[] args) {
        var source = new BowTriggerSelection.Source("other:slot", 2, "other:card", "other:definition", "other:trigger", true);
        if (!BowTriggerSelection.matchesItem("other:bow", "other:bow") || BowTriggerSelection.matchesItem("other:bow", "other:other_bow") || BowTriggerSelection.matchesItem("", "")) throw new AssertionError("weapon item");
        if (BowTriggerSelection.matches(source, "other:slot", 2, "other:card", "other:definition", "other:trigger", false)) throw new AssertionError("headshot");
        if (!BowTriggerSelection.matches(source, "other:slot", 2, "other:card", "other:definition", "other:trigger", true)) throw new AssertionError("same source");
        if (BowTriggerSelection.matches(source, "other:slot", 2, "other:wrong", "other:definition", "other:trigger", true)) throw new AssertionError("variant");
        if (BowTriggerSelection.matches(source, "other:slot", 3, "other:card", "other:definition", "other:trigger", true)) throw new AssertionError("slot");
        if (BowTriggerSelection.matches(source, "other:slot", 2, "other:card", "other:other", "other:trigger", true)) throw new AssertionError("definition");
        int firingRank = 0, currentRank = 3;
        int oldAmplifier = BowTriggerSelection.currentAmplifier(2, 2, firingRank);
        int hitAmplifier = BowTriggerSelection.currentAmplifier(2, 2, currentRank);
        if (oldAmplifier != 1 || hitAmplifier != 7 || oldAmplifier == hitAmplifier) throw new AssertionError("live rank");
        if (BowTriggerSelection.currentAmplifier(128, 127, Integer.MAX_VALUE) != 127) throw new AssertionError("cap");
        System.out.println("BowTriggerSelectionRegression passed");
    }
}
