package com.xlxyvergil.xlvlib.weapon;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.xlvlib.fusion.FusionData;
import com.xlxyvergil.xlvlib.util.GunTypeChecker;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMod;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 通用 JSON 驱动的可叠层药水效果：内容模组只需注册 MobEffect 与属性模板，
 * 并在任意武器改装件 JSON 顶层写 {@code xlvlib_stack_effects} 数组即可。
 *
 * <p>每条：{@code trigger}(melee_kill / owner_kill / melee_hurt / owner_hurt /
 * on_headshot / on_gun_kill / on_headshot_kill)、
 * {@code effect}、{@code duration_seconds}、{@code max_stacks}、
 * {@code per_rank}[每级每层 amplifier 单位数]，可选 {@code hidden}。
 * amplifier = 单位数 × 层数 − 1，层数由当前效果 amplifier 反推后 +1 并封顶。</p>
 *
 * <p>枪械触发（on_headshot / on_gun_kill / on_headshot_kill）由可选 TaCZ 接入的
 * {@code TaczWeaponModItem} 桥按安装项分派到 {@link #applyCard(ServerPlayer, ItemStack, String)}，
 * 每个安装项只扫描自身卡牌堆，不会重复遍历整把武器；其余触发由本类事件订阅处理。</p>
 */
@EventBusSubscriber(modid = "xlvlib")
public final class StackEffectHandler {
    private StackEffectHandler() { }

    @SubscribeEvent
    public static void onKill(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        apply(player, "owner_kill");
        if (GunTypeChecker.isHoldingMeleeWeapon(player)) apply(player, "melee_kill");
    }

    @SubscribeEvent
    public static void onHurt(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide || event.getAmount() <= 0) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        apply(player, "owner_hurt");
        if (GunTypeChecker.isHoldingMeleeWeapon(player)) apply(player, "melee_hurt");
    }

    private static void apply(ServerPlayer player, String trigger) {
        ItemStack weapon = player.getMainHandItem();
        for (InstalledWeaponMod installed : WeaponMods.readInstalled(weapon)) {
            applyCard(player, installed.stack(), trigger);
        }
    }

    /**
     * 对单个已安装卡牌堆施加匹配 {@code xlvlib_stack_effects} 的条目（仅服务端生效）。
     * 枪械触发由 {@code TaczWeaponModItem} 的桥按安装项逐个调用，只扫描传入的这张卡牌；
     * {@code apply} 复用本方法处理近战与持有者触发。
     */
    public static void applyCard(ServerPlayer player, ItemStack card, String trigger) {
        if (player == null || player.level().isClientSide) return;
        if (card == null || card.isEmpty() || trigger == null) return;
        ResourceLocation variant = WeaponModNbt.readVariantId(card);
        if (variant == null) return;
        JsonObject raw = ItemVariantDatapackSource.findRawJson(variant);
        if (raw == null || !raw.has("xlvlib_stack_effects") || !raw.get("xlvlib_stack_effects").isJsonArray()) return;
        FusionData fusion = FusionData.from(card);
        int rank = fusion.level();
        if (rank < 0 || rank > fusion.maxLevel()) return;
        for (JsonElement entry : raw.getAsJsonArray("xlvlib_stack_effects")) {
            if (entry == null || !entry.isJsonObject()) continue;
            JsonObject spec = entry.getAsJsonObject();
            if (trigger.equals(text(spec.get("trigger")))) applySpec(player, spec, rank, fusion.maxLevel());
        }
    }

    private static void applySpec(ServerPlayer player, JsonObject spec, int rank, int maxLevel) {
        String effectId = text(spec.get("effect"));
        ResourceLocation effectKey = effectId == null || effectId.isBlank() ? null : ResourceLocation.tryParse(effectId);
        if (effectKey == null) return;
        MobEffect rawEffect = BuiltInRegistries.MOB_EFFECT.get(effectKey);
        if (rawEffect == null) return;
        Holder<MobEffect> effect = BuiltInRegistries.MOB_EFFECT.wrapAsHolder(rawEffect);
        double unitsValue = at(spec.get("per_rank"), rank, maxLevel);
        double stacksValue = number(spec.get("max_stacks"));
        double seconds = number(spec.get("duration_seconds"));
        if (!(unitsValue >= 1 && unitsValue == Math.floor(unitsValue) && unitsValue <= 1_000_000)) return;
        if (!(stacksValue >= 1 && stacksValue <= Integer.MAX_VALUE && stacksValue == Math.floor(stacksValue))) return;
        if (!(seconds > 0 && seconds <= Integer.MAX_VALUE / 20.0)) return;
        int units = (int) unitsValue;
        long durationTicks = (long) Math.ceil(seconds * 20);
        if (durationTicks > Integer.MAX_VALUE) return;
        MobEffectInstance old = player.getEffect(effect);
        int current = old == null ? 0 : StackMath.stacksFromAmplifier(old.getAmplifier(), units);
        int stacks = Math.min((int) stacksValue, current + 1);
        if (stacks <= 0 || (long) units * stacks > Integer.MAX_VALUE) return;
        boolean hidden = bool(spec.get("hidden"));
        player.removeEffect(effect);
        player.addEffect(new MobEffectInstance(effect, (int) durationTicks,
                StackMath.amplifierFor(units, stacks), false, !hidden, !hidden));
    }

    /** 叠层药水的纯计算：amplifier + 1 = 每层单位数 × 层数。 */
    static final class StackMath {
        private StackMath() { }

        static int stacksFromAmplifier(int amplifier, int units) {
            return units <= 0 ? 0 : Math.max(0, (amplifier + 1) / units);
        }

        static int amplifierFor(int units, int stacks) {
            return units * stacks - 1;
        }
    }

    private static double at(JsonElement element, int rank, int maxLevel) {
        if (element == null || !element.isJsonArray()) return 0;
        JsonArray array = element.getAsJsonArray();
        if (maxLevel < 0 || array.size() != (long) maxLevel + 1 || rank >= array.size()) return 0;
        for (JsonElement value : array) if (!validNumber(value)) return 0;
        return number(array.get(rank));
    }

    private static boolean validNumber(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                && Double.isFinite(value.getAsDouble()) && value.getAsDouble() >= 0;
    }
    private static double number(JsonElement value) { return validNumber(value) ? value.getAsDouble() : 0; }
    private static String text(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? value.getAsString() : null;
    }
    private static boolean bool(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean() && value.getAsBoolean();
    }
}
