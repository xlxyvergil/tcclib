package com.xlxyvergil.tcclib.weapon.api;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

import java.util.Objects;

/**
 * 持有者（攻击方）击杀目标的上下文（{@code LivingDeathEvent}，攻击方来自
 * {@code event.getSource().getEntity()}）。对应钩子 {@link WeaponModItem#onLivingDeath}。
 */
public final class OwnerKillContext implements WeaponModContext {

    private final ItemStack weapon;
    private final InstalledWeaponMod installed;
    private final WeaponModProfile profile;
    private final LivingEntity attacker;
    private final LivingEntity victim;
    private final LivingDeathEvent event;

    public OwnerKillContext(ItemStack weapon, InstalledWeaponMod installed, WeaponModProfile profile,
                            LivingEntity attacker, LivingEntity victim, LivingDeathEvent event) {
        this.weapon = Objects.requireNonNull(weapon, "weapon");
        this.installed = Objects.requireNonNull(installed, "installed");
        this.profile = Objects.requireNonNull(profile, "profile");
        this.attacker = Objects.requireNonNull(attacker, "attacker");
        this.victim = Objects.requireNonNull(victim, "victim");
        this.event = Objects.requireNonNull(event, "event");
    }

    @Override
    public ItemStack weapon() {
        return this.weapon;
    }

    @Override
    public InstalledWeaponMod installed() {
        return this.installed;
    }

    @Override
    public WeaponModProfile profile() {
        return this.profile;
    }

    public LivingEntity attacker() {
        return this.attacker;
    }

    /** 死亡实体（= {@code event.getEntity()}）。 */
    public LivingEntity victim() {
        return this.victim;
    }

    public LivingDeathEvent event() {
        return this.event;
    }
}
