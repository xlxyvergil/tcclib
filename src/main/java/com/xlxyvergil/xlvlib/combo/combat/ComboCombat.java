package com.xlxyvergil.xlvlib.combo.combat;

import com.xlxyvergil.fusedcritcore.event.CritParametersEvent;
import com.xlxyvergil.xlvlib.combo.ComboApi;
import com.xlxyvergil.xlvlib.combo.ComboState;
import com.xlxyvergil.xlvlib.combo.ComboSync;
import com.xlxyvergil.xlvlib.util.GunTypeChecker;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Server-side combo integration. Absorption-only damage is not a hit. */
@Mod.EventBusSubscriber(modid = "xlvlib", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ComboCombat {
    private ComboCombat() {}

    private static void addHitCombo(ServerPlayer player) {
        double extra = ComboCardValues.read(player.getMainHandItem()).extra();
        long whole = (long) Math.min(Integer.MAX_VALUE - 1.0, Math.floor(extra));
        int fraction = extra > whole && player.getRandom().nextDouble() < extra - whole ? 1 : 0;
        ComboApi.addCombo(player, (int) Math.min(Integer.MAX_VALUE, 1L + whole + fraction));
    }

    @SubscribeEvent
    public static void onCritical(CritParametersEvent event) {
        // Blood Rush and Gladiator set pieces modify the core's melee roll, not a second vanilla crit roll.
        if (!(event.getAttacker() instanceof ServerPlayer player)
                || event.getSource().getDirectEntity() != player
                || !GunTypeChecker.isHoldingMeleeWeapon(player)) return;
        tick(player, ComboApi.state(player));
        int tier = ComboApi.snapshot(player).multiplier();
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
            ComboApi.resetCombo(player);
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
        tick(player, ComboApi.state(player));
        event.setAmount(event.getAmount() * (1.0F + 0.1F * ComboApi.snapshot(player).multiplier()));
    }

    /** Lowest-priority pre-health event; a later listener can still cancel or alter it. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(net.minecraftforge.event.entity.living.LivingDamageEvent event) {
        if (event.getAmount() <= 0 || !eligible(event.getEntity(), event.getSource())) return;
        ServerPlayer player = (ServerPlayer) event.getSource().getEntity();
        tick(player, ComboApi.state(player));
        addHitCombo(player);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        ComboState state = ComboApi.state(player);
        tick(player, state);
        ComboSync.tick(player, state, ComboApi.snapshot(player));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player);
    }

    private static void clear(ServerPlayer player) {
        ComboState state = ComboApi.state(player);
        ComboApi.resetCombo(player);
        state.mainHand = null;
        state.mainHandSlot = -1;
    }
}
