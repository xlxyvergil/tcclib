package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Force module mode observed on the 1.21 runtime 2 definition resources. The 1.20 representative has
 * no mode field (carried as Optional.empty() in FxMotion); the numeric force semantics still come
 * from the active runtime profile and are not implied by this name.
 */
public enum FxForceMode {
    ACCELERATION
}
