package com.xlxyvergil.tcclib.util;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.core.registries.BuiltInRegistries;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 「全属性加成」时要跳过的属性清单（旧工程的 {@code attribute_bonus_blacklist.attributes}）。
 *
 * <p><b>解决的问题：</b>有些饰品给「所有属性」加一档加成，直接把本库的
 * {@code applyAllAttributesModifier} 跑一遍全部已注册属性；但 {@code generic.max_health}、
 * {@code generic.movement_speed}、{@code generic.follow_range} 这类属性被全属性加成顺手拉一遍，
 * 轻则数值失衡（移速、生命上限翻倍），重则把 {@code max_health} 加上去后血量不同步、
 * 卸下时掉血。所以需要一个「点名跳过的属性」清单。</p>
 *
 * <p><b>两种写法都认：</b>配置里既可以写全限定名 {@code minecraft:generic.attack_damage}，
 * 也可以写裸 path {@code generic.attack_damage}。内部把每条目拆成「全名 + path」两份存，
 * 判定时同时比 {@link ResourceLocation#toString()} 与 {@link ResourceLocation#getPath()}，
 * 因此手写配置少打命名空间不会静默失效。统一转小写同理（属性 path 规范上就是小写）。</p>
 *
 * <p><b>为什么也按 provider 分开存：</b>各内容模组各自一份配置，互不覆盖——
 * 拆分后多个内容模组各有自己的黑名单，库不能读它们的配置类，只能接收上报再合并。
 * 合并规则是<b>并集</b>：任何一方点名跳过，这条属性就跳过（黑名单天然是「多重保护」语义，
 * 取交集会让某个模组以为自己排除了、实际没有）。</p>
 */
public final class LibAttributeBonus {

    /** 本库自己那份清单的 provider 键。 */
    private static final String OWN_PROVIDER = "tcclib";

    /** provider modid → 该 provider 推来的原始属性名清单。 */
    private static final Map<String, List<String>> PROVIDER_LISTS = new LinkedHashMap<>();

    /** 归一化之后的判定集合：同时含全限定名与裸 path，均小写。空集是合法状态（= 不排除任何属性）。 */
    private static volatile Set<String> blacklist = Set.of();

    private LibAttributeBonus() {
    }

    /**
     * 该属性是否在全属性加成里被排除。
     *
     * <p>判定路径无锁（只读 volatile 快照），因为它会在「遍历所有已注册属性」的循环里被调用几十次。</p>
     *
     * <p>本库自己的清单由 {@code LibConfig} 在配置注入/同步时推过来（{@link #setOwn(List)}）；
     * 这里不做「用时现读」，因为遍历所有属性时每次读配置会让判定成本随属性数量线性放大，
     * 而清单只在重载时变化。</p>
     *
     * @param attribute 目标属性；{@code null} 或未注册时返回 {@code false}（没登记就没有名字可比）
     */
    public static boolean isBlacklisted(@Nullable Attribute attribute) {
        if (attribute == null) {
            return false;
        }
        Set<String> current = blacklist;
        if (current.isEmpty()) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.ATTRIBUTE.getKey(attribute);
        if (id == null) {
            return false;
        }
        return current.contains(id.toString().toLowerCase(Locale.ROOT))
                || current.contains(id.getPath().toLowerCase(Locale.ROOT));
    }

    /**
     * 同 {@link #isBlacklisted(Attribute)}，但直接收注册名。
     *
     * <p>1.21.1 的属性指针是 {@code Holder<Attribute>}，{@code BuiltInRegistries.ATTRIBUTE.getKey}
     * 只接受裸 {@code Attribute}，所以遍历全属性表时改用 {@code holder.key().location()} 进来，
     * 省掉一次「holder → value → 反查 key」的往返。</p>
     *
     * @param id 属性注册名；{@code null} 时返回 {@code false}
     */
    public static boolean isBlacklisted(@Nullable ResourceLocation id) {
        if (id == null) {
            return false;
        }
        Set<String> current = blacklist;
        if (current.isEmpty()) {
            return false;
        }
        return current.contains(id.toString().toLowerCase(Locale.ROOT))
                || current.contains(id.getPath().toLowerCase(Locale.ROOT));
    }

    /**
     * 注入本库自己那份清单（{@code LibConfig.attributeBonusBlacklist()} 的值）。
     *
     * @param rawAttributes 属性名清单；{@code null} 等价于「本库不排除任何属性」
     */
    public static synchronized void setOwn(@Nullable List<String> rawAttributes) {
        PROVIDER_LISTS.put(OWN_PROVIDER, copy(rawAttributes));
        rebuild();
    }

    /**
     * 注入某个内容模组的清单，按 provider 分行保存后合并。
     *
     * @param providerModId 内容模组 modid；{@code null}/空白时忽略本次调用
     * @param rawAttributes 该模组的属性名清单；{@code null} 等价于「该 provider 清空」
     */
    public static synchronized void setOther(@Nullable String providerModId, @Nullable List<String> rawAttributes) {
        String provider = normalizeProvider(providerModId);
        if (provider == null) {
            return;
        }
        if (OWN_PROVIDER.equals(provider)) {
            setOwn(rawAttributes);
            return;
        }
        PROVIDER_LISTS.put(provider, copy(rawAttributes));
        rebuild();
    }

    /**
     * 撤销某个 provider 贡献的清单。
     *
     * @param providerModId 目标 modid；{@code null}/空白时什么也不做
     */
    public static synchronized void clearProvider(@Nullable String providerModId) {
        String provider = normalizeProvider(providerModId);
        if (provider == null) {
            return;
        }
        if (PROVIDER_LISTS.remove(provider) != null) {
            rebuild();
        }
    }

    /**
     * 重新合并所有 provider 的清单；配置重载后调用一次（幂等）。
     */
    public static synchronized void rebuild() {
        Set<String> merged = new HashSet<>();
        for (List<String> raw : PROVIDER_LISTS.values()) {
            for (String attribute : raw) {
                addEntry(merged, attribute);
            }
        }
        blacklist = merged.isEmpty() ? Set.of() : Collections.unmodifiableSet(merged);
    }

    /** 把一个配置条目拆成「全限定名 + 裸 path」两种写法存进去。 */
    private static void addEntry(Set<String> target, @Nullable String raw) {
        if (raw == null) {
            return;
        }
        String entry = raw.trim().toLowerCase(Locale.ROOT);
        if (entry.isEmpty()) {
            return;
        }
        target.add(entry);
        int colon = entry.indexOf(':');
        if (colon >= 0) {
            String path = entry.substring(colon + 1).trim();
            if (!path.isEmpty()) {
                target.add(path);
            }
        }
    }

    @Nullable
    private static String normalizeProvider(@Nullable String providerModId) {
        if (providerModId == null) {
            return null;
        }
        String trimmed = providerModId.trim();
        return trimmed.isEmpty() ? null : trimmed.toLowerCase(Locale.ROOT);
    }

    private static List<String> copy(@Nullable List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        return List.copyOf(raw);
    }

    /** 仅用于调试/提示：当前生效的归一化清单（不可变快照）。 */
    public static Set<String> snapshot() {
        return blacklist;
    }
}
