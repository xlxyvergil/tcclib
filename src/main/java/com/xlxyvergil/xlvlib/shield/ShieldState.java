package com.xlxyvergil.xlvlib.shield;

/** Per-entity server-thread state. Tick deadlines are in the owning level's game-time domain. */
final class ShieldState {
    double current;
    boolean depleted;
    boolean gateReady;
    boolean hasLastHit;
    long lastHitTick;
    boolean hasLastEmpty;
    long lastEmptyTick;
    long gateEndTick;
    boolean gateEndPending;
}
