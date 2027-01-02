package com.xlxyvergil.xlvlib.shield;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Platform lifecycle bridge. */
public final class ShieldEvents {
    private ShieldEvents() { }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void join(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof LivingEntity living) ShieldEngine.INSTANCE.onJoin(living);
    }
    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof LivingEntity living) ShieldEngine.INSTANCE.onLeave(living, event.getLevel().getGameTime());
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hurt(LivingIncomingDamageEvent event) {
        if (event.isCanceled()) return;
        LivingEntity entity = event.getEntity();
        float amount = event.getAmount();
        if (entity.level().isClientSide || !(amount > 0.0F) || !Float.isFinite(amount)) return;
        float result = ShieldEngine.INSTANCE.normalHit(entity, event.getSource(), amount);
        if (result != amount) event.setAmount(result);
    }
    @SubscribeEvent
    public static void livingTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof LivingEntity living) ShieldEngine.INSTANCE.onLivingTick(living);
    }
    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) { ShieldEngine.INSTANCE.tick(event.getServer()); ShieldNet.tick(event.getServer()); }
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        if (!event.getEntity().level().isClientSide) ShieldEngine.INSTANCE.onClone(event.getOriginal(), event.getEntity(), event.isWasDeath());
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e) { if (e.getEntity() instanceof ServerPlayer p) ShieldNet.initial(p); }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e) { if (e.getEntity() instanceof ServerPlayer p) ShieldNet.initial(p); }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) { if (e.getEntity() instanceof ServerPlayer p) ShieldNet.initial(p); }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) { if (e.getEntity() instanceof ServerPlayer p) ShieldNet.remove(p); }
    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) { ShieldNet.clear(); ShieldEngine.INSTANCE.clear(); }
}
