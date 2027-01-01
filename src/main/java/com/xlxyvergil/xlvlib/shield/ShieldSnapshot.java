package com.xlxyvergil.xlvlib.shield;

/** Immutable server snapshot; regeneration describes the current scheduling phase. */
public record ShieldSnapshot(double current, double maximum, boolean depleted,
                             boolean gateActive, RegenPhase regeneration) {
    public enum RegenPhase { DISABLED, WAITING, REGENERATING, FULL }
}
