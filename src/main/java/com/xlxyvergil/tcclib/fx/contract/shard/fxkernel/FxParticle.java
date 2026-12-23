package com.xlxyvergil.tcclib.fx.contract.shard.fxkernel;

import com.xlxyvergil.tcclib.client.fx.api.FxColorSource;
import com.xlxyvergil.tcclib.client.fx.api.FxMotion;
import com.xlxyvergil.tcclib.client.fx.api.FxNoise;
import com.xlxyvergil.tcclib.client.fx.api.FxNumber;
import com.xlxyvergil.tcclib.client.fx.api.FxOrbital;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleBirth;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleEmitter;
import com.xlxyvergil.tcclib.client.fx.api.FxParticleOverLifetime;
import com.xlxyvergil.tcclib.client.fx.api.FxPhysics;
import com.xlxyvergil.tcclib.client.fx.api.FxQuat;
import com.xlxyvergil.tcclib.client.fx.api.FxSimulationSpace;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailLifetime;
import com.xlxyvergil.tcclib.client.fx.api.FxTrailSpec;
import com.xlxyvergil.tcclib.client.fx.api.FxTransform;
import com.xlxyvergil.tcclib.client.fx.api.FxVector;
import com.xlxyvergil.tcclib.fx.contract.shard.fxmath.FxMath;
import com.xlxyvergil.tcclib.fx.contract.shard.fxmath.FxStableRandom;

/**
 * One simulated particle owned by an FxEmitterRuntime. All random decisions use this particle's
 * derived FxStableRandom with module-slot salts cached once; birth-only values are sampled in the
 * constructor and stored. Pure Java, no MC/GL types.
 */
final class FxParticle {

    final long sequence;
    final FxEmitterRuntime owner;
    final FxParticleEmitter spec;
    final FxKernelProfile profile;
    final FxMath math;
    final FxStableRandom random;

    final int lifetime;
    final float startSpeed;
    final float initialSize;
    final float initialRed, initialGreen, initialBlue, initialAlpha;
    final float initialRotationX;
    int delay;
    final FxTransform initialTransform;
    final FxQuat modernSpawnRotation;

    float localX, localY, localZ;
    float prevLocalX, prevLocalY, prevLocalZ;
    float velX, velY, velZ;
    float sizeX, sizeY, sizeZ;
    float prevSizeX, prevSizeY, prevSizeZ;
    float rotX;
    float prevRotX;
    float r = 1f, g = 1f, b = 1f, a = 1f;
    float prevR = 1f, prevG = 1f, prevB = 1f, prevA = 1f;
    float age;
    float t;
    boolean removed;
    boolean discarded;
    FxRibbon ribbon;
    boolean ribbonAssigned;

    private float noiseSeedMem;
    private boolean noiseSeedReady;

    private FxParticle(FxEmitterRuntime owner, long sequence, FxTransform emitterWorldAtBirth, FxStableRandom random) {
        this.owner = owner;
        this.spec = owner.spec;
        this.profile = owner.profile;
        this.math = owner.math;
        this.random = random;
        this.sequence = sequence;
        this.initialTransform = emitterWorldAtBirth;
        this.modernSpawnRotation = !profile.isLegacy() && spec.space() == FxSimulationSpace.WORLD
                ? FxXform.pureRotation(emitterWorldAtBirth.rotation()) : FxQuat.IDENTITY;
        FxParticleBirth birth = spec.birth();
        float emitterT = owner.t;
        this.lifetime = birth.lifetimeTicks() instanceof FxNumber.Constant
                ? (int) math.evalNumber(birth.lifetimeTicks(), emitterT, 0f)
                : (int) eval(birth.lifetimeTicks(), emitterT, "birth-lifetime");
        this.delay = 0;
        this.startSpeed = eval(birth.speed(), emitterT, "birth-speed");
        this.initialSize = eval(birth.size(), emitterT, "birth-size");
        this.initialRotationX = birth.startRotation() * (float) (Math.PI * 2.0d / 360.0d);
        int argb = math.evalColor(birth.color(), emitterT, owner.instance.rootRandom, owner.emitterRandom, random);
        this.initialRed = ((argb >> 16) & 0xff) / 255f;
        this.initialGreen = ((argb >> 8) & 0xff) / 255f;
        this.initialBlue = (argb & 0xff) / 255f;
        this.initialAlpha = ((argb >>> 24) & 0xff) / 255f;
        // shape sampling (positionShape; directionShape equality is validated at registration)
        FxShapeMath.Sample s = FxShapeMath.sample(profile, birth.positionShape(), random, birth.spawnOffset());
        if (!profile.isLegacy() && spec.space() == FxSimulationSpace.WORLD) {
            // real 2.2.12 TileParticle.setup World branch: shape-local position/velocity are mapped once
            // through the emitter/host world transform at birth into stored world simulation coordinates
            float[] wp = FxXform.transformPosition(emitterWorldAtBirth, s.px, s.py, s.pz);
            float[] wv = FxXform.transformDirection(emitterWorldAtBirth, s.vx * startSpeed, s.vy * startSpeed, s.vz * startSpeed);
            this.localX = wp[0];
            this.localY = wp[1];
            this.localZ = wp[2];
            this.velX = wv[0];
            this.velY = wv[1];
            this.velZ = wv[2];
        } else {
            this.localX = s.px;
            this.localY = s.py;
            this.localZ = s.pz;
            this.velX = s.vx * startSpeed;
            this.velY = s.vy * startSpeed;
            this.velZ = s.vz * startSpeed;
        }
        this.sizeX = initialSize;
        this.sizeY = initialSize;
        this.sizeZ = initialSize;
        this.rotX = initialRotationX;
        this.r = initialRed;
        this.g = initialGreen;
        this.b = initialBlue;
        this.a = initialAlpha;
        if (profile.isLegacy()) {
            // legacy setup() performs one motion update at t=0 and snapshots the origin
            update();
        } else {
            // modern setup(): visuals at t=0 only, no motion - the first updateTick is the first step
            updateColor();
            updateSize();
            updateRotation();
            if (noiseSpec() != null) noisePosition(0f);
        }
        updateOrigin();
        // attached trail selection: one emitter-stream draw per born particle (ratio test)
        FxTrailSpec trail = spec.trail().orElse(null);
        if (trail != null) {
            ribbonAssigned = true;
            float roll = owner.emitterRandom.nextFloat();
            if (roll < trail.ratio()) {
                FxRibbon ribbonNew = new FxRibbon(owner, this, trail, owner.scene.runtime.nextRibbonSeq++);
                this.ribbon = ribbonNew;
                owner.scene.ribbons.add(ribbonNew);
                owner.ownedRibbons++;
            }
        }
    }

    static FxParticle birth(FxEmitterRuntime owner, FxTransform emitterWorldAtBirth) {
        long seq = owner.scene.runtime.nextParticleSeq++;
        FxStableRandom pr = owner.emitterRandom.derive(seq * 0x9E3779B97F4A7C15L + 17L);
        return new FxParticle(owner, seq, emitterWorldAtBirth, pr);
    }

    static long salt(String name) {
        long h = 0xcbf29ce484222325L;
        for (int i = 0; i < name.length(); i++) {
            h ^= name.charAt(i);
            h *= 0x100000001b3L;
        }
        return h;
    }

    /** Evaluates a raw number at particle time {@code tv}; random kinds use this particle's cached slot coefficient. */
    float eval(FxNumber n, float tv, String slot) {
        float u = 0f;
        if (n instanceof FxNumber.RandomRange || n instanceof FxNumber.RandomCurve) {
            u = random.decision(salt(slot));
        }
        return math.evalNumber(n, tv, u);
    }

    FxTransform spaceTransform() {
        if (profile.isLegacy()) {
            return spec.space() == FxSimulationSpace.WORLD ? initialTransform : owner.currentWorldTransform();
        }
        // modern stored simulation coordinates: World = world axes (identity), Local = live emitter frame
        return spec.space() == FxSimulationSpace.WORLD ? FxXform.IDENTITY : owner.currentWorldTransform();
    }

    private float noiseSeedGaussian() {
        if (!noiseSeedReady) {
            double u1 = random.nextDouble();
            double u2 = random.nextDouble();
            double g = Math.sqrt(-2.0d * Math.log(Math.max(u1, 1.0e-12d))) * Math.cos(2.0d * Math.PI * u2);
            noiseSeedMem = (float) g;
            noiseSeedReady = true;
        }
        return noiseSeedMem;
    }

    private FxNoise noiseSpec() {
        return spec.motion().noise().orElse(null);
    }

    private float noiseFrequency(FxNoise noise, float tv) {
        return eval(noise.frequency(), tv, "noise-frequency");
    }

    /** Local-space noise position offset at particle time parameter {@code tv} (already includes t + partial/lifetime). */
    float[] noisePosition(float tv) {
        FxNoise noise = noiseSpec();
        if (noise == null) return new float[]{0f, 0f, 0f};
        FxVector position = noise.position();
        float ox = eval(position.x(), tv, "noise-position");
        float oy = eval(position.y(), tv, "noise-position");
        float oz = eval(position.z(), tv, "noise-position");
        if (ox == 0f && oy == 0f && oz == 0f) return new float[]{0f, 0f, 0f};
        float seed = noiseSeedGaussian();
        float freq = noiseFrequency(noise, tv);
        return FxNoiseSampler.position(ox, oy, oz, noise, freq, seed,
                random.decision(salt("noise-position-x")), random.decision(salt("noise-position-y")),
                random.decision(salt("noise-position-z")), tv);
    }

    private float noiseSizeDelta(float tv) {
        FxNoise noise = noiseSpec();
        if (noise == null) return 0f;
        float scale = eval(noise.size(), tv, "noise-size");
        if (scale == 0f) return 0f;
        float seed = noiseSeedGaussian();
        float freq = noiseFrequency(noise, tv);
        return FxNoiseSampler.sizeDelta(scale, noise, freq, seed, random.decision(salt("noise-size-scale")), tv);
    }

    private float noiseRotationRad(float tv) {
        FxNoise noise = noiseSpec();
        if (noise == null) return 0f;
        float degree = eval(noise.rotation(), tv, "noise-rotation");
        if (degree == 0f) return 0f;
        float seed = noiseSeedGaussian();
        float freq = noiseFrequency(noise, tv);
        return FxNoiseSampler.rotationRadians(degree, noise, freq, seed, random.decision(salt("noise-rotation-degree")), tv);
    }

    private float[] floatsOfArgb(int argb) {
        return new float[]{((argb >> 16) & 0xff) / 255f, ((argb >> 8) & 0xff) / 255f, (argb & 0xff) / 255f, ((argb >>> 24) & 0xff) / 255f};
    }

    /** Modern 2.2.12 updateChanges(dt): position/velocity (dt-scaled), color, size, rotation at pre-updated t. */
    void updateModern(float dt) {
        updatePositionAndVelocityModern(dt);
        updateColor();
        updateSize();
        updateRotation();
        if (noiseSpec() != null) noisePosition(t);
    }

    private static double[] rotateDoubleZ(double x, double y, double z, double angle) {
        double c = Math.cos(angle), s = Math.sin(angle);
        return new double[]{x * c - y * s, x * s + y * c, z};
    }

    private static double[] rotateDoubleX(double x, double y, double z, double angle) {
        double c = Math.cos(angle), s = Math.sin(angle);
        return new double[]{x, y * c - z * s, y * s + z * c};
    }

    private static double[] rotateDoubleY(double x, double y, double z, double angle) {
        double c = Math.cos(angle), s = Math.sin(angle);
        return new double[]{x * c + z * s, y, -x * s + z * c};
    }

    /** Modern velocityOverLifetime addition (frame Local) in simulation-space velocity units, per real 2.2.12. */
    private float[] velocityAdditionModern(FxOrbital orbital, FxVector linear, float dt) {
        float ax = 0f, ay = 0f, az = 0f;
        if (linear != null) {
            ax += eval(linear.x(), t, "vol-linear-x") * 0.05f;
            ay += eval(linear.y(), t, "vol-linear-y") * 0.05f;
            az += eval(linear.z(), t, "vol-linear-z") * 0.05f;
        }
        FxVector ov = orbital.orbitalVelocity();
        float ox = eval(ov.x(), t, "vol-orb-x");
        float oy = eval(ov.y(), t, "vol-orb-y");
        float oz = eval(ov.z(), t, "vol-orb-z");
        if (ox != 0f || oy != 0f || oz != 0f) {
            FxVector cv = orbital.centerOffset();
            float cx = eval(cv.x(), t, "vol-offset-x");
            float cy = eval(cv.y(), t, "vol-offset-y");
            float cz = eval(cv.z(), t, "vol-offset-z");
            // framePosition(particle, Local): emitter-relative noise-free position in emitter/spawn axes
            double fx, fy, fz;
            if (spec.space() == FxSimulationSpace.LOCAL) {
                fx = localX; fy = localY; fz = localZ;
            } else {
                double rx = localX - initialTransform.translation().x();
                double ry = localY - initialTransform.translation().y();
                double rz = localZ - initialTransform.translation().z();
                FxQuat inv = new FxQuat(-modernSpawnRotation.x(), -modernSpawnRotation.y(), -modernSpawnRotation.z(), modernSpawnRotation.w());
                float[] rel = FxXform.rotate(inv, (float) rx, (float) ry, (float) rz);
                fx = rel[0]; fy = rel[1]; fz = rel[2];
            }
            double tx = fx - cx, ty = fy - cy, tz = fz - cz;
            double stepSec = 0.05d * dt;
            if (dt > 1.0e-6f) {
                double rx = tx, ry = ty, rz = tz;
                if (oz != 0f) { double[] r = rotateDoubleZ(rx, ry, rz, oz * stepSec); rx = r[0]; ry = r[1]; rz = r[2]; }
                if (ox != 0f) { double[] r = rotateDoubleX(rx, ry, rz, ox * stepSec); rx = r[0]; ry = r[1]; rz = r[2]; }
                if (oy != 0f) { double[] r = rotateDoubleY(rx, ry, rz, oy * stepSec); rx = r[0]; ry = r[1]; rz = r[2]; }
                ax += (float) ((rx - tx) / dt);
                ay += (float) ((ry - ty) / dt);
                az += (float) ((rz - tz) / dt);
            } else {
                ax += (float) ((oy * tz - oz * ty) * 0.05d);
                ay += (float) ((oz * tx - ox * tz) * 0.05d);
                az += (float) ((ox * ty - oy * tx) * 0.05d);
            }
        }
        if (spec.space() == FxSimulationSpace.WORLD) {
            return FxXform.rotate(modernSpawnRotation, ax, ay, az);
        }
        return new float[]{ax, ay, az};
    }

    /** Modern 2.2.12 moveAndApplyForces(dt): move with stored+velocityOverLifetime, then integrate forces. */
    private void updatePositionAndVelocityModern(float dt) {
        FxMotion motion = spec.motion();
        FxOrbital orbital = motion.orbital().orElse(null);
        boolean volEnabled = orbital != null;
        float[] add = volEnabled ? velocityAdditionModern(orbital, motion.velocityOverLifetimeLinear(), dt) : new float[]{0f, 0f, 0f};
        FxTransform st = spaceTransform();
        float[] real = FxXform.transformDirection(st, velX + add[0], velY + add[1], velZ + add[2]);
        if (volEnabled) {
            float mul = eval(orbital.speedModifier(), t, "vol-speed");
            real[0] *= mul;
            real[1] *= mul;
            real[2] *= mul;
        }
        float mvx = real[0] * dt, mvy = real[1] * dt, mvz = real[2] * dt;
        float[] ml = FxXform.inverseTransformDirection(st, mvx, mvy, mvz);
        if (mvx != 0f || mvy != 0f || mvz != 0f) {
            localX += ml[0];
            localY += ml[1];
            localZ += ml[2];
        }
        boolean hasForce = motion.forceOverLifetime().isPresent();
        if (hasForce) {
            float[] fv = forceVector(math, random, motion.forceOverLifetime().get(), t);
            float factor = 0.05f * dt;
            float dvx = fv[0] * factor, dvy = fv[1] * factor, dvz = fv[2] * factor;
            float[] applied;
            if (motion.forceSpace() == FxSimulationSpace.LOCAL) {
                applied = FxXform.rotate(modernSpawnRotation, dvx, dvy, dvz);
            } else if (spec.space() == FxSimulationSpace.WORLD) {
                applied = new float[]{dvx, dvy, dvz};
            } else {
                applied = FxXform.inverseTransformDirection(owner.currentWorldTransform(), dvx, dvy, dvz);
            }
            velX += applied[0];
            velY += applied[1];
            velZ += applied[2];
        }
        FxPhysics physics = motion.physics().orElse(null);
        if (physics != null && physics.enabled()) {
            float gravity = eval(physics.gravity(), t, "gravity");
            if (gravity != 0f) {
                float[] gv = FxXform.inverseTransformDirection(st, 0f, -gravity * 0.04f * dt, 0f);
                velX += gv[0];
                velY += gv[1];
                velZ += gv[2];
            }
            float friction = (float) Math.pow(eval(physics.friction(), t, "friction"), dt);
            velX *= friction;
            velY *= friction;
            velZ *= friction;
        }
    }

    /** Reference TileParticle.updateChanges order: position/velocity, color, size, rotation. */
    void update() {
        updatePositionAndVelocity();
        updateColor();
        updateSize();
        updateRotation();
        // warm the continuous-noise caches at this tick so later read-only frame capture with a
        // partial tick never performs a fresh random draw (the positional offset is only consulted
        // by orbital motion otherwise)
        if (noiseSpec() != null) noisePosition(t);
    }

    private static float[] rotateAxis(float vx, float vy, float vz, int axis, float angle) {
        float c = (float) Math.cos(angle);
        float s = (float) Math.sin(angle);
        switch (axis) {
            case 0:
                return new float[]{vx, vy * c - vz * s, vy * s + vz * c};
            case 1:
                return new float[]{vx * c + vz * s, vy, -vx * s + vz * c};
            default:
                return new float[]{vx * c - vy * s, vx * s + vy * c, vz};
        }
    }

    private void updatePositionAndVelocity() {
        FxMotion motion = spec.motion();
        FxOrbital orbital = motion.orbital().orElse(null);
        boolean volEnabled = orbital != null;
        boolean modern = !profile.isLegacy();
        float ax = 0f, ay = 0f, az = 0f;
        if (volEnabled) {
            float[] npos = noisePosition(t);
            float[] add = velocityAddition(math, orbital, motion.velocityOverLifetimeLinear(), t,
                    localX + npos[0], localY + npos[1], localZ + npos[2], random);
            ax = add[0];
            ay = add[1];
            az = add[2];
        }
        boolean hasForce = motion.forceOverLifetime().isPresent();
        float fx = 0f, fy = 0f, fz = 0f;
        if (hasForce) {
            // real getForce(): authored vector evaluated at t, scaled by 0.05 (both versions)
            float[] fv = forceVector(math, random, motion.forceOverLifetime().get(), t);
            fx = fv[0];
            fy = fv[1];
            fz = fv[2];
        }
        boolean legacyForceLocal = !modern && hasForce && motion.forceSpace() == FxSimulationSpace.LOCAL;
        float ivx = velX + ax + (legacyForceLocal ? fx : 0f);
        float ivy = velY + ay + (legacyForceLocal ? fy : 0f);
        float ivz = velZ + az + (legacyForceLocal ? fz : 0f);
        FxTransform st = spaceTransform();
        float[] real = FxXform.transformDirection(st, ivx, ivy, ivz);
        if (!modern && hasForce && motion.forceSpace() == FxSimulationSpace.WORLD) {
            real[0] += fx;
            real[1] += fy;
            real[2] += fz;
        }
        if (volEnabled) {
            float mul = eval(orbital.speedModifier(), t, "vol-speed");
            real[0] *= mul;
            real[1] *= mul;
            real[2] *= mul;
        }
        float[] ml = FxXform.inverseTransformDirection(st, real[0], real[1], real[2]);
        if (real[0] != 0f || real[1] != 0f || real[2] != 0f) {
            localX += ml[0];
            localY += ml[1];
            localZ += ml[2];
        }
        if (modern && hasForce) {
            // Photon 2.x Acceleration (the default and only FxForceMode): move first with the stored
            // velocity, then persist dv = getForce() * (0.05 * dt) into the stored simulation velocity.
            // Local force is rotated by the frozen spawn frame (pure emitter rotation at birth);
            // World force is absolute for World particle space, or mapped through the live world->sim
            // transform inverse for Local particle space.
            float dvx = fx * 0.05f;
            float dvy = fy * 0.05f;
            float dvz = fz * 0.05f;
            float[] applied;
            if (motion.forceSpace() == FxSimulationSpace.LOCAL) {
                applied = FxXform.rotate(modernSpawnRotation, dvx, dvy, dvz);
            } else if (spec.space() == FxSimulationSpace.WORLD) {
                applied = new float[]{dvx, dvy, dvz};
            } else {
                applied = FxXform.inverseTransformDirection(owner.currentWorldTransform(), dvx, dvy, dvz);
            }
            velX += applied[0];
            velY += applied[1];
            velZ += applied[2];
        }
        FxPhysics physics = motion.physics().orElse(null);
        if (physics != null && physics.enabled()) {
            float gravity = eval(physics.gravity(), t, "gravity");
            if (gravity != 0f) {
                float[] gv = FxXform.inverseTransformDirection(st, 0f, -gravity * 0.04f, 0f);
                velX += gv[0];
                velY += gv[1];
                velZ += gv[2];
            }
            float friction = eval(physics.friction(), t, "friction");
            velX *= friction;
            velY *= friction;
            velZ *= friction;
        }
    }

    /** Pure orbital/linear velocity addition used by updatePositionAndVelocity; exposed package-private for fixture comparison. */
    static float[] velocityAddition(FxMath math, FxOrbital orbital, FxVector linear, float t,
                                    float px, float py, float pz, FxStableRandom rnd) {
        float ax = 0f, ay = 0f, az = 0f;
        if (linear != null) {
            ax += evalStatic(math, rnd, linear.x(), t, "vol-linear-x") * 0.05f;
            ay += evalStatic(math, rnd, linear.y(), t, "vol-linear-y") * 0.05f;
            az += evalStatic(math, rnd, linear.z(), t, "vol-linear-z") * 0.05f;
        }
        if (orbital == null) return new float[]{ax, ay, az};
        FxVector ov = orbital.orbitalVelocity();
        float ox = evalStatic(math, rnd, ov.x(), t, "vol-orb-x");
        float oy = evalStatic(math, rnd, ov.y(), t, "vol-orb-y");
        float oz = evalStatic(math, rnd, ov.z(), t, "vol-orb-z");
        if (ox != 0f || oy != 0f || oz != 0f) {
            FxVector cv = orbital.centerOffset();
            float cx = evalStatic(math, rnd, cv.x(), t, "vol-offset-x");
            float cy = evalStatic(math, rnd, cv.y(), t, "vol-offset-y");
            float cz = evalStatic(math, rnd, cv.z(), t, "vol-offset-z");
            float tx = px - cx;
            float ty = py - cy;
            float tz = pz - cz;
            if (ox != 0f) {
                float[] rv = rotateAxis(0f, ty, tz, 0, ox * 0.05f);
                ax += rv[0];
                ay += rv[1] - ty;
                az += rv[2] - tz;
            }
            if (oy != 0f) {
                float[] rv = rotateAxis(tx, 0f, tz, 1, oy * 0.05f);
                ax += rv[0] - tx;
                ay += rv[1];
                az += rv[2] - tz;
            }
            if (oz != 0f) {
                float[] rv = rotateAxis(tx, ty, 0f, 2, oz * 0.05f);
                ax += rv[0] - tx;
                ay += rv[1] - ty;
                az += rv[2];
            }
        }
        return new float[]{ax, ay, az};
    }

    static float evalStatic(FxMath math, FxStableRandom rnd, FxNumber n, float tv, String slot) {
        float u = 0f;
        if (n instanceof FxNumber.RandomRange || n instanceof FxNumber.RandomCurve) u = rnd.decision(salt(slot));
        return math.evalNumber(n, tv, u);
    }

    /** Additive scaled force vector (raw authored vector * 0.05 tick factor). */
    static float[] forceVector(FxMath math, FxStableRandom rnd, FxVector force, float t) {
        return new float[]{
                evalStatic(math, rnd, force.x(), t, "force-x") * 0.05f,
                evalStatic(math, rnd, force.y(), t, "force-y") * 0.05f,
                evalStatic(math, rnd, force.z(), t, "force-z") * 0.05f
        };
    }

    private void updateColor() {
        FxParticleOverLifetime over = spec.overLifetime();
        FxColorSource src = over.color();
        int argb = math.evalColor(src, t, owner.instance.rootRandom, owner.emitterRandom, random);
        float[] c = floatsOfArgb(argb);
        r = initialRed * c[0];
        g = initialGreen * c[1];
        b = initialBlue * c[2];
        a = initialAlpha * c[3];
    }

    private void updateSize() {
        FxParticleOverLifetime over = spec.overLifetime();
        float noiseSize = noiseSizeDelta(t);
        float mul = eval(over.size(), t, "sol");
        float base = initialSize + noiseSize;
        float s = base * mul;
        sizeX = s;
        sizeY = s;
        sizeZ = s;
    }

    private void updateRotation() {
        FxParticleOverLifetime over = spec.overLifetime();
        float delta = eval(over.rotationDelta(), t, "rol") * (float) (Math.PI * 2.0d / 360.0d);
        rotX = initialRotationX + delta + noiseRotationRad(t);
    }

    void updateOrigin() {
        prevLocalX = localX;
        prevLocalY = localY;
        prevLocalZ = localZ;
        prevSizeX = sizeX;
        prevSizeY = sizeY;
        prevSizeZ = sizeZ;
        prevRotX = rotX;
        prevR = r;
        prevG = g;
        prevB = b;
        prevA = a;
    }

    private void moveOriginBack() {
        // before ticking, snapshot the current state as the previous state
        prevLocalX = localX;
        prevLocalY = localY;
        prevLocalZ = localZ;
        prevSizeX = sizeX;
        prevSizeY = sizeY;
        prevSizeZ = sizeZ;
        prevRotX = rotX;
        prevR = r;
        prevG = g;
        prevB = b;
        prevA = a;
    }

    /** Legacy 1.20.1 TileParticle.tick (unchanged legacy semantics; do not use for modern particles). */
    void tick() {
        if (delay > 0) {
            delay--;
            return;
        }
        moveOriginBack();
        if (age++ >= lifetime && lifetime > 0) {
            removed = true;
        }
        update();
        if (lifetime > 0) {
            t = age / (float) lifetime;
        }
    }

    /** Modern 2.2.12 TileParticle.updateTick(dt): age/t updated before motion; death tick has no motion. */
    void tickModern(float dt) {
        if (delay > 0f) {
            delay--;
            return;
        }
        moveOriginBack();
        if (lifetime > 0 && age >= lifetime) {
            age += dt;
            t = 1f;
            if (noiseSpec() != null) noisePosition(t);
            updateColor();
            updateSize();
            updateRotation();
            removed = true;
            return;
        }
        age += dt;
        if (lifetime > 0) {
            t = Math.min(age / (float) lifetime, 1f);
        }
        updateModern(dt);
    }

    float maxSize() {
        return Math.max(sizeX, Math.max(sizeY, sizeZ));
    }

    /** Current displayed world position at partial tick (does not mutate simulation state). */
    float[] worldPosition(float partialTick) {
        FxTransform st = spaceTransform();
        float[] loc;
        if (removed) {
            loc = new float[]{localX, localY, localZ};
        } else {
            float lx = prevLocalX + (localX - prevLocalX) * partialTick;
            float ly = prevLocalY + (localY - prevLocalY) * partialTick;
            float lz = prevLocalZ + (localZ - prevLocalZ) * partialTick;
            float tt = lifetime > 0 ? t + partialTick / (float) lifetime : 0f;
            float[] n = noisePosition(tt);
            loc = new float[]{lx + n[0], ly + n[1], lz + n[2]};
        }
        return FxXform.transformPosition(st, loc[0], loc[1], loc[2]);
    }

    /** World position sampled by the ribbon head / particle tick (noise offset included, no partial). */
    float[] worldPositionNow() {
        FxTransform st = spaceTransform();
        float[] n = removed ? new float[]{0f, 0f, 0f} : noisePosition(t);
        float[] loc = new float[]{localX + n[0], localY + n[1], localZ + n[2]};
        return FxXform.transformPosition(st, loc[0], loc[1], loc[2]);
    }

    /** World position of the previous simulated sample (for FxParticleView.previousPosition). */
    float[] previousWorldPosition() {
        FxTransform st = spaceTransform();
        float prevT = lifetime > 0 ? (age - 1) / (float) lifetime : 0f;
        float[] n = noiseSpec() != null ? noisePosition(prevT) : new float[]{0f, 0f, 0f};
        return FxXform.transformPosition(st, prevLocalX + n[0], prevLocalY + n[1], prevLocalZ + n[2]);
    }
}
