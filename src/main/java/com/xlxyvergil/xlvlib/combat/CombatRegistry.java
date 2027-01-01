package com.xlxyvergil.xlvlib.combat;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.HashMap;
import java.util.UUID;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import javax.annotation.Nullable;

/** Rules execute in lexicographic id order, independent of mod construction order. */
public final class CombatRegistry {
    private static final Map<String, CombatRule> RULES = new TreeMap<>();
    private static volatile List<CombatRule> snapshot = List.of();
    private static final Map<UUID, Long> COOLDOWNS = new HashMap<>();
    private static long nextSweep;

    public static boolean hasRules() { return !snapshot.isEmpty(); }

    private CombatRegistry() { }

    public static synchronized void register(String id, CombatRule rule) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(rule, "rule");
        if (id.isEmpty() || RULES.putIfAbsent(id, rule) != null) throw new IllegalArgumentException("Duplicate or empty combat rule id: " + id);
        snapshot = List.copyOf(RULES.values());
    }

    public static float normal(LivingEntity target, DamageSource source, float amount) {
        if (!(amount > 0.0F)) return amount;
        List<CombatRule> rules = snapshot;
        for (CombatRule rule : rules) amount = rule.amplify(target, source, amount);
        for (CombatRule rule : rules) amount = rule.mitigate(target, source, amount);
        return amount;
    }

    public static float mitigate(LivingEntity target, @Nullable DamageSource source, float amount) {
        if (!(amount > 0.0F) || !Float.isFinite(amount)) return amount;
        for (CombatRule rule : snapshot) amount = rule.mitigate(target, source, amount);
        return amount;
    }

    public static float cooldown(LivingEntity target, float amount) {
        if (!(amount > 0.0F) || !Float.isFinite(amount)) return amount;
        if (com.xlxyvergil.xlvlib.shield.ShieldEngine.INSTANCE.gateActive(target)) return 0.0F;
        if (cooldownTicks(target) <= 0) return amount;
        synchronized (COOLDOWNS) {
            Long until = COOLDOWNS.get(target.getUUID());
            return until != null && target.level().getGameTime() < until ? 0.0F : amount;
        }
    }

    private static int cooldownTicks(LivingEntity target) {
        int ticks = 0;
        for (CombatRule rule : snapshot) ticks = Math.max(ticks, rule.cooldownTicks(target));
        return ticks;
    }

    public static void startCooldown(LivingEntity target) {
        int ticks = cooldownTicks(target);
        if (ticks > 0) synchronized (COOLDOWNS) {
            long now = target.level().getGameTime();
            if (now >= nextSweep) {
                COOLDOWNS.values().removeIf(end -> end <= now);
                nextSweep = now + 200L;
            }
            UUID id = target.getUUID();
            if (COOLDOWNS.getOrDefault(id, Long.MIN_VALUE) <= now) COOLDOWNS.put(id, now + ticks);
        }
    }

    public static void clearCooldowns() {
        synchronized (COOLDOWNS) { COOLDOWNS.clear(); nextSweep = 0L; }
    }

    public static void afterDamage(LivingEntity target, DamageSource source) {
        for (CombatRule rule : snapshot) rule.afterDamage(target, source);
    }

    public static float directHealth(LivingEntity target, float current, float requested) {
        if (com.xlxyvergil.xlvlib.shield.ShieldEngine.INSTANCE.blocksHealthDamage(target)) return current;
        float reduced = cooldown(target, mitigate(target, null, current - requested));
        float result = !Float.isFinite(reduced) || reduced >= current - requested
                ? requested : Math.max(0.0F, current - Math.max(0.0F, reduced));
        if (result < current) startCooldown(target);
        return result;
    }
}
