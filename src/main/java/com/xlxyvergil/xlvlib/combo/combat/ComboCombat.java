package com.xlxyvergil.xlvlib.combo.combat;

import com.xlxyvergil.fusedcritcore.event.CritParametersEvent;
import com.xlxyvergil.xlvlib.combo.ComboApi;
import com.xlxyvergil.xlvlib.combo.ComboState;
import com.xlxyvergil.xlvlib.combo.ComboStorage;
import com.xlxyvergil.xlvlib.combo.ComboSync;
import com.xlxyvergil.xlvlib.util.GunTypeChecker;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Server-side combo integration. Absorption-only damage is not a hit. */
@Mod.EventBusSubscriber(modid = "xlvlib", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ComboCombat {
    private ComboCombat() {}

    private static void addHitCombo(ServerPlayer player, ComboState state) {
        double extra = ComboCardValues.read(player.getMainHandItem()).extra();
        long whole = (long) Math.min(Integer.MAX_VALUE - 1.0, Math.floor(extra));
        int fraction = extra > whole && player.getRandom().nextDouble() < extra - whole ? 1 : 0;
        ComboApi.addCombo(player, state, (int) Math.min(Integer.MAX_VALUE, 1L + whole + fraction));
    }

    @SubscribeEvent
    public static void onCritical(CritParametersEvent event) {
        // Blood Rush and Gladiator set pieces modify the core's melee roll, not a second vanilla crit roll.
        if (!(event.getAttacker() instanceof ServerPlayer player)
                || event.getSource().getDirectEntity() != player
                || !GunTypeChecker.isHoldingMeleeWeapon(player)) return;
        player.getCapability(ComboStorage.CAPABILITY).ifPresent(state -> applyCritical(event, player, state));
    }

    private static void applyCritical(CritParametersEvent event, ServerPlayer player, ComboState state) {
        tick(player, state);
        int tier = ComboApi.snapshot(player, state).multiplier();
        if (tier == 0) return;
        ComboCardValues.Values values = ComboCardValues.read(player.getMainHandItem());
        double bonus = CritMath.critChanceBonus(values.crit(), tier) + com.xlxyvergil.xlvlib.combo.ComboCritBonusApi.sum(player, tier);
        if (bonus > 0) event.setCritChance(event.getCritChance() + bonus);
    }

    /** 暴击事件内的纯计算：每层连击倍率的贡献 × 当前倍率，异常输入返回 0。 */
    static final class CritMath {
        private CritMath() { }

        static double critChanceBonus(double perMultiplier, int tier) {
            if (tier <= 0 || !Double.isFinite(perMultiplier) || perMultiplier <= 0.0) return 0.0;
            double bonus = perMultiplier * tier;
            return Double.isFinite(bonus) ? bonus : 0.0;
        }
    }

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

    private static boolean eligible(LivingEntity target, DamageSource source) {
        return !target.level().isClientSide && source.getEntity() instanceof ServerPlayer player
                && GunTypeChecker.isHoldingMeleeWeapon(player);
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (event.getAmount() <= 0 || !eligible(event.getEntity(), event.getSource())) return;
        ServerPlayer player = (ServerPlayer) event.getSource().getEntity();
        player.getCapability(ComboStorage.CAPABILITY).ifPresent(state -> {
            tick(player, state);
            event.setAmount(event.getAmount() * (1.0F + 0.1F * ComboApi.snapshot(player, state).multiplier()));
        });
    }

    /** Lowest-priority pre-health event; a later listener can still cancel or alter it. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(net.minecraftforge.event.entity.living.LivingDamageEvent event) {
        if (event.getAmount() <= 0 || !eligible(event.getEntity(), event.getSource())) return;
        ServerPlayer player = (ServerPlayer) event.getSource().getEntity();
        player.getCapability(ComboStorage.CAPABILITY).ifPresent(state -> {
            tick(player, state);
            addHitCombo(player, state);
        });
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        player.getCapability(ComboStorage.CAPABILITY).ifPresent(state -> {
            tick(player, state);
            ComboSync.tick(player, state, ComboApi.snapshot(player, state));
        });
    }

    // Logout needs no reset: the transient state belongs to the discarded player entity.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        player.getCapability(ComboStorage.CAPABILITY).ifPresent(state -> {
            ComboApi.resetState(state);
            state.mainHand = null;
            state.mainHandSlot = -1;
        });
    }
}
