package com.xlxyvergil.tcclib.weapon.api;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.Objects;

/**
 * 持有者（攻击方）造成近战/通用伤害的上下文（NeoForge 1.21.1 {@code LivingIncomingDamageEvent}，即旧的 LivingHurtEvent）。
 * 对应钩子 {@link WeaponModItem#onHurt}。
 */
public final class OwnerHurtContext implements WeaponModContext {

    private final ItemStack weapon;
    private final InstalledWeaponMod installed;
    private final WeaponModProfile profile;
    private final LivingEntity attacker;
    private final LivingEntity victim;
    private final LivingIncomingDamageEvent event;

    public OwnerHurtContext(ItemStack weapon, InstalledWeaponMod installed, WeaponModProfile profile,
                            LivingEntity attacker, LivingEntity victim, LivingIncomingDamageEvent event) {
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

    /** 已解析出的攻击方（本体 / 弹射物主人 / 可拥有者主人）。 */
    public LivingEntity attacker() {
        return this.attacker;
    }

    /** 受伤实体（= {@code event.getEntity()}）。 */
    public LivingEntity victim() {
        return this.victim;
    }

    public LivingIncomingDamageEvent event() {
        return this.event;
    }

    /** 当前伤害值。 */
    public float amount() {
        return this.event.getAmount();
    }

    public void setAmount(float amount) {
        this.event.setAmount(amount);
    }

    /** 等价于 {@code setAmount((float)(amount() * factor))}。 */
    public void multiplyAmount(double factor) {
        this.setAmount((float) (this.amount() * factor));
    }
}
