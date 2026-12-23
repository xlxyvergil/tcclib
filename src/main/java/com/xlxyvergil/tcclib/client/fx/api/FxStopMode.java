package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Normal stopping and hard cleanup are distinct. RESIDUAL_FADE stops emission/restarts but keeps
 * already-born particles and allowed residual ribbons alive until their natural end; HARD_DISCARD
 * removes particles, histories and instance GPU references immediately for demolition/unload.
 */
public enum FxStopMode {
    RESIDUAL_FADE,
    HARD_DISCARD
}
