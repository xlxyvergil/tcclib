package com.xlxyvergil.tcclib.client.fx.api;

import java.util.Objects;

/**
 * Identity of an effect host: its world incarnation, host kind (workbench/altar) and block position.
 * Multiple hosts in the same world own independent instances; definitions carry no mutable state.
 */
public record FxHostKey(FxWorldId world, String hostKind, long blockX, long blockY, long blockZ) {

    public FxHostKey {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(hostKind, "hostKind");
        if (hostKind.isBlank()) throw new IllegalArgumentException("hostKind must not be blank");
    }
}
