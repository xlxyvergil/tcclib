package com.xlxyvergil.tcclib.weapon.api;

import com.tacz.guns.api.event.common.GunFireEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;

/**
 * 开火上下文（TACZ {@link GunFireEvent}，服务端、扣弹前）。对应钩子 {@link WeaponModItem#onGunFire}。
 */
public final class GunFireContext implements WeaponModContext {

    private final ItemStack weapon;
    private final InstalledWeaponMod installed;
    private final WeaponModProfile profile;
    private final LivingEntity shooter;
    private final GunFireEvent event;

    public GunFireContext(ItemStack weapon, InstalledWeaponMod installed, WeaponModProfile profile,
                          LivingEntity shooter, GunFireEvent event) {
        this.weapon = Objects.requireNonNull(weapon, "weapon");
        this.installed = Objects.requireNonNull(installed, "installed");
        this.profile = Objects.requireNonNull(profile, "profile");
        this.shooter = shooter;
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

    /** 开火者（{@code event.getShooter()}）。 */
    public LivingEntity shooter() {
        return this.shooter;
    }

    /** 原始 TACZ 事件。 */
    public GunFireEvent event() {
        return this.event;
    }

    /** 开火枪栈（= {@code event.getGunItemStack()}）。 */
    public ItemStack gunStack() {
        return this.event.getGunItemStack();
    }
}
