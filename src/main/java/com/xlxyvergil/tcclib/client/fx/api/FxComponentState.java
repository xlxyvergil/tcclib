package com.xlxyvergil.tcclib.client.fx.api;

/** Observable component lifecycle, used by facades and tests to distinguish emission from residue. */
public enum FxComponentState {
    /** Emission is enabled (subject to definition enabled flag, delays and windows). */
    ACTIVE,
    /** Emission stopped normally; residual particles/ribbons may still be fading. */
    RESIDUAL,
    /** No particle, ribbon or emission state remains for the component. */
    STOPPED
}
