package com.xlxyvergil.tcclib.client;

import com.xlxyvergil.tcclib.variant.VariantPredicateRegistry;

import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nullable;

/**
 * 变体物品的模型谓词注册（契约见 SPLIT-PLAN §13.4 的 {@code VariantModel} 切片）。
 *
 * <p><b>为什么必须有这个类：</b>{@code ItemProperties} / {@code ItemPropertyFunction} 都在
 * {@code net.minecraft.client} 包，共用的 {@link VariantPredicateRegistry} 只能持有谓词名与读取函数，
 * 真正的注册动作必须落在 {@code client} 包里，否则专用服务器加载即崩。</p>
 *
 * <p><b>本类不注册任何具体物品</b>：由内容模组在客户端初始化里对自己那 26 个 id 逐个调用
 * {@link #register(Item)}（或直接用 {@link TcclibClient} 的一行入口）。</p>
 *
 * <p><b>调用时机：</b>必须在模型烘焙之前，惯例是在 {@code FMLClientSetupEvent#enqueueWork} 里
 * 调用；早于物品注册表冻结、晚于模型烘焙都会导致谓词不生效。</p>
 *
 * <p><b>无效变体的模型表现：</b>没有变体 NBT、NBT 非法、或数据包查不到定义时，谓词读取函数先回落到
 * <b>宿主自身的基础变体</b>（基础变体 id 与物品 id 同名），所以裸栈、JEI 的物品标签页、
 * 任何 {@code new ItemStack(item)} 的展示都渲染成该物品的基础样式。只有连基础变体都没有的宿主
 * （例如只提供 {@code riven_pistol} 一类类型变体的裂罅）才返回
 * {@link VariantPredicateRegistry#DEFAULT_VALUE}（{@code 0.0F}），由根模型决定占位表现。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class VariantModelProperties {

    private VariantModelProperties() {
    }

    /**
     * 给一件物品挂上变体模型谓词，读取值 = 变体定义里的 {@code modelPredicateValue}。
     *
     * <p>谓词名固定为 {@link VariantPredicateRegistry#PREDICATE_VARIANT}（{@code tcclib:variant}），
     * 因此内容模组的模型 JSON 里 {@code overrides[].predicate.tcclib:variant} 可直接对应。
     * 读取函数由 {@link VariantPredicateRegistry#registerVariantModel} 绑定，重复注册会被登记表拒掉，
     * 不会互相覆盖。</p>
     *
     * @param item 目标物品；{@code null} 直接忽略
     */
    public static void register(@Nullable Item item) {
        if (item == null) {
            return;
        }
        ResourceLocation predicate = VariantPredicateRegistry.PREDICATE_VARIANT;
        // 谓词是全局的，只有第一次登记才有意义；每件物品都再登记一遍会刷出同一条 WARN。
        if (!VariantPredicateRegistry.isRegistered(predicate)) {
            VariantPredicateRegistry.registerVariantModel(predicate);
        }
        ItemProperties.register(item, predicate,
                (stack, level, entity, seed) -> VariantPredicateRegistry.value(predicate, stack));
    }

    /**
     * 批量版本：一件物品一行，26 个 id 一次挂完。
     *
     * @param items 目标物品；{@code null} 元素跳过
     */
    public static void registerAll(@Nullable Item... items) {
        if (items == null) {
            return;
        }
        for (Item item : items) {
            register(item);
        }
    }
}
