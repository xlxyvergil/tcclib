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
    private static final int MAX_NOTIFY_ROUNDS = 4;
    private final Map<LivingEntity, Entry> entries = new WeakHashMap<>();
    private final Set<LivingEntity> active = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<ShieldListener> listeners = new CopyOnWriteArrayList<>();
    private boolean notifying;

    private static final class Entry {
        final ShieldState state;
        final ShieldMachine machine;
        double observedMaximum = Double.NaN;
        boolean initializing = true;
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
    private static long now(LivingEntity entity) { return entity.level().getGameTime(); }
    private Entry entry(LivingEntity entity) {
        return entries.computeIfAbsent(entity, e -> new Entry(ShieldStorage.load(e, now(e))));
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
    private ShieldSnapshot currentView(LivingEntity entity, Entry e) {
        double maximum = capacity(entity);
        if (awaitingEquipment(entity, e, maximum)) return visibleView(entity, e, maximum);
        return view(entity, e, Double.isNaN(e.observedMaximum) ? maximum : e.observedMaximum);
    }
    private void notifyChange(LivingEntity entity, ShieldListener.Reason reason, ShieldSnapshot before, ShieldSnapshot after) {
        notifyChange(entity, reason, before, after, false);
    }
    private void notifyChange(LivingEntity entity, ShieldListener.Reason reason, ShieldSnapshot before, ShieldSnapshot after, boolean deadlineChanged) {
        if ((before.equals(after) && !deadlineChanged) || notifying) return;
        notifying = true;
        try {
            ShieldListener.Reason currentReason = reason;
            ShieldSnapshot currentBefore = before;
            ShieldSnapshot currentAfter = after;
            for (int round = 0; round < MAX_NOTIFY_ROUNDS; round++) {
                Entry previousEntry = entries.get(entity);
                boolean pending = previousEntry != null && previousEntry.state.gateEndPending;
                long deadline = pending ? previousEntry.state.gateEndTick : 0L;
                for (ShieldListener listener : listeners) listener.onShieldChanged(entity, currentReason, currentBefore, currentAfter);
                Entry e = entries.get(entity);
                if (e == null) break;
                ShieldSnapshot finalView = currentView(entity, e);
                boolean changed = pending != e.state.gateEndPending
                        || (pending && e.state.gateEndPending && deadline != e.state.gateEndTick);
                if (finalView.equals(currentAfter) && !changed) break;
                currentBefore = currentAfter;
                currentAfter = finalView;
                currentReason = ShieldListener.Reason.GATE_SET;
            }
        } finally { notifying = false; }
    }
    private void schedule(LivingEntity entity, Entry e, double maximum) {
        if (e.state.gateEndPending || (maximum > 0 && e.state.current < maximum && multiplier(entity) > 0)) active.add(entity);
        else active.remove(entity);
    }
    private void persist(LivingEntity entity, Entry e) { ShieldStorage.save(entity, e.state, now(entity)); }
    private boolean awaitingEquipment(LivingEntity entity, Entry e, double maximum) {
        return e.initializing && entity.tickCount < 2 && e.state.current > maximum;
    }
    private ShieldSnapshot visibleView(LivingEntity entity, Entry e, double maximum) {
        ShieldSnapshot snapshot = view(entity, e, maximum);
        return new ShieldSnapshot(Math.min(snapshot.current(), maximum), maximum, snapshot.depleted(), snapshot.gateActive(), snapshot.regeneration());
    }
    private ShieldSnapshot reconcile(LivingEntity entity, Entry e, double maximum) {
        if (awaitingEquipment(entity, e, maximum)) {
            e.observedMaximum = maximum;
            if (e.state.gateEndPending) active.add(entity);
            return visibleView(entity, e, maximum);
        }
        if (notifying) return view(entity, e, Double.isNaN(e.observedMaximum) ? maximum : e.observedMaximum);
        double oldMaximum = Double.isNaN(e.observedMaximum) ? maximum : e.observedMaximum;
        ShieldSnapshot before = e.initializing ? visibleView(entity, e, oldMaximum) : view(entity, e, oldMaximum);
        double oldCurrent = e.state.current;
        e.machine.clampCapacity(maximum);
        e.observedMaximum = maximum;
        e.initializing = false;
        schedule(entity, e, maximum);
        ShieldSnapshot after = view(entity, e, maximum);
        if (oldCurrent != e.state.current) persist(entity, e);
        notifyChange(entity, ShieldListener.Reason.CAPACITY, before, after);
        return after;
    }
    private void expireGate(LivingEntity entity, Entry e, double maximum, long time) {
        ShieldSnapshot before = visibleView(entity, e, maximum);
        if (e.machine.expireGate(time)) {
            persist(entity, e);
            ShieldSnapshot gateBefore = new ShieldSnapshot(before.current(), before.maximum(), before.depleted(), true, before.regeneration());
            notifyChange(entity, ShieldListener.Reason.GATE_END, gateBefore, visibleView(entity, e, maximum));
        }
    }
    private static ShieldListener.Reason reason(ShieldMachine.HitResult result) {
        if (result == ShieldMachine.HitResult.BREAK) return ShieldListener.Reason.BREAK;
        if (result == ShieldMachine.HitResult.BREAK_NO_GATE) return ShieldListener.Reason.BREAK_NO_GATE;
        return ShieldListener.Reason.HIT;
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
        ShieldSnapshot snapshot = reconcile(entity, e, maximum);
        return e.machine.gateActive(now(entity)) || snapshot.current() > 0.0;
    }
    /** Called after blocking, invulnerability, armor, magic and combat normal rules, before absorption. */
    public float normalHit(LivingEntity entity, DamageSource source, float amount) {
        if (entity.level().isClientSide || entity.isDeadOrDying() || !Float.isFinite(amount) || amount <= 0.0F) return amount;
        check(entity);
        if (notifying) throw new IllegalStateException("Recursive shield damage");
        Entry e = entry(entity);
        double maximum = capacity(entity);
        reconcile(entity, e, maximum);
        long time = now(entity);
        expireGate(entity, e, maximum, time);
        double regenMultiplier = multiplier(entity);
        double regenDelay = delay(entity);
        double breakExtra = extra(entity);
        if (awaitingEquipment(entity, e, maximum)) {
            boolean gated = e.machine.gateActive(time);
            if (!gated && CombatRegistry.cooldown(entity, amount) <= 0.0F) return 0.0F;
            if (!gated && maximum <= 0.0) return amount;
            ShieldSnapshot before = visibleView(entity, e, maximum);
            double shieldBefore = e.state.current;
            ShieldMachine.HitResult result = e.machine.hit(time, amount, e.state.current, maximum,
                    regenMultiplier, regenDelay, breakExtra);
            if (e.state.gateEndPending) active.add(entity);
            persist(entity, e);
            notifyChange(entity, reason(result), before, visibleView(entity, e, maximum));
            return ShieldMachine.remainingDamage(result, amount, shieldBefore);
        }
        if (e.machine.gateActive(time)) {
            ShieldSnapshot before = view(entity, e, maximum);
            e.machine.hit(time, amount, maximum, maximum, regenMultiplier, regenDelay, breakExtra);
            schedule(entity, e, maximum);
            persist(entity, e);
            notifyChange(entity, ShieldListener.Reason.HIT, before, view(entity, e, maximum));
            return 0.0F;
        }
        if (CombatRegistry.cooldown(entity, amount) <= 0.0F) return 0.0F;
        if (maximum <= 0.0) return amount;
        ShieldSnapshot before = view(entity, e, maximum);
        double shieldBefore = e.state.current;
        ShieldMachine.HitResult result = e.machine.hit(time, amount, maximum, maximum, regenMultiplier, regenDelay, breakExtra);
        schedule(entity, e, maximum);
        persist(entity, e);
        notifyChange(entity, reason(result), before, view(entity, e, maximum));
        return ShieldMachine.remainingDamage(result, amount, shieldBefore);
    }
    @Override public ShieldSnapshot snapshot(LivingEntity entity) {
        check(entity);
        Entry e = entry(entity);
        double maximum = capacity(entity);
        return reconcile(entity, e, maximum);
    }
    @Override public void setCurrent(LivingEntity entity, double amount) {
        check(entity); if (notifying) throw new IllegalStateException("Recursive shield mutation");
        if (!Double.isFinite(amount)) throw new IllegalArgumentException("Non-finite shield amount");
        Entry e = entry(entity);
        double maximum = capacity(entity);
        ShieldSnapshot before = reconcile(entity, e, maximum);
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
        ShieldSnapshot before = reconcile(entity, e, maximum);
        e.machine.add(amount, maximum);
        schedule(entity, e, maximum);
        persist(entity, e);
        notifyChange(entity, ShieldListener.Reason.MANUAL, before, view(entity, e, maximum));
    }
    @Override public void setGateTicks(LivingEntity entity, int ticks) {
        check(entity);
        int clamped = ShieldMath.clampGateTicks(ticks);
        Entry e = entry(entity);
        double maximum = capacity(entity);
        ShieldSnapshot before = reconcile(entity, e, maximum);
        long time = now(entity);
        boolean pending = e.state.gateEndPending;
        long deadline = e.state.gateEndTick;
        e.machine.setGateTicks(time, clamped);
        boolean changed = pending != e.state.gateEndPending
                || (pending && e.state.gateEndPending && deadline != e.state.gateEndTick);
        if (!changed) return;
        schedule(entity, e, maximum);
        persist(entity, e);
        notifyChange(entity, ShieldListener.Reason.GATE_SET, before, currentView(entity, e), true);
    }
    @Override public void addListener(ShieldListener listener) { listeners.add(listener); }
    @Override public void removeListener(ShieldListener listener) { listeners.remove(listener); }

    public void onJoin(LivingEntity entity) {
        check(entity);
        Entry e = entry(entity);
        reconcile(entity, e, capacity(entity));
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
    /** Called by the platform's living tick; regeneration remains in the server END tick. */
    public void onLivingTick(LivingEntity entity) {
        if (entity instanceof ServerPlayer || entity.level().isClientSide || entity.isRemoved()) return;
        Entry e = entries.get(entity);
        if (e == null || active.contains(entity)) return;
        double maximum = capacity(entity);
        if (e.initializing || Double.compare(e.observedMaximum, maximum) != 0) {
            reconcile(entity, e, maximum);
        } else if (maximum > 0 && e.state.current < maximum && multiplier(entity) > 0) {
            active.add(entity);
        }
    }
    public void tick(MinecraftServer server) {
        if (!server.isSameThread()) throw new IllegalStateException("Shield tick requires the server thread");
        if (server.getPlayerList() != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player.getServer() != server || player.isRemoved()) continue;
                Entry e = entry(player);
                double maximum = capacity(player);
                ShieldNet.updateCapacity(player, reconcile(player, e, maximum));
            }
        }
        for (LivingEntity entity : new ArrayList<>(active)) {
            if (entity.getServer() != server || entity.isRemoved()) { active.remove(entity); continue; }
            Entry e = entry(entity);
            double maximum = capacity(entity);
            reconcile(entity, e, maximum);
            long time = now(entity);
            expireGate(entity, e, maximum, time);
            if (awaitingEquipment(entity, e, maximum)) {
                if (!e.state.gateEndPending) active.remove(entity);
                persist(entity, e);
                continue;
            }
            ShieldSnapshot before = view(entity, e, maximum);
            boolean regenerated = e.machine.tick(time, maximum, multiplier(entity), delay(entity), extra(entity));
            if (regenerated) notifyChange(entity, ShieldListener.Reason.REGEN, before, view(entity, e, maximum));
            schedule(entity, e, maximum);
            persist(entity, e);
        }
    }
}
