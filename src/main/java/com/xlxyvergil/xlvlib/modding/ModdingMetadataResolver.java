package com.xlxyvergil.xlvlib.modding;

import com.google.gson.JsonObject;
import com.xlxyvergil.xlvlib.riven.RivenItem;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * 通用改装件静态元数据解析器：从 XLVLib 保留的原始定义 JSON 读取 {@code xlvlib_modding} 对象。
 *
 * <p>三态结果（fail-closed）：</p>
 * <ul>
 *   <li>{@link Kind#VALID}：定义携带合法的 {@code xlvlib_modding} → 参与计费/极性匹配/角标显示。</li>
 *   <li>{@link Kind#MISSING_METADATA}：物品属于已声明需要元数据的命名空间（{@link #requireMetadataFor(String)}）
 *       却拿不到定义，或定义声明了 {@code xlvlib_modding} 但字段非法 → 拒绝新安装/替换并标红诊断。</li>
 *   <li>{@link Kind#EXEMPT}：既未声明需要元数据、定义里也没有合法元数据的卡（其他模组的
 *       {@code WeaponModItem}、空栈、普通物品）→ 极性 none、实际消耗 0，完全豁免。</li>
 * </ul>
 *
 * <p>实例极性可由内容模组注册的 {@link PolarityOverride} 钩子覆盖（例如裂罅卡牌的逐实例极性 NBT）；
 * 不写死任何内容模组的物品类或命名空间。</p>
 */
public final class ModdingMetadataResolver {

    /** 三态分类。 */
    public enum Kind {
        /** 卡带合法元数据。 */
        VALID,
        /** 声明需要/声明了元数据的卡却缺失或非法（fail-closed）。 */
        MISSING_METADATA,
        /** 未声明元数据的卡，完全豁免。 */
        EXEMPT
    }

    /**
     * 一次解析的完整结果。
     *
     * @param kind         三态分类（永不为 null）
     * @param metadata     仅 {@link Kind#VALID} 时非 null
     * @param definitionId 解析到的变体定义 id（可能为 null，例如无变体 NBT 的卡）
     */
    public record Resolution(Kind kind, @Nullable ModdingMetadata metadata, @Nullable ResourceLocation definitionId) {

        public Resolution {
            if (kind == null) {
                kind = Kind.MISSING_METADATA;
            }
            if (kind == Kind.VALID && metadata == null) {
                kind = Kind.MISSING_METADATA;
            }
            if (kind != Kind.VALID) {
                metadata = null;
            }
        }

        /** 是否为元数据合法的卡。 */
        public boolean isValid() {
            return this.kind == Kind.VALID;
        }

        /** 是否为声明了元数据却缺失/非法的卡。 */
        public boolean isMissingMetadata() {
            return this.kind == Kind.MISSING_METADATA;
        }

        /** 是否为豁免卡（未声明元数据的其他模组卡或普通物品）。 */
        public boolean isExempt() {
            return this.kind == Kind.EXEMPT;
        }

        /** 合法元数据或 {@code null}。 */
        @Nullable
        public ModdingMetadata metadataOrNull() {
            return this.metadata;
        }
    }

    /** 逐实例极性覆盖钩子：返回 null 表示沿用定义 JSON 的默认极性。 */
    @FunctionalInterface
    public interface PolarityOverride {
        @Nullable
        ModdingPolarity polarityOf(ItemStack stack, ModdingMetadata base);
    }

    private record Hook(Predicate<ItemStack> applies, Function<ItemStack, ModdingPolarity> reader) {
    }

    private static final Set<String> REQUIRED_NAMESPACES = ConcurrentHashMap.newKeySet();
    private static final List<Hook> POLARITY_HOOKS = new CopyOnWriteArrayList<>();
    private static final Resolution EXEMPT_EMPTY = new Resolution(Kind.EXEMPT, null, null);

    private ModdingMetadataResolver() {
    }

    /**
     * 声明某内容命名空间的 {@code WeaponModItem} / {@link ModCardItem} 必须携带合法 {@code xlvlib_modding}
     * 元数据；缺失即 {@link Kind#MISSING_METADATA}，该卡的新装/替换被拒。构造期调用。
     */
    public static void requireMetadataFor(String namespace) {
        if (namespace != null && !namespace.isEmpty()) {
            REQUIRED_NAMESPACES.add(namespace);
        }
    }

    /** 是否已声明该命名空间必须携带元数据。 */
    public static boolean isRequiredNamespace(String namespace) {
        return namespace != null && REQUIRED_NAMESPACES.contains(namespace);
    }

    /**
     * 注册逐实例极性覆盖钩子（如裂罅卡的实例极性）。同一钩子重复注册只保留一次。
     */
    public static void registerPolarityOverride(Predicate<ItemStack> applies, Function<ItemStack, ModdingPolarity> reader) {
        if (applies == null || reader == null) {
            throw new IllegalArgumentException("polarity override hook cannot be null");
        }
        for (Hook hook : POLARITY_HOOKS) {
            if (hook.applies == applies && hook.reader == reader) {
                return;
            }
        }
        POLARITY_HOOKS.add(new Hook(applies, reader));
    }

    /**
     * 解析一张卡（物品栈可为任意物品）。永不抛异常、永不修改栈。
     */
    public static Resolution resolve(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return EXEMPT_EMPTY;
        }
        if (stack.getItem() instanceof RivenItem) {
            var data = com.xlxyvergil.xlvlib.riven.RivenData.from(stack);
            var polarity = com.xlxyvergil.xlvlib.riven.RivenPolarity.read(stack);
            if (data == null || polarity == null) return new Resolution(Kind.MISSING_METADATA, null, null);
            return new Resolution(Kind.VALID, new ModdingMetadata(polarity, 10, 1), data.type());
        }
        if (!(stack.getItem() instanceof WeaponModItem) && !(stack.getItem() instanceof ModCardItem)) {
            return EXEMPT_EMPTY;
        }
        boolean ordinary = stack.getItem() instanceof WeaponModItem;
        ItemVariantDefinition definition = ordinary ? WeaponModItem.definitionOf(stack) : ModCardItem.definitionOf(stack);
        ResourceLocation definitionId = definition == null ? null : definition.id();
        ResourceLocation itemKey = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String itemNamespace = itemKey == null ? "" : itemKey.getNamespace();
        boolean required = REQUIRED_NAMESPACES.contains(itemNamespace);
        if (definitionId == null || !itemNamespace.equals(definitionId.getNamespace())) {
            // 自己的卡拿不到本命名空间的合法定义：需要元数据的命名空间按缺失处理（fail-closed）
            return new Resolution(required ? Kind.MISSING_METADATA : Kind.EXEMPT, null, definitionId);
        }
        JsonObject raw = ordinary
                ? com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions.source().rawJson(definitionId)
                : ItemVariantDatapackSource.findRawJson(definitionId);
        boolean declared = raw != null && raw.has(ModdingMetadata.JSON_KEY);
        ModdingMetadata metadata = ModdingMetadata.fromDefinitionJson(raw);
        if (metadata == null) {
            return new Resolution(declared || required ? Kind.MISSING_METADATA : Kind.EXEMPT, null, definitionId);
        }
        if (!POLARITY_HOOKS.isEmpty()) {
            metadata = applyPolarityHooks(stack, metadata);
        }
        return new Resolution(Kind.VALID, metadata, definitionId);
    }

    private static ModdingMetadata applyPolarityHooks(ItemStack stack, ModdingMetadata base) {
        for (Hook hook : POLARITY_HOOKS) {
            try {
                if (!hook.applies.test(stack)) {
                    continue;
                }
                ModdingPolarity override = hook.reader.apply(stack);
                if (override != null && override != base.polarity()) {
                    return new ModdingMetadata(override, base.capacityCost(), base.capacityPerLevel());
                }
            } catch (RuntimeException ignored) {
                // 钩子异常不影响其余钩子的评估；失败时沿用基础极性。
            }
        }
        return base;
    }

    /** 兼容/语义化别名：与 {@link #resolve(ItemStack)} 完全等价，返回三态结果。 */
    public static Resolution classify(@Nullable ItemStack stack) {
        return resolve(stack);
    }

    /** 仅返回合法元数据；缺失/非法或豁免卡返回 {@code null}。 */
    @Nullable
    public static ModdingMetadata metadataOf(@Nullable ItemStack stack) {
        return resolve(stack).metadata();
    }

    /** 该卡是否为元数据合法的卡。 */
    public static boolean isValidCard(@Nullable ItemStack stack) {
        return resolve(stack).isValid();
    }
}
