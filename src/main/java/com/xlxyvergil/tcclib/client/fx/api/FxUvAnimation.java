package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Scroll/tiling inputs for a beam texture. offsetU/offsetV are raw numeric functions of beam time;
 * this is also where a UV offset authored under a rate-like field is carried, because names such as
 * emitRate do not change its measured UV meaning. Tiling is kept separate.
 */
public record FxUvAnimation(FxNumber offsetU, FxNumber offsetV, FxVec2 tiling) {

    public FxUvAnimation {
        Objects.requireNonNull(offsetU, "offsetU");
        Objects.requireNonNull(offsetV, "offsetV");
        Objects.requireNonNull(tiling, "tiling");
    }
}
