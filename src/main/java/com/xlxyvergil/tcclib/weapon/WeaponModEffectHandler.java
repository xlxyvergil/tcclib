package com.xlxyvergil.tcclib.weapon;

import com.mojang.logging.LogUtils;
import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.tacz.guns.api.event.common.EntityKillByGunEvent;
import com.tacz.guns.api.event.common.GunFireEvent;
import com.tacz.guns.api.item.IGun;
import com.xlxyvergil.tcclib.weapon.api.GunFireContext;
import com.xlxyvergil.tcclib.weapon.api.GunHeadshotContext;
import com.xlxyvergil.tcclib.weapon.api.GunHurtContext;
import com.xlxyvergil.tcclib.weapon.api.GunKillContext;
import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.tcclib.weapon.api.OwnerHurtContext;
import com.xlxyvergil.tcclib.weapon.api.OwnerKillContext;
import com.xlxyvergil.tcclib.weapon.api.WeaponModItem;
import com.xlxyvergil.tcclib.weapon.api.WeaponModProfile;
import com.xlxyvergil.tcclib.weapon.WeaponMods;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.LogicalSide;
import net.minecraft.core.registries.BuiltInRegistries;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 特效改装件的通用分派器（不写死任何内置改装件）。
 *
 * <p>统一遍历：对给定 {@code weapon} 调 {@code WeaponMods.readInstalled(weapon)}，逐项构建
 * {@code (item, def, profile, fusion)}（无效跳过），任何异常只记录并继续。全部入口服务端守卫。</p>
 *
 * <pre>
 * 入口事件                         优先级   触发武器                         分派钩子
 * GunFireEvent.onGunFire           LOWEST   event.getGunItemStack()         onGunFire（记录开火快照）
 * EntityHurtByGunEvent.Post        NORMAL   attacker.getMainHandItem()      onGunHeadshot（仅 isHeadShot，lethal=false）
 * EntityKillByGunEvent             NORMAL   attacker.getMainHandItem()      onGunHeadshot（lethal=true）+ onGunKill（先 headshot 后 kill）
 * EntityHurtByGunEvent.Pre         LOWEST   开火快照 weapon                  onGunHurtPre（gunId 相等且 &lt;=200 tick）
 * LivingDeathEvent                 默认     source.getEntity() 为 Player 的主手  onLivingDeath
 * LivingIncomingDamageEvent        LOW      attacker.getMainHandItem()      onHurt（NeoForge 1.21.1 的旧 LivingHurtEvent）
 * </pre>
 *
 * <p><b>开火快照：</b>每个玩家只保留最近一次击发的快照（枪械 id、开火时刻、开火枪拷贝、当时安装项）。
 * 任何一次玩家开火都会覆盖它：带安装项的击发写入新快照，没有安装项的击发清掉旧快照，避免旧结论
 * 落到之后发射的普通子弹上。{@code Pre} 命中结算只读快照、不读当前主手，因此开火后切枪/换手
 * 不影响在途子弹；若玩家又开了另一枪，则以最新一发为准。</p>
 */
public final class WeaponModEffectHandler {

    /** 开火快照最长在途时长（tick）。 */
    public static final long MAX_FLIGHT_TICKS = 200L;

    private static final Logger LOGGER = LogUtils.getLogger();

    /** 一次击发的快照：枪械 id、开火时刻、开火枪的独立拷贝、开火瞬间从枪上解析出的安装项（独立栈）。 */
    private record ShotSnapshot(ResourceLocation gunId, long gameTime, ItemStack weapon,
                               List<InstalledWeaponMod> installed) {
    }

    /** 每个玩家最近一次击发的快照（WeakHashMap：玩家退出后自动释放）。 */
    private static final Map<Player, ShotSnapshot> LAST_SHOT =
            Collections.synchronizedMap(new WeakHashMap<>());

    private WeaponModEffectHandler() {
    }

    /** 开火（服务端、扣弹前）：记录开火快照并分派 {@code onGunFire}。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onGunFire(GunFireEvent event) {
        if (event.getLogicalSide() != LogicalSide.SERVER) {
            return;
        }
        LivingEntity shooter = event.getShooter();
        if (shooter == null || shooter.level().isClientSide) {
            return;
        }
        ItemStack gun = event.getGunItemStack();
        List<InstalledWeaponMod> installed = WeaponMods.readInstalled(gun);
        // 快照总是以最近一次玩家开火为准：没有安装项 / 取不到枪械 id 时清掉旧快照。
        if (shooter instanceof Player player) {
            ResourceLocation gunId = installed.isEmpty() ? null : gunIdOf(gun);
            if (gunId != null) {
                LAST_SHOT.put(player, new ShotSnapshot(gunId, player.level().getGameTime(),
                        gun.copy(), installed));
            } else {
                LAST_SHOT.remove(player);
            }
        }
        if (installed.isEmpty()) {
            return;
        }
        for (InstalledWeaponMod inst : installed) {
            ItemStack modStack = inst.stack();
            if (!(modStack.getItem() instanceof WeaponModItem item)) {
                continue;
            }
            WeaponModProfile profile = item.profileOf(modStack);
            if (profile == null) {
                continue;
            }
            try {
                item.onGunFireFor(new GunFireContext(gun, inst, profile, shooter, event));
            } catch (RuntimeException exception) {
                logHookError("onGunFire", item, inst.group() + ":" + inst.index(), exception);
            }
        }
    }

    /** 枪械爆头（非致死，{@code EntityHurtByGunEvent.Post}）：仅 {@code isHeadShot()}。 */
    @SubscribeEvent
    public static void onGunHeadshot(EntityHurtByGunEvent.Post event) {
        if (event.getLogicalSide() != LogicalSide.SERVER) {
            return;
        }
        if (!event.isHeadShot()) {
            return;
        }
        if (!(event.getAttacker() instanceof Player attacker) || attacker.level().isClientSide) {
            return;
        }
        // TACZ 的 Hurt/Kill 事件不带枪栈：触发武器取命中瞬间的当前主手（切枪后不再触发，有意的收紧）。
        ItemStack weapon = attacker.getMainHandItem();
        List<InstalledWeaponMod> installed = WeaponMods.readInstalled(weapon);
        if (installed.isEmpty()) {
            return;
        }
        ResourceLocation gunId = event.getGunId();
        LivingEntity victim = event.getHurtEntity() instanceof LivingEntity living ? living : null;
        for (InstalledWeaponMod inst : installed) {
            ItemStack modStack = inst.stack();
            if (!(modStack.getItem() instanceof WeaponModItem item)) {
                continue;
            }
            WeaponModProfile profile = item.profileOf(modStack);
            if (profile == null) {
                continue;
            }
            try {
                item.onGunHeadshotFor(new GunHeadshotContext(weapon, inst, profile, attacker, victim,
                        false, gunId, event, null));
            } catch (RuntimeException exception) {
                logHookError("onGunHeadshot", item, inst.group() + ":" + inst.index(), exception);
            }
        }
    }

    /** 枪械击杀（含爆头击杀）：先 headshot（仅 {@code isHeadShot}）再 kill（无条件）。 */
    @SubscribeEvent
    public static void onGunKill(EntityKillByGunEvent event) {
        if (event.getLogicalSide() != LogicalSide.SERVER) {
            return;
        }
        if (!(event.getAttacker() instanceof Player attacker) || attacker.level().isClientSide) {
            return;
        }
        ItemStack weapon = attacker.getMainHandItem();
        List<InstalledWeaponMod> installed = WeaponMods.readInstalled(weapon);
        if (installed.isEmpty()) {
            return;
        }
        boolean headshot = event.isHeadShot();
        ResourceLocation gunId = event.getGunId();
        LivingEntity victim = event.getKilledEntity();
        for (InstalledWeaponMod inst : installed) {
            ItemStack modStack = inst.stack();
            if (!(modStack.getItem() instanceof WeaponModItem item)) {
                continue;
            }
            WeaponModProfile profile = item.profileOf(modStack);
            if (profile == null) {
                continue;
            }
            if (headshot) {
                try {
                    item.onGunHeadshotFor(new GunHeadshotContext(weapon, inst, profile, attacker, victim,
                            true, gunId, null, event));
                } catch (RuntimeException exception) {
                    logHookError("onGunHeadshot", item, inst.group() + ":" + inst.index(), exception);
                }
            }
            try {
                item.onGunKillFor(new GunKillContext(weapon, inst, profile, attacker, victim,
                        headshot, gunId, event));
            } catch (RuntimeException exception) {
                logHookError("onGunKill", item, inst.group() + ":" + inst.index(), exception);
            }
        }
    }

    /** 枪械命中结算 Pre：按开火快照分派 {@code onGunHurtPre}（不读当前主手）。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onGunHurtPre(EntityHurtByGunEvent.Pre event) {
        if (event.getLogicalSide() != LogicalSide.SERVER) {
            return;
        }
        if (!(event.getAttacker() instanceof Player attacker) || attacker.level().isClientSide) {
            return;
        }
        ShotSnapshot snapshot = LAST_SHOT.get(attacker);
        if (snapshot == null) {
            return;
        }
        ResourceLocation gunId = event.getGunId();
        if (gunId == null || !gunId.equals(snapshot.gunId())) {
            return;
        }
        if (attacker.level().getGameTime() - snapshot.gameTime() > MAX_FLIGHT_TICKS) {
            return;
        }
        ItemStack weapon = snapshot.weapon();
        boolean headshot = event.isHeadShot();
        LivingEntity victim = event.getHurtEntity() instanceof LivingEntity living ? living : null;
        for (InstalledWeaponMod inst : snapshot.installed()) {
            ItemStack modStack = inst.stack();
            if (!(modStack.getItem() instanceof WeaponModItem item)) {
                continue;
            }
            WeaponModProfile profile = item.profileOf(modStack);
            if (profile == null) {
                continue;
            }
            try {
                item.onGunHurtPreFor(new GunHurtContext(weapon, inst, profile, attacker, victim,
                        headshot, gunId, event));
            } catch (RuntimeException exception) {
                logHookError("onGunHurtPre", item, inst.group() + ":" + inst.index(), exception);
            }
        }
    }

    /** 持有者击杀目标（LivingDeathEvent）：触发武器为 {@code source.getEntity()} 为 Player 时的主手栈。 */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        Entity sourceEntity = event.getSource().getEntity();
        if (!(sourceEntity instanceof Player attacker) || attacker.level().isClientSide) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        ItemStack weapon = attacker.getMainHandItem();
        List<InstalledWeaponMod> installed = WeaponMods.readInstalled(weapon);
        if (installed.isEmpty()) {
            return;
        }
        for (InstalledWeaponMod inst : installed) {
            ItemStack modStack = inst.stack();
            if (!(modStack.getItem() instanceof WeaponModItem item)) {
                continue;
            }
            WeaponModProfile profile = item.profileOf(modStack);
            if (profile == null) {
                continue;
            }
            try {
                item.onLivingDeathFor(new OwnerKillContext(weapon, inst, profile, attacker, victim, event));
            } catch (RuntimeException exception) {
                logHookError("onLivingDeath", item, inst.group() + ":" + inst.index(), exception);
            }
        }
    }

    /** 持有者造成近战/通用伤害（LivingIncomingDamageEvent，LOW）：解析攻击方后分派 {@code onHurt}。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingHurt(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        LivingEntity attacker = resolveAttacker(event.getSource());
        if (attacker == null || attacker.level().isClientSide) {
            return;
        }
        ItemStack weapon = attacker.getMainHandItem();
        List<InstalledWeaponMod> installed = WeaponMods.readInstalled(weapon);
        if (installed.isEmpty()) {
            return;
        }
        for (InstalledWeaponMod inst : installed) {
            ItemStack modStack = inst.stack();
            if (!(modStack.getItem() instanceof WeaponModItem item)) {
                continue;
            }
            WeaponModProfile profile = item.profileOf(modStack);
            if (profile == null) {
                continue;
            }
            try {
                item.onHurtFor(new OwnerHurtContext(weapon, inst, profile, attacker, victim, event));
            } catch (RuntimeException exception) {
                logHookError("onHurt", item, inst.group() + ":" + inst.index(), exception);
            }
        }
    }

    // ------------------------------------------------------------------ 内部

    @Nullable
    private static ResourceLocation gunIdOf(ItemStack gun) {
        IGun iGun = IGun.getIGunOrNull(gun);
        return iGun == null ? null : iGun.getGunId(gun);
    }

    /**
     * 攻击方解析：{@code source.getEntity()} 是 LivingEntity → 用它；否则看 {@code source.getDirectEntity()}：
     * LivingEntity 本体 / Projectile 的 {@code getOwner()} / OwnableEntity 的 {@code getOwner()}。
     */
    @Nullable
    private static LivingEntity resolveAttacker(@Nullable DamageSource source) {
        if (source == null) {
            return null;
        }
        LivingEntity attacker = resolveFromEntity(source.getEntity());
        if (attacker != null) {
            return attacker;
        }
        return resolveFromEntity(source.getDirectEntity());
    }

    @Nullable
    private static LivingEntity resolveFromEntity(@Nullable Entity entity) {
        if (entity == null) {
            return null;
        }
        if (entity instanceof LivingEntity living) {
            return living;
        }
        if (entity instanceof Projectile projectile) {
            return projectile.getOwner() instanceof LivingEntity owner ? owner : null;
        }
        if (entity instanceof OwnableEntity ownable) {
            Entity owner = ownable.getOwner();
            return owner instanceof LivingEntity living ? living : null;
        }
        return null;
    }

    private static void logHookError(String hook, WeaponModItem item, Object slot, RuntimeException exception) {
        LOGGER.error("tcclib: 改装件特效钩子 {} 执行异常（{}，槽位 {}），已跳过该安装项",
                hook, BuiltInRegistries.ITEM.getKey(item), slot, exception);
    }
}
