package com.xlxyvergil.tcclib.weapon.api;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * 枪械命中结算上下文（{@code EntityHurtByGunEvent.Pre}，服务端；由开火快照分派）。
 * 对应钩子 {@link WeaponModItem#onGunHurtPre}。
 */
public final class GunHurtContext implements WeaponModContext {

    private final ItemStack weapon;
    private final InstalledWeaponMod installed;
    private final WeaponModProfile profile;
    private final Player attacker;
    @Nullable
    private final LivingEntity victim;
    private final boolean headshot;
    private final ResourceLocation gunId;
    private final EntityHurtByGunEvent.Pre event;

    public GunHurtContext(ItemStack weapon, InstalledWeaponMod installed, WeaponModProfile profile,
                          Player attacker, @Nullable LivingEntity victim, boolean headshot,
                          ResourceLocation gunId, EntityHurtByGunEvent.Pre event) {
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

    /** 被命中实体（= {@code event.getHurtEntity()}）。 */
    @Nullable
    public LivingEntity victim() {
        return this.victim;
    }

    public boolean headshot() {
        return this.headshot;
    }

    public ResourceLocation gunId() {
        return this.gunId;
    }

    public EntityHurtByGunEvent.Pre event() {
        return this.event;
    }

    /** 本次命中结算的基础伤害。 */
    public float baseAmount() {
        return this.event.getBaseAmount();
    }

    public void setBaseAmount(float amount) {
        this.event.setBaseAmount(amount);
    }

    /** 等价于 {@code setBaseAmount((float)(baseAmount() * factor))}。 */
    public void multiplyBaseAmount(double factor) {
        this.setBaseAmount((float) (this.baseAmount() * factor));
    }
}
