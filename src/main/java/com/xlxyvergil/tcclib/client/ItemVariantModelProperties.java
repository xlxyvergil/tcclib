package com.xlxyvergil.tcclib.client;

import com.xlxyvergil.tcclib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantNbt;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nullable;

/**
 * 通用普通物品变体的模型谓词注册（新通用层，客户端专用）。
 *
 * <p>与旧 {@code VariantModelProperties} 不同：不做全局谓词注册表，谓词名由调用方给出；
 * 每件物品独立绑定自己的读取函数，互不覆盖。</p>
 *
 * <p><b>调用时机：</b>模型烘焙之前，惯例在 {@code FMLClientSetupEvent#enqueueWork} 里调用。</p>
 *
 * <p><b>无效变体的模型表现：</b>没有变体 NBT、NBT 非法、数据包查不到定义、或读取异常时返回
 * {@code 0.0F}，命中宿主模型的根样式（占位贴图）。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class ItemVariantModelProperties {

    private ItemVariantModelProperties() {
    }

    /**
     * 给一件物品挂上变体模型谓词，读取值 = 变体定义里的 {@code modelPredicateValue}。
     *
     * @param item      目标物品；{@code null} 直接忽略
     * @param predicate 谓词名；{@code null} 直接忽略
     */
    public static void register(@Nullable Item item, @Nullable ResourceLocation predicate) {
        if (item == null || predicate == null) {
            return;
        }
        ItemProperties.register(item, predicate, (stack, level, entity, seed) -> value(stack));
    }

    /**
     * 批量版本：给多件物品挂同一个谓词名。
     *
     * @param predicate 谓词名；{@code null} 直接忽略
     * @param items     目标物品；{@code null} 元素跳过
     */
    public static void registerAll(@Nullable ResourceLocation predicate, @Nullable Item... items) {
        if (predicate == null || items == null) {
            return;
        }
        for (Item item : items) {
            register(item, predicate);
        }
    }

    /** 读取一件物品的模型谓词值；任何无效/未知/异常情况返回 {@code 0.0F}。 */
    private static float value(@Nullable ItemStack stack) {
        try {
            ResourceLocation id = ItemVariantNbt.readVariantId(stack);
            if (id == null) {
                return 0.0F;
            }
            ItemVariantDefinition definition = ItemVariantDatapackSource.get(id);
            if (definition == null) {
                return 0.0F;
            }
            float value = definition.modelPredicateValue();
            return Float.isFinite(value) ? value : 0.0F;
        } catch (RuntimeException exception) {
            return 0.0F;
        }
    }
}
