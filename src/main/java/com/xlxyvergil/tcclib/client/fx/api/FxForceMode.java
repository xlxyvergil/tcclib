package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Force module mode observed on the 1.21 Photon 2 candidate resources. The 1.20 representative has
 * no mode field (carried as Optional.empty() in FxMotion); the numeric force semantics still come
 * from the actual jar oracle and are not implied by this name.
 */
public enum FxForceMode {
    ACCELERATION
}
