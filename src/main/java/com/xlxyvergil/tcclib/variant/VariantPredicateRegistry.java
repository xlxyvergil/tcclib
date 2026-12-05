package com.xlxyvergil.tcclib.variant;

import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「变体 id → 模型谓词」的注册表与读取函数（契约见 SPLIT-PLAN §13.4 的 {@code VariantModel} 切片）。
 *
 * <p><b>为什么不在本类里调 {@code ItemProperties.register}：</b>
 * {@code ItemProperties} 与 {@code ItemPropertyFunction} 都在 {@code net.minecraft.client} 包，
 * 而 tcclib 是客户端/服务端共用的库——本类若引用 client 类，专用服务器启动即崩溃。
 * 因此本类只维护「谓词名 → {@link Reader}」并给出安全取值，<b>注册贴图模型谓词的动作留给物品层</b>：</p>
 * <pre>
 * ItemProperties.register(item, VariantPredicateRegistry.PREDICATE_VARIANT,
 *         (stack, level, entity, seed) -&gt; VariantPredicateRegistry.value(VariantPredicateRegistry.PREDICATE_VARIANT, stack));
 * </pre>
 *
 * <p>物品层通常不自己写读取逻辑，直接
 * {@link #registerVariantModel(ResourceLocation)} 把谓词绑到「定义里的 {@code modelPredicateValue}」。</p>
 *
 * <p><b>null 安全（对齐 {@code RivenModelProperties} 分支）：</b>没有 NBT、没有变体、变体定义缺失、
 * 读取函数抛异常——一律返回安全值，绝不抛异常。没有 NBT 的裸栈会先回落到宿主的基础变体
 * （见 {@link #baseVariantValue(ItemStack)}），因此只有「连基础变体都没有」的宿主才真正落到
 * {@link #DEFAULT_VALUE}（0.0F）。</p>
 */
public final class VariantPredicateRegistry {

    /** 标准变体谓词名：读取 {@code tcc_variant} 对应定义的 {@code modelPredicateValue}。 */
    public static final ResourceLocation PREDICATE_VARIANT =
            new ResourceLocation(Tcclib.MODID, "variant");

    /** 读取失败或未注册时的安全值。 */
    public static final float DEFAULT_VALUE = 0.0F;

    private static final Map<ResourceLocation, Reader> READERS = new ConcurrentHashMap<>();

    private VariantPredicateRegistry() {
    }

    /**
     * 模型谓词的读取函数：从一件物品取出一个浮点值供 {@code overrides} 比对。
     *
     * <p>实现方必须自行处理 {@code stack} 为 {@code null} 或空物品的情况
     * （{@link #value(ResourceLocation, ItemStack)} 已做前置拦截，但直接调用读取函数时不一定）。</p>
     */
    @FunctionalInterface
    public interface Reader {
        float read(@Nullable ItemStack stack);
    }

    // ------------------------------------------------------------------ 注册

    /**
     * 注册一个谓词读取函数。重复注册同名谓词时保留先注册者并 warn
     * （避免内容模组互相覆盖时行为取决于加载顺序）。
     *
     * @return 注册是否成功（同名已存在时为 {@code false}）
     */
    public static boolean register(ResourceLocation name, Reader reader) {
        if (name == null || reader == null) {
            return false;
        }
        Reader previous = READERS.putIfAbsent(name, reader);
        if (previous != null) {
            Tcclib.LOGGER.warn("模型谓词 {} 已被注册，忽略重复注册（保留先注册的读取函数）", name);
            return false;
        }
        return true;
    }

    /**
     * 把谓词 {@code name} 绑定到标准读取逻辑：读 {@code tcc_variant} → 查变体定义
     * → 取 {@link VariantDefinition#modelPredicateValue()}。
     *
     * <p>同一谓词重复调用只有第一次生效（见 {@link #register}）。</p>
     *
     * @return 传入的谓词名，便于物品层链式调用
     */
    public static ResourceLocation registerVariantModel(ResourceLocation name) {
        register(name, stack -> {
            VariantNbt variant = VariantNbt.read(stack);
            if (variant != null) {
                VariantDefinition definition = VariantDatapackSource.get(variant.variantId());
                if (definition != null) {
                    return definition.modelPredicateValue();
                }
            }
            return baseVariantValue(stack);
        });
        return name;
    }

    /**
     * 裸栈（没有 {@code tcc_variant}、NBT 非法、定义查不到）回落到<b>宿主自身的基础变体</b>：
     * 内容模组的基础变体 id 与宿主物品 id 同名，因此拿物品注册名再查一次定义即可。
     *
     * <p>这一步让任何第三方按 {@code Item} 枚举出来的栈（JEI 的物品标签页、配方书、
     * {@code new ItemStack(item)} 的展示槽位）都渲染成真实贴图，而不是「缺贴图」占位；
     * 宿主没有同名基础变体（例如只有 {@code riven_pistol} 一类类型变体的裂罅）时仍回落
     * {@link #DEFAULT_VALUE}，由根模型决定占位表现。</p>
     */
    private static float baseVariantValue(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return DEFAULT_VALUE;
        }
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemId == null) {
            return DEFAULT_VALUE;
        }
        VariantDefinition definition = VariantDatapackSource.get(itemId);
        return definition == null ? DEFAULT_VALUE : definition.modelPredicateValue();
    }

    // ------------------------------------------------------------------ 查询

    /** 谓词是否已注册。 */
    public static boolean isRegistered(ResourceLocation name) {
        return name != null && READERS.containsKey(name);
    }

    /** 取读取函数；未注册返回 {@code null}。 */
    @Nullable
    public static Reader reader(ResourceLocation name) {
        return name == null ? null : READERS.get(name);
    }

    /** 已注册的全部谓词名（不可变，顺序不保证）。 */
    public static Set<ResourceLocation> predicateNames() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(READERS.keySet()));
    }

    /**
     * 安全取值：任何异常情况都返回 {@link #DEFAULT_VALUE}。
     *
     * @param name  谓词名；未注册返回 {@link #DEFAULT_VALUE}
     * @param stack 目标物品；{@code null} 或空返回 {@link #DEFAULT_VALUE}
     */
    public static float value(ResourceLocation name, @Nullable ItemStack stack) {
        if (name == null || stack == null || stack.isEmpty()) {
            return DEFAULT_VALUE;
        }
        Reader reader = READERS.get(name);
        if (reader == null) {
            return DEFAULT_VALUE;
        }
        try {
            float value = reader.read(stack);
            return Float.isFinite(value) ? value : DEFAULT_VALUE;
        } catch (RuntimeException exception) {
            Tcclib.LOGGER.warn("模型谓词 {} 读取失败，返回安全值 {}：{}", name, DEFAULT_VALUE, exception.toString());
            return DEFAULT_VALUE;
        }
    }

    /** 清空注册表（仅为测试/重载场景提供，正式流程不要调用）。 */
    public static void clear() {
        READERS.clear();
    }
}
