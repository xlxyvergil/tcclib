package com.xlxyvergil.xlvlib.bow;

import java.util.Objects;
import java.util.ArrayDeque;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import com.xlxyvergil.xlvlib.attribute.LibAttributes;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.core.Holder;
import com.xlxyvergil.xlvlib.mixin.ArrowPierceAccessor;

/** Neutral provider and hit-callback registry. Invocation must occur on the game thread. */
public final class BowEngine {
    private static final CopyOnWriteArrayList<BowContracts.SnapshotProvider<ItemStack>> PROVIDERS = new CopyOnWriteArrayList<>();
    private static final CopyOnWriteArrayList<BowContracts.HitCallback> HIT_CALLBACKS = new CopyOnWriteArrayList<>();
    private static final CopyOnWriteArrayList<BowContracts.CritCallback> CRIT_CALLBACKS = new CopyOnWriteArrayList<>();
    private static final CopyOnWriteArrayList<BowContracts.DamageModifier> DAMAGE_MODIFIERS = new CopyOnWriteArrayList<>();

    private static final ThreadLocal<ArrayDeque<ShotScope>> SHOTS = ThreadLocal.withInitial(ArrayDeque::new);

    private BowEngine() { }

    /** One independent scope per firing action, including nested and same-tick shots. */
    public static final class ShotScope implements AutoCloseable {
        private final LivingEntity shooter;
        private final BowContracts.Snapshot snapshot;
        private boolean closed;
        private boolean extrasAttempted;
        private ShotScope(ItemStack weapon, LivingEntity shooter) {
            this.shooter = shooter;
            this.snapshot = resolve(weapon, shooter);
        }
        @Override public void close() {
            if (closed) throw new IllegalStateException("shot scope already closed");
            ArrayDeque<ShotScope> stack = SHOTS.get();
            if (stack.peek() != this) throw new IllegalStateException("shot scope out of order");
            stack.pop();
            closed = true;
            if (stack.isEmpty()) SHOTS.remove();
        }
    }

    public static ShotScope beginShot(ItemStack weapon, LivingEntity shooter) {
        ShotScope scope = new ShotScope(weapon, shooter);
        SHOTS.get().push(scope);
        return scope;
    }

    /** Called at the vanilla server-side spawn site, before the projectile enters the world. */
    public static void prepareProjectile(Entity entity) {
        ArrayDeque<ShotScope> stack = SHOTS.get();
        ShotScope scope = stack.peek();
        if (scope == null) { SHOTS.remove(); return; }
        if (!(entity instanceof AbstractArrow arrow) || arrow.getOwner() != scope.shooter || scope.snapshot == null) return;
        BowContracts.Snapshot s = scope.snapshot;
        ((BowSnapshotHolder) arrow).xlvlib$setBowSnapshot(s);
        arrow.setDeltaMovement(arrow.getDeltaMovement().scale(Math.max(0.0, 1.0 + s.projectileSpeedBonus())));
        ((ArrowPierceAccessor) arrow).xlvlib$setPierceLevel((byte) BowMath.pierceLevel(arrow.getPierceLevel(), s.penetration()));
    }

    /** Duplicate only the first successfully spawned arrow in this firing action. */
    public static void spawnExtras(Level level, Entity entity) {
        if (level.isClientSide) return;
        ArrayDeque<ShotScope> stack = SHOTS.get();
        ShotScope scope = stack.peek();
        if (scope == null) { SHOTS.remove(); return; }
        if (scope.extrasAttempted || scope.snapshot == null || !(entity instanceof AbstractArrow arrow)
                || arrow.getOwner() != scope.shooter) return;
        scope.extrasAttempted = true;
        if (!(scope.snapshot.extraArrows() > 0.0)) return;
        int count = Math.min(16, BowMath.extraArrows(scope.snapshot.extraArrows(), level.random.nextDouble()));
        if (count == 0) return;
        CompoundTag saved = arrow.saveWithoutId(new CompoundTag());
        for (int i = 0; i < count; i++) {
            Entity copy = arrow.getType().create(level);
            if (!(copy instanceof AbstractArrow extra)) continue;
            extra.load(saved.copy());
            extra.setUUID(UUID.randomUUID());
            extra.setOwner(scope.shooter);
            // Alternate symmetric yaw offsets while retaining exact speed magnitude.
            double angle = Math.toRadians(((i & 1) == 0 ? -1 : 1) * (3.0 + (i / 2) * 3.0));
            net.minecraft.world.phys.Vec3 motion = extra.getDeltaMovement();
            extra.setDeltaMovement(motion.x * Math.cos(angle) - motion.z * Math.sin(angle),
                    motion.y, motion.x * Math.sin(angle) + motion.z * Math.cos(angle));
            extra.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
            ((BowSnapshotHolder) extra).xlvlib$setBowSnapshot(scope.snapshot);
            level.addFreshEntity(extra);
        }
    }

    public static void addProvider(BowContracts.SnapshotProvider<ItemStack> provider) {
        PROVIDERS.addIfAbsent(Objects.requireNonNull(provider));
    }

    public static void addHitCallback(BowContracts.HitCallback callback) {
        HIT_CALLBACKS.addIfAbsent(Objects.requireNonNull(callback));
    }

    public static void addCritCallback(BowContracts.CritCallback callback) {
        CRIT_CALLBACKS.addIfAbsent(Objects.requireNonNull(callback));
    }

    public static void addDamageModifier(BowContracts.DamageModifier modifier) {
        DAMAGE_MODIFIERS.addIfAbsent(Objects.requireNonNull(modifier));
    }

    private static double attribute(LivingEntity shooter, Holder<Attribute> attribute, double fallback) {
        return shooter != null && shooter.getAttribute(attribute) != null ? shooter.getAttributeValue(attribute) : fallback;
    }

    /** First non-null provider wins; synced attributes are snapshotted once per shot. */
    public static BowContracts.Snapshot resolve(ItemStack firingWeapon, LivingEntity shooter) {
        if (firingWeapon == null || shooter == null) return null;
        BowContracts.Snapshot s = null;
        for (BowContracts.SnapshotProvider<ItemStack> provider : PROVIDERS) {
            BowContracts.Snapshot candidate = BowSnapshotData.sanitize(provider.resolve(firingWeapon, shooter.getUUID()));
            if (candidate != null && shooter.getUUID().equals(candidate.shooter())) { s = candidate; break; }
        }
        if (s == null) s = new BowContracts.Snapshot(shooter.getUUID(), 0, 0, 0, 0, 0, 0, java.util.Map.of());
        return BowSnapshotData.sanitize(new BowContracts.Snapshot(s.shooter(), s.damageBonus(),
                s.projectileSpeedBonus() + attribute(shooter, LibAttributes.BOW_PROJECTILE_SPEED, 1) - 1,
                s.drawSpeedBonus() + attribute(shooter, LibAttributes.BOW_DRAW_SPEED, 1) - 1,
                s.extraArrows(), s.penetration() + attribute(shooter, LibAttributes.BOW_PIERCE, 0),
                s.headshotBonus() + attribute(shooter, LibAttributes.BOW_HEADSHOT_DAMAGE, 0),
                s.extras()));
    }

    public static double drawSpeed(ItemStack weapon, LivingEntity shooter) {
        BowContracts.Snapshot snapshot = resolve(weapon, shooter);
        return snapshot == null ? 1.0 : Math.max(0.05, 1.0 + snapshot.drawSpeedBonus());
    }

    public static int scaledBowTicks(int ticks, ItemStack weapon, LivingEntity shooter) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0, Math.floor(ticks * drawSpeed(weapon, shooter))));
    }

    public static int crossbowChargeTicks(ItemStack weapon, LivingEntity shooter) {
        return net.minecraft.world.item.CrossbowItem.getChargeDuration(weapon, shooter);
    }

    public static void notifyHit(BowContracts.Snapshot snapshot, BowContracts.Hit hit, LivingEntity shooter) {
        if (snapshot == null || hit == null) return;
        for (BowContracts.HitCallback callback : HIT_CALLBACKS) callback.onHit(snapshot, hit, shooter);
    }

    public static double applyDamageModifiers(BowContracts.Snapshot snapshot, BowContracts.Hit hit,
                                              AbstractArrow arrow, LivingEntity shooter, Entity target, double factor) {
        if (snapshot == null || hit == null) return factor;
        double current = factor;
        for (BowContracts.DamageModifier modifier : DAMAGE_MODIFIERS) {
            double next = modifier.apply(snapshot, hit, arrow, shooter, target, current);
            if (Double.isFinite(next)) current = next;
        }
        return current;
    }

    public static double modifyCritChance(BowContracts.Snapshot snapshot, BowContracts.Hit hit, double baseChance, double currentChance) {
        if (snapshot == null || hit == null) return currentChance;
        double current = currentChance;
        for (BowContracts.CritCallback callback : CRIT_CALLBACKS) {
            double next = callback.chance(snapshot, hit, baseChance, current);
            if (Double.isFinite(next)) current = next;
        }
        return current;
    }
}
