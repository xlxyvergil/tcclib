package com.xlxyvergil.tcclib.client;

import com.xlxyvergil.tcclib.variant.VariantDatapackSource;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.tcclib.variant.VariantNbt;

import mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nullable;

/**
 * JEI 变体解释器（契约见 SPLIT-PLAN §13.6 / §13.10 第 3 条）。
 *
 * <p><b>角色：</b>JEI 默认按「物品 + NBT 全等」区分 ingredent，这会让 26 个 id 的 156 个变体在
 * 配方页里变成 156 个互不相认的条目，且 NBT 里与变体无关的其它键（附魔、耐久）会把同一变体拆散。
 * 本解释器把「子类型」收敛成变体 id（含档位），无 NBT 的一律返回
 * {@link IIngredientSubtypeInterpreter#NONE}（§13.10 第 3 条：无 NBT 的显示为同一条目）。</p>
 *
 * <p><b>实际核对的签名</b>（JEI 15.49.0.199，{@code jei-1.20.1-common-api}，javap）：</p>
 * <pre>
 * public interface mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter&lt;T&gt; {
 *   public static final java.lang.String NONE;
 *   public abstract java.lang.String apply(T, mezz.jei.api.ingredients.subtypes.UidContext);
 * }
 * </pre>
 *
 * <p><b>注册方式：</b>内容模组在自己的 {@code IModPlugin#registerItemSubtypes} 里
 * {@code registration.registerSubtypeInterpreter(item, VariantSubtypeInterpreter.INSTANCE)}。</p>
 *
 * <p>本类只有无状态逻辑，故做成单例 {@link #INSTANCE}，避免每个物品各建一份。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class VariantSubtypeInterpreter implements IIngredientSubtypeInterpreter<ItemStack> {

    /** 全库共用实例：无状态、可在多个 {@code IModPlugin} 之间共享。 */
    public static final VariantSubtypeInterpreter INSTANCE = new VariantSubtypeInterpreter();

    private VariantSubtypeInterpreter() {
    }

    /**
     * 返回该 stack 的子类型键。
     *
     * <p>规则：</p>
     * <ol>
     *   <li>{@link VariantNbt#read(ItemStack)} 返回 {@code null}（无 NBT / 无 {@code tcc_variant} /
     *       档位越界）→ {@link IIngredientSubtypeInterpreter#NONE}。</li>
     *   <li>NBT 合法 → {@code 变体 id}，有档位时再拼 {@code #t1/#t2/#t3}。</li>
     *   <li>NBT 里的变体 id 在数据包里查不到定义时，仍用 NBT 里的原始 id 建键：
     *       宁可「未知变体各自成条」，也不要把两个不同的未知变体合并成一条。</li>
     * </ol>
     *
     * @param ingredient 目标物品栈
     * @param context    JEI 的上下文（本实现不区分 Ingredient / Recipe，两种情况结果相同）
     */
    @Override
    public String apply(ItemStack ingredient, UidContext context) {
        VariantNbt variant = VariantNbt.read(ingredient);
        if (variant == null) {
            return IIngredientSubtypeInterpreter.NONE;
        }
        VariantDefinition definition = VariantDatapackSource.get(variant.variantId());
        String base = definition != null ? definition.id().toString() : variant.variantId();
        if (variant.tier() == VariantDefinition.Tier.NONE) {
            return base;
        }
        return base + "#" + variant.tier().id();
    }

    /**
     * 便捷注册：内容模组拿到 {@code ISubtypeRegistration} 后一行挂上（内部只是转调 JEI 的重载）。
     *
     * @param registration JEI 的 {@code mezz.jei.api.registration.ISubtypeRegistration}
     * @param item         目标物品；{@code null} 忽略
     */
    public static void register(@Nullable mezz.jei.api.registration.ISubtypeRegistration registration,
                                @Nullable net.minecraft.world.item.Item item) {
        if (registration == null || item == null) {
            return;
        }
        registration.registerSubtypeInterpreter(item, INSTANCE);
    }
}
