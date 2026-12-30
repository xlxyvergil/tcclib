package com.xlxyvergil.xlvlib.bow;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import com.xlxyvergil.fusedcritcore.event.CritParametersEvent;
import com.xlxyvergil.xlvlib.effect.TriggeredEffects;
import com.xlxyvergil.xlvlib.mixin.ArrowPierceAccessor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Event-driven bow/crossbow shot pipeline (server side): the shot snapshot is resolved from the
 * firing weapon when the arrow joins the level, persisted on the arrow's own persistent data, and
 * read back by UUID while the arrow impacts and damages its target. Arrow position/motion at
 * impact are used to reconstruct the real entry point, so headshot detection does not depend on
 * vanilla's lossy hit result; the entry point is then classified by {@link HeadshotRules}.
 */
@EventBusSubscriber(modid = "xlvlib")
public final class BowImpact {
    private static final String SNAPSHOT_KEY = "xlvlib_bow_snapshot";
    private static final String SOURCES_KEY = "xlvlib_bow_trigger_sources";

    private record PendingHit(AbstractArrow arrow, Entity target, Entity root, BowContracts.Snapshot snapshot,
                              BowContracts.Hit hit, long gameTime) { }

    /** Server-thread collision state for the projectile that just impacted; consumed by the damage events. */
    private static final Map<UUID, PendingHit> PENDING = new HashMap<>();
    /** Per-shooter, per-tick guard so multi-arrow shots spawn the extra-arrow card effect only once. */
    private static final Map<UUID, Long> LAST_EXTRA_TICK = new HashMap<>();

    private BowImpact() { }

    // ------------------------------------------------------------------ fired / joined

    @SubscribeEvent
    public static void onArrowJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk()) return;
        Level level = event.getLevel();
        if (level.isClientSide) return;
        if (!(event.getEntity() instanceof AbstractArrow arrow)) return;
        if (!(arrow.getOwner() instanceof LivingEntity shooter)) return;
        CompoundTag data = arrow.getPersistentData();
        if (data.contains(SNAPSHOT_KEY, Tag.TAG_COMPOUND)) return; // our own duplicate arrow
        ItemStack weapon = firingWeapon(shooter);
        if (weapon.isEmpty()) return;
        BowContracts.Snapshot snapshot = BowEngine.resolve(weapon, shooter);
        if (snapshot == null) return;
        arrow.getPersistentData().put(SOURCES_KEY, BowEngine.captureSources(weapon));
        writeSnapshot(arrow, snapshot);
        arrow.setDeltaMovement(arrow.getDeltaMovement().scale(Math.max(0.0D, 1.0D + snapshot.projectileSpeedBonus())));
        ((ArrowPierceAccessor) arrow).xlvlib$setPierceLevel((byte) BowMath.pierceLevel(arrow.getPierceLevel(), snapshot.penetration()));
        spawnExtras(level, arrow, shooter, snapshot);
    }

    private static ItemStack firingWeapon(LivingEntity shooter) {
        ItemStack weapon = shooter.getUseItem();
        if (isBowLike(weapon)) return weapon;
        weapon = shooter.getMainHandItem();
        if (isBowLike(weapon)) return weapon;
        weapon = shooter.getOffhandItem();
        return isBowLike(weapon) ? weapon : ItemStack.EMPTY;
    }

    private static boolean isBowLike(ItemStack stack) {
        return stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem;
    }

    private static void spawnExtras(Level level, AbstractArrow arrow, LivingEntity shooter, BowContracts.Snapshot snapshot) {
        if (!(snapshot.extraArrows() > 0.0D)) return;
        long now = level.getGameTime();
        UUID shooterId = shooter.getUUID();
        Long last = LAST_EXTRA_TICK.get(shooterId);
        if (last != null && last == now) return;
        LAST_EXTRA_TICK.put(shooterId, now);
        if (LAST_EXTRA_TICK.size() > 512) LAST_EXTRA_TICK.clear();
        int count = Math.min(16, BowMath.extraArrows(snapshot.extraArrows(), level.random.nextDouble()));
        if (count == 0) return;
        CompoundTag saved = arrow.saveWithoutId(new CompoundTag());
        for (int i = 0; i < count; i++) {
            Entity copy = arrow.getType().create(level);
            if (!(copy instanceof AbstractArrow extra)) continue;
            extra.load(saved.copy());
            extra.setUUID(UUID.randomUUID());
            extra.setOwner(shooter);
            // Alternate symmetric yaw offsets while retaining exact speed magnitude.
            double angle = Math.toRadians(((i & 1) == 0 ? -1 : 1) * (3.0 + (i / 2) * 3.0));
            Vec3 motion = extra.getDeltaMovement();
            extra.setDeltaMovement(motion.x * Math.cos(angle) - motion.z * Math.sin(angle),
                    motion.y, motion.x * Math.sin(angle) + motion.z * Math.cos(angle));
            extra.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
            writeSnapshot(extra, snapshot);
            if (arrow.getPersistentData().contains(SOURCES_KEY, Tag.TAG_COMPOUND)) {
                extra.getPersistentData().put(SOURCES_KEY, arrow.getPersistentData().getCompound(SOURCES_KEY).copy());
            }
            level.addFreshEntity(extra);
        }
    }

    private static void writeSnapshot(AbstractArrow arrow, BowContracts.Snapshot snapshot) {
        arrow.getPersistentData().put(SNAPSHOT_KEY, BowSnapshotData.write(snapshot));
    }

    private static BowContracts.Snapshot readSnapshot(AbstractArrow arrow) {
        CompoundTag data = arrow.getPersistentData();
        if (!data.contains(SNAPSHOT_KEY, Tag.TAG_COMPOUND)) return null;
        return BowSnapshotData.read(data.getCompound(SNAPSHOT_KEY));
    }

    // ------------------------------------------------------------------ projectile impact (server)

    @SubscribeEvent
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof AbstractArrow arrow)) return;
        if (arrow.level().isClientSide) return;
        UUID arrowId = arrow.getUUID();
        if (!(event.getRayTraceResult() instanceof EntityHitResult result)) {
            PENDING.remove(arrowId);
            return;
        }
        BowContracts.Snapshot snapshot = readSnapshot(arrow);
        if (snapshot == null) return;
        Entity target = result.getEntity();
        Vec3 p = hitPoint(arrow, target, result);
        boolean head = HeadshotRules.isHeadshot(target, p);
        BowContracts.Hit hit = new BowContracts.Hit(arrowId, target.getUUID(), p.x, p.y, p.z, head);
        long now = arrow.level().getGameTime();
        PENDING.put(arrowId, new PendingHit(arrow, target, damageRoot(target), snapshot, hit, now));
        if (PENDING.size() > 256) {
            PENDING.entrySet().removeIf(e -> now - e.getValue().gameTime() > 100L);
        }
    }

    /** Reconstruct the real entry point on the projectile's tick segment, independent of vanilla's lossy hit result. */
    private static Vec3 hitPoint(AbstractArrow arrow, Entity target, EntityHitResult result) {
        AABB box = target.getBoundingBox().inflate(0.3D);
        return box.clip(arrow.position(), arrow.position().add(arrow.getDeltaMovement())).orElse(result.getLocation());
    }

    /**
     * Multipart hit entities forward damage to their parent, so the damage, crit and after-hit events
     * observe the parent living entity rather than the physically hit part.
     */
    private static Entity damageRoot(Entity target) {
        return target instanceof PartEntity<?> part && part.getParent() != null ? part.getParent() : target;
    }

    private static PendingHit pending(AbstractArrow arrow, Entity entity) {
        PendingHit p = PENDING.get(arrow.getUUID());
        if (p == null || p.arrow() != arrow || (p.target() != entity && p.root() != entity)) return null;
        if (arrow.level().getGameTime() - p.gameTime() > 2L) {
            PENDING.remove(arrow.getUUID());
            return null;
        }
        return p;
    }

    // ------------------------------------------------------------------ damage / crit / after-hit

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getDirectEntity() instanceof AbstractArrow arrow)) return;
        PendingHit p = pending(arrow, event.getEntity());
        if (p == null) return;
        event.setAmount(damage(p, event.getAmount()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        if (!(event.getSource().getDirectEntity() instanceof AbstractArrow arrow)) return;
        PendingHit p = pending(arrow, event.getEntity());
        if (p == null) return;
        PENDING.remove(arrow.getUUID());
        afterHurt(p);
    }

    private static float damage(PendingHit p, float amount) {
        BowContracts.Snapshot s = p.snapshot();
        // Damage modifiers inspect the damage root: for multipart targets this is the parent entity.
        Entity target = p.root();
        Entity owner = p.arrow().getOwner();
        LivingEntity attacker = owner instanceof LivingEntity living && living.getUUID().equals(s.shooter()) ? living : null;
        double factor = 1.0D + s.damageBonus();
        factor = BowEngine.applyDamageModifiers(s, p.hit(), p.arrow(), attacker, target, factor);
        if (p.hit().headshot()) factor *= 1.0D + s.headshotBonus();
        double result = amount * Math.max(0.0D, factor);
        return (float) Math.min(Float.MAX_VALUE, Double.isFinite(result) ? result : Float.MAX_VALUE);
    }

    private static void afterHurt(PendingHit p) {
        AbstractArrow arrow = p.arrow();
        LivingEntity shooter = arrow.getOwner() instanceof LivingEntity living
                && living.getUUID().equals(p.snapshot().shooter()) ? living : null;
        if (shooter != null && !shooter.level().isClientSide) {
            if (arrow.getPersistentData().contains(SOURCES_KEY, Tag.TAG_COMPOUND)) {
                BowEngine.applyCurrentSources(arrow.getPersistentData().getCompound(SOURCES_KEY), shooter, p.hit().headshot());
            }
        }
        BowEngine.notifyHit(p.snapshot(), p.hit(), shooter);
    }

    @SubscribeEvent
    public static void onCrit(CritParametersEvent event) {
        if (!(event.getSource().getDirectEntity() instanceof AbstractArrow arrow)) return;
        PendingHit p = pending(arrow, event.getTarget());
        if (p == null || !p.hit().headshot() || event.getAttacker() == null
                || !p.snapshot().shooter().equals(event.getAttacker().getUUID())) return;
        event.setCritChance(BowEngine.modifyCritChance(p.snapshot(), p.hit(),
                event.getBaseCritChance(), event.getCritChance()));
    }
}
