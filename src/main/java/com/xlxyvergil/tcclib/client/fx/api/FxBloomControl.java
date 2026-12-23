package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Bloom control model of a version. PER_EMITTER represents the 1.x per-emitter/trail switch+tint;
 * GLOBAL_POST represents the 2.x global post-process, where per-layer switches are not assumed
 * equivalent. The two models are selected independently per version after oracle verification.
 */
public enum FxBloomControl {
    PER_EMITTER,
    GLOBAL_POST
}
