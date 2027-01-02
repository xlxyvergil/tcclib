package com.xlxyvergil.xlvlib.combo.combat;

import com.xlxyvergil.fusedcritcore.event.CritParametersEvent;
import com.xlxyvergil.xlvlib.combo.ComboApi;
import com.xlxyvergil.xlvlib.combo.ComboCritBonusApi;
import com.xlxyvergil.xlvlib.combo.ComboGainBonusApi;
import com.xlxyvergil.xlvlib.combo.ComboState;
import com.xlxyvergil.xlvlib.combo.ComboSync;
import com.xlxyvergil.xlvlib.util.GunTypeChecker;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Server-side combo integration. Absorption-only damage is not a hit. */
@EventBusSubscriber(modid = "xlvlib")
public final class ComboCombat {
    private ComboCombat() {}

    private static void addHitCombo(ServerPlayer player, ComboState state) {
        double extra = ComboGainBonusApi.sum(player);
        long whole = (long) Math.min(Integer.MAX_VALUE - 1.0, Math.floor(extra));
        int fraction = extra > whole && player.getRandom().nextDouble() < extra - whole ? 1 : 0;
        ComboApi.addCombo(player, state, (int) Math.min(Integer.MAX_VALUE, 1L + whole + fraction));
    }

    @SubscribeEvent
    public static void onCritical(CritParametersEvent event) {
        // Content-mod providers modify the core's melee roll, never a second vanilla crit roll.
        if (!(event.getAttacker() instanceof ServerPlayer player)
                || event.getSource().getDirectEntity() != player
                || !GunTypeChecker.isHoldingMeleeWeapon(player)) return;
        ComboState state = ComboApi.state(player);
        tick(player, state);
        int tier = ComboApi.snapshot(player, state).multiplier();
        if (tier == 0) return;
        double bonus = ComboCritBonusApi.sum(player, tier);
        if (bonus > 0) event.setCritChance(event.getCritChance() + bonus);
    }

    /** Called before reading combo during an attack, and on every server tick. */
    public static void tick(ServerPlayer player, ComboState state) {
        ItemStack hand = player.getMainHandItem();
        int slot = player.getInventory().selected;
        if (state.mainHand == null) {
            state.mainHand = hand;
            state.mainHandSlot = slot;
        } else if (state.mainHand != hand || state.mainHandSlot != slot) {
            ComboApi.resetState(state);
            state.mainHand = hand;
            state.mainHandSlot = slot;
        }
    }

    private static boolean eligible(LivingEntity target, net.minecraft.world.damagesource.DamageSource source) {
        return !target.level().isClientSide && source.getEntity() instanceof ServerPlayer player
                && GunTypeChecker.isHoldingMeleeWeapon(player);
    }

    @SubscribeEvent
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (event.getAmount() <= 0 || !eligible(event.getEntity(), event.getSource())) return;
        ServerPlayer player = (ServerPlayer) event.getSource().getEntity();
        ComboState state = ComboApi.state(player);
        tick(player, state);
        event.setAmount(event.getAmount() * (1.0F + 0.1F * ComboApi.snapshot(player, state).multiplier()));
    }

    @SubscribeEvent
    public static void onDamagePost(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0 || !eligible(event.getEntity(), event.getSource())) return;
        ServerPlayer player = (ServerPlayer) event.getSource().getEntity();
        ComboState state = ComboApi.state(player);
        tick(player, state);
        addHitCombo(player, state);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ComboState state = ComboApi.state(player);
        tick(player, state);
        ComboSync.tick(player, state, ComboApi.snapshot(player, state));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ComboState state = ComboApi.state(player);
        ComboApi.resetState(state);
        state.mainHand = null;
        state.mainHandSlot = -1;
    }
}
