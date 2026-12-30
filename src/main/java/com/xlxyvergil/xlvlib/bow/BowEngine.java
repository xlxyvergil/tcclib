package com.xlxyvergil.xlvlib.bow;

import com.xlxyvergil.xlvlib.effect.TriggeredEffects;
import com.xlxyvergil.xlvlib.fusion.FusionData;
import com.xlxyvergil.xlvlib.weapon.WeaponModNbt;
import com.xlxyvergil.xlvlib.weapon.WeaponMods;
import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMod;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import com.xlxyvergil.xlvlib.attribute.LibAttributes;
import net.minecraft.world.entity.ai.attributes.Attribute;

/** Neutral provider and hit-callback registry. Invocation must occur on the game thread. */
public final class BowEngine {
    private static final CopyOnWriteArrayList<BowContracts.SnapshotProvider<ItemStack>> PROVIDERS = new CopyOnWriteArrayList<>();
    private static final CopyOnWriteArrayList<BowContracts.HitCallback> HIT_CALLBACKS = new CopyOnWriteArrayList<>();
    private static final CopyOnWriteArrayList<BowContracts.CritCallback> CRIT_CALLBACKS = new CopyOnWriteArrayList<>();
    private static final CopyOnWriteArrayList<BowContracts.DamageModifier> DAMAGE_MODIFIERS = new CopyOnWriteArrayList<>();
    private static final Set<String> HIT_TRIGGER_TYPES = ConcurrentHashMap.newKeySet();
    private static final Set<String> HEADSHOT_TRIGGER_TYPES = ConcurrentHashMap.newKeySet();

    private BowEngine() { }

    public static void addProvider(BowContracts.SnapshotProvider<ItemStack> provider) {
        PROVIDERS.addIfAbsent(Objects.requireNonNull(provider));
    }

    public static void addHitCallback(BowContracts.HitCallback callback) {
        HIT_CALLBACKS.addIfAbsent(Objects.requireNonNull(callback));
    }

    public static void addCritCallback(BowContracts.CritCallback callback) {
        CRIT_CALLBACKS.addIfAbsent(Objects.requireNonNull(callback));
    }

    public static void addDamageModifier(BowContracts.DamageModifier modifier) {
        DAMAGE_MODIFIERS.addIfAbsent(Objects.requireNonNull(modifier));
    }

    /**
     * Marks an already registered {@link TriggeredEffects} type as fired by the bow/crossbow engine on
     * every successful server-side arrow hit (a headshot is also a hit). Content mods register their
     * own exclusive type via {@link TriggeredEffects#registerType(String, net.minecraft.network.chat.Component)}
     * and assign it to exactly one bow trigger category by calling this or
     * {@link #registerHeadshotTriggerType(String)} during mod construction; the engine stays card- and
     * effect-agnostic.
     */
    public static void registerHitTriggerType(String typeId) {
        if (!TriggeredEffects.isRegisteredType(typeId)) {
            throw new IllegalArgumentException("trigger type is not registered: " + typeId);
        }
        if (HEADSHOT_TRIGGER_TYPES.contains(typeId)) {
            throw new IllegalStateException("trigger type already registered for bow headshot: " + typeId);
        }
        HIT_TRIGGER_TYPES.add(typeId);
    }

    /**
     * Marks an already registered {@link TriggeredEffects} type as fired by the bow/crossbow engine on a
     * successful server-side arrow headshot only. See {@link #registerHitTriggerType(String)} for the
     * every-hit category; a type belongs to one category. The engine stays card- and effect-agnostic.
     */
    public static void registerHeadshotTriggerType(String typeId) {
        if (!TriggeredEffects.isRegisteredType(typeId)) {
            throw new IllegalArgumentException("trigger type is not registered: " + typeId);
        }
        if (HIT_TRIGGER_TYPES.contains(typeId)) {
            throw new IllegalStateException("trigger type already registered for bow hit: " + typeId);
        }
        HEADSHOT_TRIGGER_TYPES.add(typeId);
    }

    /** Persist only source identity: weapon item type, installed slot, variant, definition and trigger type.
     * Two same-item weapons with the same installed source are intentionally equivalent; no weapon UUID is added. */
    static net.minecraft.nbt.CompoundTag captureSources(ItemStack firingWeapon) {
        net.minecraft.nbt.CompoundTag result = new net.minecraft.nbt.CompoundTag();
        result.putString("Weapon", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(firingWeapon.getItem()).toString());
        net.minecraft.nbt.ListTag sources = new net.minecraft.nbt.ListTag();
        for (InstalledWeaponMod installed : WeaponMods.readInstalled(firingWeapon)) {
            ResourceLocation variant = WeaponModNbt.readVariantId(installed.stack());
            if (variant == null) continue;
            for (TriggeredEffects.Definition definition : TriggeredEffects.resolve(variant).definitions()) {
                boolean headshot = HEADSHOT_TRIGGER_TYPES.contains(definition.typeId());
                if (!headshot && !HIT_TRIGGER_TYPES.contains(definition.typeId())) continue;
                if (sources.size() >= 32) break;
                net.minecraft.nbt.CompoundTag source = new net.minecraft.nbt.CompoundTag();
                source.putString("Group", installed.group().toString());
                source.putInt("Index", installed.index());
                source.putString("Variant", variant.toString());
                source.putString("Definition", definition.id().toString());
                source.putString("Type", definition.typeId());
                source.putBoolean("HeadshotOnly", headshot);
                sources.add(source);
            }
        }
        result.put("Sources", sources);
        return result;
    }

    static void applyCurrentSources(net.minecraft.nbt.CompoundTag shot, LivingEntity shooter, boolean headshot) {
        if (shot == null || shooter == null || shooter.level().isClientSide) return;
        String itemId = shot.getString("Weapon");
        net.minecraft.nbt.ListTag sources = shot.getList("Sources", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(32, sources.size()); i++) {
            net.minecraft.nbt.CompoundTag entry = sources.getCompound(i);
            if (!entry.contains("Index", net.minecraft.nbt.Tag.TAG_INT)) continue;
            BowTriggerSelection.Source source = new BowTriggerSelection.Source(entry.getString("Group"), entry.getInt("Index"),
                    entry.getString("Variant"), entry.getString("Definition"), entry.getString("Type"), entry.getBoolean("HeadshotOnly"));
            if (!applyCurrentSource(shooter.getMainHandItem(), itemId, source, shooter, headshot)) {
                applyCurrentSource(shooter.getOffhandItem(), itemId, source, shooter, headshot);
            }
        }
    }

    private static boolean applyCurrentSource(ItemStack weapon, String itemId, BowTriggerSelection.Source source,
                                              LivingEntity shooter, boolean headshot) {
        if (weapon == null || weapon.isEmpty() || !BowTriggerSelection.matchesItem(itemId, net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(weapon.getItem()).toString())) return false;
        for (InstalledWeaponMod installed : WeaponMods.readInstalled(weapon)) {
            ItemStack card = installed.stack();
            ResourceLocation variant = WeaponModNbt.readVariantId(card);
            if (variant == null) continue;
            for (TriggeredEffects.Definition definition : TriggeredEffects.resolve(variant).definitions()) {
                if (!BowTriggerSelection.matches(source, installed.group().toString(), installed.index(), variant.toString(),
                        definition.id().toString(), definition.typeId(), headshot)) continue;
                int rank = FusionData.from(card).level();
                TriggeredEffects.applyEffect(shooter, definition.effectId(),
                        BowTriggerSelection.currentAmplifier(definition.baseLevel(), definition.levelsPerRank(), rank),
                        TriggeredEffects.durationTicks(definition));
                return true;
            }
        }
        return false;
    }

    private static double attribute(LivingEntity shooter, Attribute attribute, double fallback) {
        return shooter != null && shooter.getAttribute(attribute) != null ? shooter.getAttributeValue(attribute) : fallback;
    }

    /** First non-null provider wins; synced attributes are snapshotted once per shot. */
    public static BowContracts.Snapshot resolve(ItemStack firingWeapon, LivingEntity shooter) {
        if (firingWeapon == null || shooter == null) return null;
        BowContracts.Snapshot s = null;
        for (BowContracts.SnapshotProvider<ItemStack> provider : PROVIDERS) {
            BowContracts.Snapshot candidate = BowSnapshotData.sanitize(provider.resolve(firingWeapon, shooter.getUUID()));
            if (candidate != null && shooter.getUUID().equals(candidate.shooter())) { s = candidate; break; }
        }
        if (s == null) s = new BowContracts.Snapshot(shooter.getUUID(), 0, 0, 0, 0, 0, 0, java.util.Map.of());
        return BowSnapshotData.sanitize(new BowContracts.Snapshot(s.shooter(), s.damageBonus(),
                s.projectileSpeedBonus() + attribute(shooter, LibAttributes.BOW_PROJECTILE_SPEED.get(), 1) - 1,
                s.drawSpeedBonus() + attribute(shooter, LibAttributes.BOW_DRAW_SPEED.get(), 1) - 1,
                s.extraArrows(), s.penetration() + attribute(shooter, LibAttributes.BOW_PIERCE.get(), 0),
                s.headshotBonus() + attribute(shooter, LibAttributes.BOW_HEADSHOT_DAMAGE.get(), 0),
                s.extras()));
    }

    public static double drawSpeed(ItemStack weapon, LivingEntity shooter) {
        BowContracts.Snapshot snapshot = resolve(weapon, shooter);
        return snapshot == null ? 1.0 : Math.max(0.05, 1.0 + snapshot.drawSpeedBonus());
    }

    public static int scaledBowTicks(int ticks, ItemStack weapon, LivingEntity shooter) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0, Math.floor(ticks * drawSpeed(weapon, shooter))));
    }

    public static int crossbowChargeTicks(ItemStack weapon, LivingEntity shooter) {
        return BowMath.chargeTicks(net.minecraft.world.item.CrossbowItem.getChargeDuration(weapon), drawSpeed(weapon, shooter));
    }

    public static void notifyHit(BowContracts.Snapshot snapshot, BowContracts.Hit hit, LivingEntity shooter) {
        if (snapshot == null || hit == null) return;
        for (BowContracts.HitCallback callback : HIT_CALLBACKS) callback.onHit(snapshot, hit, shooter);
    }

    public static double applyDamageModifiers(BowContracts.Snapshot snapshot, BowContracts.Hit hit,
                                              AbstractArrow arrow, LivingEntity shooter, Entity target, double factor) {
        if (snapshot == null || hit == null) return factor;
        double current = factor;
        for (BowContracts.DamageModifier modifier : DAMAGE_MODIFIERS) {
            double next = modifier.apply(snapshot, hit, arrow, shooter, target, current);
            if (Double.isFinite(next)) current = next;
        }
        return current;
    }

    public static double modifyCritChance(BowContracts.Snapshot snapshot, BowContracts.Hit hit, double baseChance, double currentChance) {
        if (snapshot == null || hit == null) return currentChance;
        double current = currentChance;
        for (BowContracts.CritCallback callback : CRIT_CALLBACKS) {
            double next = callback.chance(snapshot, hit, baseChance, current);
            if (Double.isFinite(next)) current = next;
        }
        return current;
    }
}
