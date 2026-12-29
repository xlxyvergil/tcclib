package com.xlxyvergil.xlvlib.bow;

import java.util.ArrayDeque;
import com.xlxyvergil.fusedcritcore.event.CritParametersEvent;
import com.xlxyvergil.xlvlib.effect.TriggeredEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Collision-scoped data, never indexed by tick or held weapon. */
@Mod.EventBusSubscriber(modid = "xlvlib")
public final class BowImpact {
    private static final ThreadLocal<ArrayDeque<Context>> HITS = ThreadLocal.withInitial(ArrayDeque::new);
    private BowImpact() { }

    public record Context(AbstractArrow arrow, Entity target, BowContracts.Snapshot snapshot,
                          BowContracts.Hit hit) implements AutoCloseable {
        @Override public void close() {
            ArrayDeque<Context> stack = HITS.get();
            if (stack.peek() != this) throw new IllegalStateException("hit scope out of order");
            stack.pop();
            if (stack.isEmpty()) HITS.remove();
        }
    }

    public static Context begin(AbstractArrow arrow, EntityHitResult result) {
        Entity target = result.getEntity();
        BowContracts.Snapshot snapshot = ((BowSnapshotHolder) arrow).xlvlib$getBowSnapshot();
        Vec3 p = hitPoint(arrow, target, result);
        boolean head = isHeadshot(target, p.subtract(target.position()));
        BowContracts.Hit hit = new BowContracts.Hit(arrow.getUUID(), target.getUUID(), p.x, p.y, p.z, head);
        Context context = new Context(arrow, target, snapshot, hit);
        HITS.get().push(context);
        return context;
    }

    /** Reconstruct the real entry point on the projectile's tick segment, independent of vanilla's lossy hit result. */
    private static Vec3 hitPoint(AbstractArrow arrow, Entity target, EntityHitResult result) {
        AABB box = target.getBoundingBox().inflate(0.3D);
        return box.clip(arrow.position(), arrow.position().add(arrow.getDeltaMovement())).orElse(result.getLocation());
    }

    private static Context current() {
        ArrayDeque<Context> stack = HITS.get();
        Context result = stack.peek();
        if (result == null) HITS.remove();
        return result;
    }

    private static boolean isHeadshot(Entity target, Vec3 relative) {
        double eyeHeight = target.getEyeHeight();
        return relative.y > eyeHeight - 0.25D && relative.y < eyeHeight + 0.25D;
    }

    public static float damage(AbstractArrow arrow, Entity target, float amount) {
        Context c = current();
        if (c == null || c.arrow() != arrow || c.target() != target || c.snapshot() == null) return amount;
        BowContracts.Snapshot s = c.snapshot();
        Entity owner = arrow.getOwner();
        LivingEntity attacker = owner instanceof LivingEntity living && living.getUUID().equals(s.shooter()) ? living : null;
        double factor = 1.0D + s.damageBonus();
        factor = BowEngine.applyDamageModifiers(s, c.hit(), arrow, attacker, target, factor);
        if (c.hit().headshot()) factor *= 1.0 + s.headshotBonus();
        double result = amount * Math.max(0.0, factor);
        return (float) Math.min(Float.MAX_VALUE, Double.isFinite(result) ? result : Float.MAX_VALUE);
    }

    public static void afterHurt(AbstractArrow arrow, Entity target, boolean success) {
        Context c = current();
        if (success && c != null && c.arrow() == arrow && c.target() == target && c.snapshot() != null) {
            LivingEntity shooter = arrow.getOwner() instanceof LivingEntity living
                    && living.getUUID().equals(c.snapshot().shooter()) ? living : null;
            // Generic bow hit / headshot trigger dispatch: every-hit types fire on any successful hit,
            // headshot-only types fire only when the engine's headshot test matched.
            if (shooter != null && !shooter.level().isClientSide) {
                for (BowContracts.TriggeredEffect effect : c.snapshot().triggeredEffects()) {
                    if (effect.headshotOnly() && !c.hit().headshot()) continue;
                    TriggeredEffects.applyEffect(shooter, effect.effectId(), effect.amplifier(), effect.durationTicks());
                }
            }
            BowEngine.notifyHit(c.snapshot(), c.hit(), shooter);
        }
    }

    @SubscribeEvent
    public static void onCrit(CritParametersEvent event) {
        Context c = current();
        if (c == null || c.snapshot() == null || !c.hit().headshot() || c.target() != event.getTarget()
                || c.arrow() != event.getSource().getDirectEntity() || event.getAttacker() == null
                || !c.snapshot().shooter().equals(event.getAttacker().getUUID())) return;
        event.setCritChance(BowEngine.modifyCritChance(c.snapshot(), c.hit(),
                event.getBaseCritChance(), event.getCritChance()));
    }
}
