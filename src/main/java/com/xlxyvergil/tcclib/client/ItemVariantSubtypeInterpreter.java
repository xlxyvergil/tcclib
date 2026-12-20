package com.xlxyvergil.tcclib.client;

import com.xlxyvergil.tcclib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantNbt;
import mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.registration.ISubtypeRegistration;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nullable;

/**
 * 新通用层的 JEI 变体解释器：把子类型收敛成变体 id。
 *
 * <p>规则：{@link ItemVariantNbt#readVariantId(ItemStack)} 为 {@code null} →
 * {@link IIngredientSubtypeInterpreter#NONE}；否则定义存在用 {@code def.id().toString()}，
 * 不存在用 NBT 原始 id 字符串。JEI 依赖仅编译期。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class ItemVariantSubtypeInterpreter implements IIngredientSubtypeInterpreter<ItemStack> {

    /** 全库共用实例：无状态。 */
    public static final ItemVariantSubtypeInterpreter INSTANCE = new ItemVariantSubtypeInterpreter();

    private ItemVariantSubtypeInterpreter() {
    }

    @Override
    public String apply(ItemStack ingredient, UidContext context) {
        ResourceLocation variantId = ItemVariantNbt.readVariantId(ingredient);
        if (variantId == null) {
            return IIngredientSubtypeInterpreter.NONE;
        }
        ItemVariantDefinition definition = ItemVariantDatapackSource.get(variantId);
        return definition != null ? definition.id().toString() : variantId.toString();
    }

    /**
     * 便捷注册：内容模组拿到 {@code ISubtypeRegistration} 后一行挂上。
     *
     * @param registration JEI 的 {@code ISubtypeRegistration}
     * @param item         目标物品；{@code null} 忽略
     */
    public static void register(@Nullable ISubtypeRegistration registration, @Nullable Item item) {
        if (registration == null || item == null) {
            return;
        }
        registration.registerSubtypeInterpreter(item, INSTANCE);
    }
}
