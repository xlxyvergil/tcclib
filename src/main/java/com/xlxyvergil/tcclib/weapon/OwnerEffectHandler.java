package com.xlxyvergil.tcclib.weapon;

import com.mojang.logging.LogUtils;
import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.tcclib.weapon.api.OwnerHurtContext;
import com.xlxyvergil.tcclib.weapon.api.OwnerKillContext;
import com.xlxyvergil.tcclib.weapon.api.WeaponModItem;
import com.xlxyvergil.tcclib.weapon.api.WeaponModProfile;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 通用持有者效果分派（不依赖任何枪械模组）：
 * 持有者击杀目标触发 {@code onLivingDeath}，持有者造成近战/通用伤害触发 {@code onHurt}。
 * 由 Tcclib 构造器无条件注册；枪械事件分派仍留在 {@link WeaponModEffectHandler}，仅在检测到 TaCZ 时注册。
 */
public final class OwnerEffectHandler {

    private static final Logger LOGGER = LogUtils.getLogger();

    private OwnerEffectHandler() {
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

    /** 持有者造成近战/通用伤害（LivingHurtEvent，LOW）：解析攻击方后分派 {@code onHurt}。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingHurt(LivingHurtEvent event) {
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
                hook, ForgeRegistries.ITEMS.getKey(item), slot, exception);
    }
}
