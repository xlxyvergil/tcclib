package com.xlxyvergil.tcclib.client.fx.api;

/**
 * Deterministic random stream port. Each effect instance, emitter and particle owns an isolated
 * stream derived by the kernel; birth-only quantities are sampled once and stored with the particle.
 * No particular generator algorithm or seeding formula is frozen in this API.
 */
public interface FxRandomSource {

    int nextInt(int bound);

    long nextLong();

    float nextFloat();

    double nextDouble();
}
