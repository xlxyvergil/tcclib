package com.xlxyvergil.tcclib.weapon.api;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.tacz.guns.api.event.common.EntityKillByGunEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * 枪械爆头上下文：非致死走 {@code EntityHurtByGunEvent.Post}（{@code lethal=false}，hurtEvent 非空），
 * 致死走 {@code EntityKillByGunEvent}（{@code lethal=true}，killEvent 非空）。
 * 对应钩子 {@link WeaponModItem#onGunHeadshot}。
 */
public final class GunHeadshotContext implements WeaponModContext {

    private final ItemStack weapon;
    private final InstalledWeaponMod installed;
    private final WeaponModProfile profile;
    private final Player attacker;
    @Nullable
    private final LivingEntity victim;
    private final boolean lethal;
    private final ResourceLocation gunId;
    @Nullable
    private final EntityHurtByGunEvent.Post hurtEvent;
    @Nullable
    private final EntityKillByGunEvent killEvent;

    public GunHeadshotContext(ItemStack weapon, InstalledWeaponMod installed, WeaponModProfile profile,
                              Player attacker, @Nullable LivingEntity victim, boolean lethal,
                              ResourceLocation gunId, @Nullable EntityHurtByGunEvent.Post hurtEvent,
                              @Nullable EntityKillByGunEvent killEvent) {
        this.weapon = Objects.requireNonNull(weapon, "weapon");
        this.installed = Objects.requireNonNull(installed, "installed");
        this.profile = Objects.requireNonNull(profile, "profile");
        this.attacker = Objects.requireNonNull(attacker, "attacker");
        this.victim = victim;
        this.lethal = lethal;
        this.gunId = gunId;
        this.hurtEvent = hurtEvent;
        this.killEvent = killEvent;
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

    public Player attacker() {
        return this.attacker;
    }

    @Nullable
    public LivingEntity victim() {
        return this.victim;
    }

    /** 是否致死一击。 */
    public boolean lethal() {
        return this.lethal;
    }

    public ResourceLocation gunId() {
        return this.gunId;
    }

    /** 非致死爆头时的 {@code Post} 事件；致死时为 {@code null}。 */
    @Nullable
    public EntityHurtByGunEvent.Post hurtEvent() {
        return this.hurtEvent;
    }

    /** 致死爆头时的击杀事件；非致死时为 {@code null}。 */
    @Nullable
    public EntityKillByGunEvent killEvent() {
        return this.killEvent;
    }
}
