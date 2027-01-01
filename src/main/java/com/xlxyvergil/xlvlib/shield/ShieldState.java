package com.xlxyvergil.xlvlib.shield;

/** Per-entity server-thread state. Tick deadlines are in the owning level's game-time domain. */
final class ShieldState {
    double current;
    double peak;
    boolean depleted;
    boolean hasLastHit;
    long lastHitTick;
    long gateEndTick;
    boolean gateEndPending;
}
