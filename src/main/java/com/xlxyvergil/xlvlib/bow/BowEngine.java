package com.xlxyvergil.xlvlib.bow;

import com.xlxyvergil.xlvlib.effect.TriggeredEffects;
import com.xlxyvergil.xlvlib.fusion.FusionData;
import com.xlxyvergil.xlvlib.weapon.WeaponModNbt;
import com.xlxyvergil.xlvlib.weapon.WeaponMods;
import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMod;
import java.util.Objects;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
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
    private static final Set<String> HIT_TRIGGER_TYPES = ConcurrentHashMap.newKeySet();
    private static final Set<String> HEADSHOT_TRIGGER_TYPES = ConcurrentHashMap.newKeySet();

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

    /**
     * Marks an already registered {@link TriggeredEffects} type as fired by the bow/crossbow engine on
     * every successful server-side arrow hit (a headshot is also a hit). Content mods register their
     * own exclusive type via {@link TriggeredEffects#registerType(String, net.minecraft.network.chat.Component)}
     * and assign it to exactly one bow trigger category by calling this or
     * {@link #registerHeadshotTriggerType(String)} during mod construction; the engine stays card- and
     * effect-agnostic.
     */
    public static void registerHitTriggerType(String typeId) {
        if (!TriggeredEffects.isRegisteredType(typeId)) {
            throw new IllegalArgumentException("trigger type is not registered: " + typeId);
        }
        if (HEADSHOT_TRIGGER_TYPES.contains(typeId)) {
            throw new IllegalStateException("trigger type already registered for bow headshot: " + typeId);
        }
        HIT_TRIGGER_TYPES.add(typeId);
    }

    /**
     * Marks an already registered {@link TriggeredEffects} type as fired by the bow/crossbow engine on a
     * successful server-side arrow headshot only. See {@link #registerHitTriggerType(String)} for the
     * every-hit category; a type belongs to one category. The engine stays card- and effect-agnostic.
     */
    public static void registerHeadshotTriggerType(String typeId) {
        if (!TriggeredEffects.isRegisteredType(typeId)) {
            throw new IllegalArgumentException("trigger type is not registered: " + typeId);
        }
        if (HIT_TRIGGER_TYPES.contains(typeId)) {
            throw new IllegalStateException("trigger type already registered for bow hit: " + typeId);
        }
        HEADSHOT_TRIGGER_TYPES.add(typeId);
    }

    /**
     * Resolves the firing weapon's installed cards at shot time into final amplifier/duration specs for
     * every registered bow hit/headshot trigger type. The firing weapon stack is only read here; the
     * result is persisted in the arrow snapshot, so later weapon/card changes cannot alter an in-flight
     * arrow. The engine itself only dispatches the generic hit/headshot events; content mods own the
     * type ids and effect values.
     */
    private static List<BowContracts.TriggeredEffect> resolveTriggeredEffects(ItemStack firingWeapon) {
        if (firingWeapon == null || firingWeapon.isEmpty()
                || (HIT_TRIGGER_TYPES.isEmpty() && HEADSHOT_TRIGGER_TYPES.isEmpty())) return List.of();
        List<BowContracts.TriggeredEffect> effects = new ArrayList<>();
        for (InstalledWeaponMod installed : WeaponMods.readInstalled(firingWeapon)) {
            ItemStack card = installed.stack();
            ResourceLocation variantId = WeaponModNbt.readVariantId(card);
            if (variantId == null) continue;
            int rank = FusionData.from(card).level();
            for (TriggeredEffects.Definition definition : TriggeredEffects.resolve(variantId).definitions()) {
                boolean headshotOnly;
                if (HEADSHOT_TRIGGER_TYPES.contains(definition.typeId())) headshotOnly = true;
                else if (HIT_TRIGGER_TYPES.contains(definition.typeId())) headshotOnly = false;
                else continue;
                effects.add(new BowContracts.TriggeredEffect(definition.effectId(),
                        TriggeredEffects.displayLevel(definition, rank) - 1, TriggeredEffects.durationTicks(definition),
                        headshotOnly));
            }
        }
        return effects.isEmpty() ? List.of() : List.copyOf(effects);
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
                s.extras(), resolveTriggeredEffects(firingWeapon)));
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
