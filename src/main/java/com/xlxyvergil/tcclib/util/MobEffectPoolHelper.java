package com.xlxyvergil.tcclib.util;

import com.xlxyvergil.tcclib.config.LibConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 运行时枚举全部注册效果（{@link BuiltInRegistries#MOB_EFFECT}），按 {@link MobEffectCategory}
 * 严格分为正面 / 负面 / 中性三类池。
 *
 * <p><b>两张黑名单各自只作用于自己的池</b>：
 * {@code golden_buff_blacklist.effects}（黄金系列，正面池，见 {@link LibConfig#goldenBeneficialBuffBlacklist()}）、
 * {@code discipline_buff_blacklist.effects}（戒律系列，负面池，见
 * {@link LibConfig#disciplineHarmfulBuffBlacklist()}）。命中黑名单的效果不会被随机抽到。</p>
 *
 * <p><b>为什么这两张表在库而不是在内容模组</b>：黑名单里排除的是本库自己注册的效果
 * （天火流血、气息遮蔽），过滤的也是本库维护的效果池；表跟着池走，拆分后效果归属哪一边都不必改消费方。</p>
 *
 * <p>每次抽取都现读配置并现场解析成 {@link ResourceLocation} 集合：条目数量级只有个位数到几十，
 * 而抽取本身发生在攻击/受击路径上（黄金系列每次命中抽一次），缓存收益不足以抵掉「配置重载后缓存失效」的复杂度。
 * 解析失败的条目直接跳过，不抛异常——配置里写错一个 id 不应该让战斗逻辑中断。</p>
 */
public final class MobEffectPoolHelper {

    private MobEffectPoolHelper() {
    }

    public static List<MobEffect> getAllBeneficialEffects() {
        return BuiltInRegistries.MOB_EFFECT.stream()
                .filter(effect -> effect.getCategory() == MobEffectCategory.BENEFICIAL)
                .toList();
    }

    public static List<MobEffect> getAllHarmfulEffects() {
        return BuiltInRegistries.MOB_EFFECT.stream()
                .filter(effect -> effect.getCategory() == MobEffectCategory.HARMFUL)
                .toList();
    }

    public static List<MobEffect> getAllNeutralEffects() {
        return BuiltInRegistries.MOB_EFFECT.stream()
                .filter(effect -> effect.getCategory() == MobEffectCategory.NEUTRAL)
                .toList();
    }

    /** 正面效果池（已过滤 {@code golden_buff_blacklist}）。 */
    private static List<MobEffect> getAllowedBeneficialEffects() {
        Set<ResourceLocation> blacklist = parseBlacklist(LibConfig.goldenBeneficialBuffBlacklist());
        return BuiltInRegistries.MOB_EFFECT.stream()
                .filter(effect -> effect.getCategory() == MobEffectCategory.BENEFICIAL)
                .filter(effect -> !blacklist.contains(BuiltInRegistries.MOB_EFFECT.getKey(effect)))
                .toList();
    }

    /** 从正面池（含黑名单过滤）随机抽 1 个效果，池为空返回 null。 */
    @Nullable
    public static MobEffect randomBeneficial(RandomSource random) {
        List<MobEffect> pool = getAllowedBeneficialEffects();
        return pool.isEmpty() ? null : pool.get(random.nextInt(pool.size()));
    }

    /** 负面效果池（已过滤 {@code discipline_buff_blacklist}）。 */
    private static List<MobEffect> getAllowedHarmfulEffects() {
        Set<ResourceLocation> blacklist = parseBlacklist(LibConfig.disciplineHarmfulBuffBlacklist());
        return BuiltInRegistries.MOB_EFFECT.stream()
                .filter(effect -> effect.getCategory() == MobEffectCategory.HARMFUL)
                .filter(effect -> !blacklist.contains(BuiltInRegistries.MOB_EFFECT.getKey(effect)))
                .toList();
    }

    /** 从负面池（含黑名单过滤）随机抽 1 个效果，池为空返回 null。 */
    @Nullable
    public static MobEffect randomHarmful(RandomSource random) {
        List<MobEffect> pool = getAllowedHarmfulEffects();
        return pool.isEmpty() ? null : pool.get(random.nextInt(pool.size()));
    }

    /**
     * 把配置里的效果名解析成 {@link ResourceLocation} 集合。
     *
     * <p>空条目与非法 id 一律跳过；条目不需要写命名空间也能解析成 {@code minecraft:} 前缀
     * （{@link ResourceLocation#tryParse(String)} 的语义），与旧工程一致。</p>
     */
    private static Set<ResourceLocation> parseBlacklist(List<String> ids) {
        if (ids.isEmpty()) {
            return Set.of();
        }
        Set<ResourceLocation> set = new HashSet<>(ids.size() * 2);
        for (String id : ids) {
            if (id == null || id.isBlank()) {
                continue;
            }
            ResourceLocation location = ResourceLocation.tryParse(id.trim());
            if (location != null) {
                set.add(location);
            }
        }
        return set;
    }

    /**
     * 向目标施加效果（隐藏粒子）。
     */
    public static void applyEffect(LivingEntity target, MobEffect effect, int durationTicks, int amplifier, @Nullable LivingEntity source) {
        if (target == null || effect == null) {
            return;
        }
        target.addEffect(new MobEffectInstance(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect),
                durationTicks, amplifier, false, false, true), source);
    }
}
