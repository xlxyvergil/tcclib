package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Health of the graphics backend. Any non-READY state must be logged and surfaced through client
 * diagnostics; effects requiring the failed facility are reported unavailable rather than rendered
 * through an approximate fake-bloom/fullbright fallback.
 */
public enum FxBackendState {
    READY,
    UNSUPPORTED_ENVIRONMENT,
    SHADER_ERROR,
    TARGET_INCOMPLETE,
    CLOSED
}
