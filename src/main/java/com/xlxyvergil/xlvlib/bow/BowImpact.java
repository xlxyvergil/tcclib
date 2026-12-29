package com.xlxyvergil.xlvlib.bow;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import com.xlxyvergil.fusedcritcore.event.CritParametersEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.ModList;
import net.minecraft.core.registries.BuiltInRegistries;

/** Collision-scoped data, never indexed by tick or held weapon. */
@EventBusSubscriber(modid = "xlvlib")
public final class BowImpact {
    private static final ThreadLocal<ArrayDeque<Context>> HITS = ThreadLocal.withInitial(ArrayDeque::new);
    private static volatile boolean reflectionChecked;
    private static volatile Method headBoxMethod;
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
        Vec3 p = result.getLocation();
        boolean head = isHeadshot(target, p.subtract(target.position()));
        BowContracts.Hit hit = new BowContracts.Hit(arrow.getUUID(), target.getUUID(), p.x, p.y, p.z, head);
        Context context = new Context(arrow, target, snapshot, hit);
        HITS.get().push(context);
        return context;
    }

    private static Context current() {
        ArrayDeque<Context> stack = HITS.get();
        Context result = stack.peek();
        if (result == null) HITS.remove();
        return result;
    }

    private static boolean isHeadshot(Entity target, Vec3 relative) {
        try {
            if (!reflectionChecked) {
                synchronized (BowImpact.class) {
                    if (!reflectionChecked) {
                        if (ModList.get().isLoaded("tacz")) {
                            try { headBoxMethod = Class.forName("com.tacz.guns.config.util.HeadShotAABBConfigRead")
                                    .getMethod("getAABB", ResourceLocation.class); }
                            catch (ReflectiveOperationException | LinkageError ignored) { headBoxMethod = null; }
                        }
                        reflectionChecked = true;
                    }
                }
            }
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
            if (headBoxMethod != null && id != null) {
                Object box = headBoxMethod.invoke(null, id);
                if (box instanceof AABB aabb) return aabb.contains(relative);
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            // Optional integration fails closed to the vanilla fallback.
        }
        return BowMath.fallbackHeadshot(relative.y, target.getEyeHeight());
    }

    public static float damage(AbstractArrow arrow, Entity target, float amount) {
        Context c = current();
        if (c == null || c.arrow() != arrow || c.target() != target || c.snapshot() == null) return amount;
        BowContracts.Snapshot s = c.snapshot();
        Entity owner = arrow.getOwner();
        LivingEntity attacker = owner instanceof LivingEntity living && living.getUUID().equals(s.shooter()) ? living : null;
        int harmful = target instanceof LivingEntity living ? (int) living.getActiveEffects().stream()
                .filter(e -> e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL).count() : 0;
        double distance = attacker == null ? 0 : attacker.distanceTo(target);
        double factor = BowMath.damageFactor(s.damageBonus(), s.spectralBonus(), s.harmfulEffectBonus(), harmful,
                attacker != null && attacker.isInvisible(), s.broadheadActive(), s.broadheadDistance(), attacker != null, distance);
        if (c.hit().headshot()) factor *= 1.0 + s.headshotBonus();
        double result = amount * Math.max(0.0, factor);
        return (float) Math.min(Float.MAX_VALUE, Double.isFinite(result) ? result : Float.MAX_VALUE);
    }

    public static void afterHurt(AbstractArrow arrow, Entity target, boolean success) {
        Context c = current();
        if (success && c != null && c.arrow() == arrow && c.target() == target && c.snapshot() != null) {
            if (!arrow.level().isClientSide && c.hit().headshot() && arrow.getOwner() instanceof LivingEntity shooter
                    && shooter.getUUID().equals(c.snapshot().shooter()))
                BowTempo.apply(shooter, c.snapshot().tempoSpeed(), c.snapshot().tempoTicks());
            BowEngine.notifyHit(c.snapshot(), c.hit());
        }
    }

    @SubscribeEvent
    public static void onCrit(CritParametersEvent event) {
        Context c = current();
        if (c == null || c.snapshot() == null || !c.hit().headshot() || c.target() != event.getTarget()
                || c.arrow() != event.getSource().getDirectEntity() || event.getAttacker() == null
                || !c.snapshot().shooter().equals(event.getAttacker().getUUID())) return;
        event.setCritChance(BowMath.critChance(event.getCritChance(), event.getBaseCritChance(),
                c.snapshot().primaryCritBonus(), true));
    }
}
