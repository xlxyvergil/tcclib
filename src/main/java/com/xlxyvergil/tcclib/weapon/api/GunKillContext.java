package com.xlxyvergil.tcclib.weapon.api;

import com.tacz.guns.api.event.common.EntityKillByGunEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * 枪械击杀上下文（{@code EntityKillByGunEvent}，含爆头击杀）。对应钩子 {@link WeaponModItem#onGunKill}。
 */
public final class GunKillContext implements WeaponModContext {

    private final ItemStack weapon;
    private final InstalledWeaponMod installed;
    private final WeaponModProfile profile;
    private final Player attacker;
    @Nullable
    private final LivingEntity victim;
    private final boolean headshot;
    private final ResourceLocation gunId;
    private final EntityKillByGunEvent event;

    public GunKillContext(ItemStack weapon, InstalledWeaponMod installed, WeaponModProfile profile,
                          Player attacker, @Nullable LivingEntity victim, boolean headshot,
                          ResourceLocation gunId, EntityKillByGunEvent event) {
        this.weapon = Objects.requireNonNull(weapon, "weapon");
        this.installed = Objects.requireNonNull(installed, "installed");
        this.profile = Objects.requireNonNull(profile, "profile");
        this.attacker = Objects.requireNonNull(attacker, "attacker");
        this.victim = victim;
        this.headshot = headshot;
        this.gunId = gunId;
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

    public Player attacker() {
        return this.attacker;
    }

    /** 被击杀实体（= {@code event.getKilledEntity()}）。 */
    @Nullable
    public LivingEntity victim() {
        return this.victim;
    }

    /** 是否爆头击杀。 */
    public boolean headshot() {
        return this.headshot;
    }

    public ResourceLocation gunId() {
        return this.gunId;
    }

    public EntityKillByGunEvent event() {
        return this.event;
    }
}
