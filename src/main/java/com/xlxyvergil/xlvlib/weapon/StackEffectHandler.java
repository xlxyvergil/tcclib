package com.xlxyvergil.xlvlib.weapon;

import com.xlxyvergil.xlvlib.effect.StackEffectMarker;
import com.xlxyvergil.xlvlib.effect.StackEffectDefinitions;
import com.xlxyvergil.xlvlib.effect.StackEffectPreflight;
import com.xlxyvergil.xlvlib.fusion.FusionData;
import com.xlxyvergil.xlvlib.util.GunTypeChecker;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMod;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Server-side application of content-owned, rank-specific native effects. */
@Mod.EventBusSubscriber(modid = "xlvlib", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class StackEffectHandler {
    private static final Set<String> TRIGGERS = Set.of("owner_kill", "melee_kill", "owner_hurt", "melee_hurt", "on_headshot", "on_gun_kill", "on_headshot_kill");
    private static final Logger LOGGER = LoggerFactory.getLogger(StackEffectHandler.class);
    private static final Set<String> DIAGNOSTICS = new HashSet<>();
    private record Problem(int index, String reason) { }
    private record Decoded(List<StackEffectDefinitions.Entry> entries, List<Problem> problems) { }
    private static final ItemVariantDatapackSource.Field<Decoded> FIELD = (raw, max) -> {
        List<Problem> problems = new ArrayList<>();
        var entries = StackEffectDefinitions.parseEntries(raw, max, TRIGGERS::contains,
                (index, reason) -> problems.add(new Problem(index, reason)));
        return new Decoded(entries, List.copyOf(problems));
    };
    private StackEffectHandler() { }

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        apply(player, "owner_kill");
        if (GunTypeChecker.isHoldingMeleeWeapon(player)) apply(player, "melee_kill");
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide || event.getAmount() <= 0) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        apply(player, "owner_hurt");
        if (GunTypeChecker.isHoldingMeleeWeapon(player)) apply(player, "melee_hurt");
    }

    private static void apply(ServerPlayer player, String trigger) {
        for (InstalledWeaponMod installed : WeaponMods.readInstalled(player.getMainHandItem())) {
            applyCard(player, installed.stack(), trigger);
        }
    }

    public static void applyCard(ServerPlayer player, ItemStack card, String trigger) {
        if (player == null || player.level().isClientSide || card == null || card.isEmpty() || trigger == null) return;
        ResourceLocation variant = WeaponModNbt.readVariantId(card);
        if (variant == null) return;
        Decoded decoded = ItemVariantDatapackSource.field(variant, FIELD);
        if (decoded == null) return;
        for (Problem problem : decoded.problems()) diagnose(variant, problem.index(), problem.reason());
        if (decoded.entries().isEmpty()) return;
        var fusion = FusionData.from(card);
        if (fusion.level() < 0 || fusion.level() > fusion.maxLevel()) return;
        for (var entry : decoded.entries()) {
            if (!trigger.equals(entry.definition().trigger())) continue;
            applySpec(player, variant, entry, fusion.level());
        }
    }

    private static void applySpec(ServerPlayer player, ResourceLocation variant, StackEffectDefinitions.Entry entry, int rank) {
        var definition = entry.definition();
        StackEffectPreflight.Resolved<MobEffect> resolved;
        MobEffectInstance instance;
        try {
            resolved = StackEffectPreflight.resolve(definition, rank, StackEffectHandler::resolve);
            MobEffectInstance old = player.getEffect(resolved.selected());
            int amplifier = StackEffectPreflight.nextAmplifier(old == null ? null : old.getAmplifier(), definition.maxStacks());
            instance = new MobEffectInstance(resolved.selected(), definition.durationTicks(), amplifier,
                    false, !definition.hidden(), !definition.hidden());
            ((StackEffectMarker) (Object) instance).xlvlib$setStackEffect(true);
        } catch (IllegalArgumentException ex) {
            diagnose(variant, entry.index(), ex.getMessage());
            return;
        }
        // Only mutate after the complete mapping, legacy list and replacement are ready.
        List<MobEffect> mapped = resolved.mapped();
        List<MobEffect> legacy = resolved.legacy();
        MobEffect selected = resolved.selected();
        for (MobEffect effect : mapped) if (effect != selected) player.removeEffect(effect);
        for (MobEffect effect : legacy) player.removeEffect(effect);
        player.removeEffect(selected);
        player.addEffect(instance);
    }

    private static MobEffect resolve(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        MobEffect effect = key == null || !ForgeRegistries.MOB_EFFECTS.containsKey(key) ? null : ForgeRegistries.MOB_EFFECTS.getValue(key);
        if (effect == null) throw new IllegalArgumentException("unknown effect " + id);
        return effect;
    }

    private static synchronized void diagnose(ResourceLocation variant, int index, String reason) {
        String id = variant.toString();
        if (id.length() > 192) id = id.substring(0, 192);
        String message = id + " " + StackEffectDefinitions.KEY + (index < 0 ? "" : "[" + index + "]") + ": " + reason;
        if (message.length() > 512) message = message.substring(0, 512);
        if (DIAGNOSTICS.size() < 256 && DIAGNOSTICS.add(message)) LOGGER.warn("Invalid stack effect definition: {}", message);
    }
}
