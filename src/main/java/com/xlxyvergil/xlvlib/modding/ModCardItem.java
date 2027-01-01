package com.xlxyvergil.xlvlib.modding;

import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 非武器宿主的通用数据驱动改装件接口（例如战甲改装件）。
 *
 * <p>实现本接口的物品可与 {@link WeaponModItem} 共用 Lib 的融合等级、内融核心出售/升级、
 * 通用 tooltip 元数据行（等级 / 极性 / 基础容量消耗 / 稀有度 / 槽位 / 限定 / 出售价）与槽位提示。
 * 实现必须只对自身物品、自身数据包源与系列返回合法定义，其余情况返回 {@code null}。</p>
 */
public interface ModCardItem {

    /** 该卡牌栈的有效变体定义；物品/来源/系列不匹配或数据缺失时返回 {@code null}。 */
    @Nullable
    ItemVariantDefinition modCardDefinition(ItemStack stack);

    /** 通用 tooltip「限定」区的附加行（变体有效时才调用）；默认不显示。 */
    default List<Component> modCardRestrictionLines(ItemStack stack) {
        return List.of();
    }

    /** 是否为可接入通用改装件管线的卡牌（武器改装件或 {@link ModCardItem}）。 */
    static boolean isCard(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && (stack.getItem() instanceof WeaponModItem || stack.getItem() instanceof ModCardItem);
    }

    /** 取通用卡牌定义：武器改装件保持原有跨源查询，其他卡牌走自身的来源校验。 */
    @Nullable
    static ItemVariantDefinition definitionOf(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        if (stack.getItem() instanceof ModCardItem card) {
            return card.modCardDefinition(stack);
        }
        if (stack.getItem() instanceof WeaponModItem) {
            return WeaponModItem.definitionOf(stack);
        }
        return null;
    }
}
