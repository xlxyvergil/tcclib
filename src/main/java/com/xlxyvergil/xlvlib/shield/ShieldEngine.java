package com.xlxyvergil.xlvlib.shield;

import com.xlxyvergil.xlvlib.attribute.LibAttributes;
import com.xlxyvergil.xlvlib.combat.CombatRegistry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;

/** Server-thread shield state. Attributes are live values read when damage, tick or API access needs them. */
public final class ShieldEngine implements ShieldApi.Backend {
    public static final ShieldEngine INSTANCE = new ShieldEngine();
    private final Map<LivingEntity, Entry> entries = new WeakHashMap<>();
    private final Set<LivingEntity> active = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<ShieldListener> listeners = new CopyOnWriteArrayList<>();
    private boolean notifying;

    private static final class Entry {
        final ShieldState state;
        final ShieldMachine machine;
        Entry(ShieldState state) { this.state = state; this.machine = new ShieldMachine(state); }
    }
    private ShieldEngine() { }
    private static void check(LivingEntity entity) {
        if (entity.level().isClientSide || entity.getServer() == null || !entity.getServer().isSameThread())
            throw new IllegalStateException("Shield access requires the server thread");
    }
    private static double value(LivingEntity entity, Holder<Attribute> attribute) {
        AttributeInstance instance = entity.getAttribute(attribute);
        return instance == null ? 0 : instance.getValue();
    }
    private static double capacity(LivingEntity entity) { return ShieldMath.bounded(value(entity, LibAttributes.SHIELD_CAPACITY), ShieldMath.MAX_CAPACITY); }
    private static double multiplier(LivingEntity entity) { return ShieldMath.bounded(value(entity, LibAttributes.SHIELD_REGEN_MULTIPLIER), ShieldMath.MAX_MULTIPLIER); }
    private static double delay(LivingEntity entity) { return value(entity, LibAttributes.SHIELD_REGEN_DELAY); }
    private static double extra(LivingEntity entity) { return value(entity, LibAttributes.SHIELD_BREAK_EXTRA_DELAY); }
    private static double reduction(LivingEntity entity) { return value(entity, LibAttributes.SHIELD_DAMAGE_REDUCTION); }
    private static long now(LivingEntity entity) { return entity.level().getGameTime(); }
    private Entry entry(LivingEntity entity) {
        return entries.computeIfAbsent(entity, e -> {
            Entry entry = new Entry(ShieldStorage.load(e, now(e)));
            entry.machine.clampCapacity(capacity(e));
            return entry;
        });
    }
    private ShieldSnapshot view(LivingEntity entity, Entry e, double maximum) {
        long time = now(entity);
        ShieldSnapshot.RegenPhase phase;
        if (maximum <= 0 || multiplier(entity) <= 0) phase = ShieldSnapshot.RegenPhase.DISABLED;
        else if (e.state.current >= maximum) phase = ShieldSnapshot.RegenPhase.FULL;
        else if (e.state.hasLastHit && time - e.state.lastHitTick < ShieldMath.regenDelayTicks(delay(entity), extra(entity), e.state.depleted)) phase = ShieldSnapshot.RegenPhase.WAITING;
        else phase = ShieldSnapshot.RegenPhase.REGENERATING;
        return new ShieldSnapshot(e.state.current, maximum, e.state.depleted, e.machine.gateActive(time), phase);
    }
    private void notifyChange(LivingEntity entity, ShieldListener.Reason reason, ShieldSnapshot before, ShieldSnapshot after) {
        if (before.equals(after) || notifying) return;
        notifying = true;
        try { for (ShieldListener listener : listeners) listener.onShieldChanged(entity, reason, before, after); }
        finally { notifying = false; }
    }
    private void schedule(LivingEntity entity, Entry e, double maximum) {
        if (e.state.gateEndPending || (maximum > 0 && e.state.current < maximum && multiplier(entity) > 0)) active.add(entity);
        else active.remove(entity);
    }
    private void persist(LivingEntity entity, Entry e) { ShieldStorage.save(entity, e.state, now(entity)); }
    private void notifyClamped(LivingEntity entity, ShieldSnapshot before, double maximum, ShieldSnapshot after) {
        if (before.current() != after.current()) notifyChange(entity, ShieldListener.Reason.CAPACITY, before, after);
    }
    public boolean gateActive(LivingEntity entity) {
        if (entity.level().isClientSide || entity.getServer() == null || !entity.getServer().isSameThread()) return false;
        return entry(entity).machine.gateActive(now(entity));
    }
    /** Final health gate: a shield bar with actual value or an active gate blocks health loss. */
    public boolean blocksHealthDamage(LivingEntity entity) {
        if (entity.level().isClientSide || entity.getServer() == null || !entity.getServer().isSameThread()) return false;
        Entry e = entry(entity);
        double maximum = capacity(entity);
        e.machine.clampCapacity(maximum);
        return e.machine.gateActive(now(entity)) || e.state.current > 0.0;
    }
    /** Called from LivingIncomingDamageEvent after combat normal rules, before vanilla armor. */
    public float normalHit(LivingEntity entity, DamageSource source, float amount) {
        if (entity.level().isClientSide || entity.isDeadOrDying() || !Float.isFinite(amount) || amount <= 0.0F) return amount;
        check(entity);
        if (notifying) throw new IllegalStateException("Recursive shield damage");
        Entry e = entry(entity);
        double maximum = capacity(entity);
        e.machine.clampCapacity(maximum);
        long time = now(entity);
        if (e.machine.gateActive(time)) {
            ShieldSnapshot before = view(entity, e, maximum);
            e.machine.hit(time, amount, maximum, reduction(entity));
            schedule(entity, e, maximum);
            persist(entity, e);
            notifyChange(entity, ShieldListener.Reason.HIT, before, view(entity, e, maximum));
            return 0.0F;
        }
        if (CombatRegistry.cooldown(entity, amount) <= 0.0F) return 0.0F;
        if (e.state.current <= 0.0) return amount;
        ShieldSnapshot before = view(entity, e, maximum);
        ShieldMachine.HitResult result = e.machine.hit(time, amount, maximum, reduction(entity));
        schedule(entity, e, maximum);
        persist(entity, e);
        notifyChange(entity, result == ShieldMachine.HitResult.BREAK ? ShieldListener.Reason.BREAK : ShieldListener.Reason.HIT, before, view(entity, e, maximum));
        return result == ShieldMachine.HitResult.PASS ? amount : 0.0F;
    }
    @Override public ShieldSnapshot snapshot(LivingEntity entity) {
        check(entity);
        Entry e = entry(entity);
        double maximum = capacity(entity);
        ShieldSnapshot before = view(entity, e, maximum);
        e.machine.clampCapacity(maximum);
        schedule(entity, e, maximum);
        ShieldSnapshot after = view(entity, e, maximum);
        if (before.current() != after.current()) persist(entity, e);
        return after;
    }
    @Override public void setCurrent(LivingEntity entity, double amount) {
        check(entity); if (notifying) throw new IllegalStateException("Recursive shield mutation");
        if (!Double.isFinite(amount)) throw new IllegalArgumentException("Non-finite shield amount");
        Entry e = entry(entity);
        double maximum = capacity(entity);
        ShieldSnapshot before = view(entity, e, maximum);
        e.machine.clampCapacity(maximum);
        e.machine.setCurrent(amount, maximum);
        schedule(entity, e, maximum);
        persist(entity, e);
        notifyChange(entity, ShieldListener.Reason.MANUAL, before, view(entity, e, maximum));
    }
    @Override public void add(LivingEntity entity, double amount) {
        check(entity); if (notifying) throw new IllegalStateException("Recursive shield mutation");
        if (!Double.isFinite(amount)) throw new IllegalArgumentException("Non-finite shield amount");
        Entry e = entry(entity);
        double maximum = capacity(entity);
        ShieldSnapshot before = view(entity, e, maximum);
        e.machine.clampCapacity(maximum);
        e.machine.add(amount, maximum);
        schedule(entity, e, maximum);
        persist(entity, e);
        notifyChange(entity, ShieldListener.Reason.MANUAL, before, view(entity, e, maximum));
    }
    @Override public void addListener(ShieldListener listener) { listeners.add(listener); }
    @Override public void removeListener(ShieldListener listener) { listeners.remove(listener); }

    public void onJoin(LivingEntity entity) {
        check(entity);
        Entry e = entry(entity);
        double maximum = capacity(entity);
        e.machine.clampCapacity(maximum);
        schedule(entity, e, maximum);
    }
    public void onLeave(LivingEntity entity, long levelTime) {
        check(entity);
        Entry e = entries.remove(entity);
        if (e != null) ShieldStorage.save(entity, e.state, levelTime);
        active.remove(entity);
    }
    public void onClone(LivingEntity original, LivingEntity replacement, boolean death) {
        check(replacement);
        Entry previous = entries.get(original);
        if (previous != null) persist(original, previous);
        ShieldStorage.transfer(original, replacement, death);
        entries.remove(replacement);
        active.remove(replacement);
    }
    public void clear() {
        entries.clear();
        active.clear();
    }
    public void tick(MinecraftServer server) {
        if (!server.isSameThread()) throw new IllegalStateException("Shield tick requires the server thread");
        if (server.getPlayerList() != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player.getServer() != server || player.isRemoved()) continue;
                Entry e = entry(player);
                double maximum = capacity(player);
                ShieldSnapshot before = view(player, e, maximum);
                e.machine.clampCapacity(maximum);
                schedule(player, e, maximum);
                ShieldSnapshot after = view(player, e, maximum);
                notifyClamped(player, before, maximum, after);
                if (before.current() != after.current()) persist(player, e);
                ShieldNet.updateCapacity(player, after);
            }
        }
        for (LivingEntity entity : new ArrayList<>(active)) {
            if (entity.getServer() != server || entity.isRemoved()) { active.remove(entity); continue; }
            Entry e = entry(entity);
            double maximum = capacity(entity);
            ShieldSnapshot before = view(entity, e, maximum);
            e.machine.clampCapacity(maximum);
            long time = now(entity);
            ShieldSnapshot afterClamp = view(entity, e, maximum);
            notifyClamped(entity, before, maximum, afterClamp);
            before = afterClamp;
            if (e.machine.expireGate(time)) {
                ShieldSnapshot gateBefore = new ShieldSnapshot(before.current(), before.maximum(), before.depleted(), true, before.regeneration());
                notifyChange(entity, ShieldListener.Reason.GATE_END, gateBefore, view(entity, e, maximum));
                before = view(entity, e, maximum);
            }
            if (e.machine.tick(time, maximum, multiplier(entity), delay(entity), extra(entity))) {
                notifyChange(entity, ShieldListener.Reason.REGEN, before, view(entity, e, maximum));
            }
            schedule(entity, e, maximum);
            persist(entity, e);
        }
    }
}
