package com.xlxyvergil.xlvlib.weapon;

import com.xlxyvergil.xlvlib.modding.ModCardItem;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModProfile;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;

/**
 * 改装件 tooltip 的槽位类型行格式化：只依据物品数据包声明的 {@code slotGroups} 归属与已同步的槽组定义，
 * 输出「槽位：普通改装槽 / 特殊功能槽 / 赋能槽」等可读名称，不依赖内容模组硬编码。
 *
 * <p>既是武器改装件（{@link WeaponModItem}）也是通用数据改装件（{@link ModCardItem}）。已注册槽组取
 * 槽组自身的名称键；未注册的槽组按 {@code tooltip.<namespace>.slot.<path>} 约定取内容模组语言键。
 * 未声明槽位、无名称键或对应语言键缺失时不输出原始 id；多槽归属按声明顺序以 {@code / } 连接。</p>
 */
public final class WeaponModSlotTooltip {

    public static final String KEY = "xlvlib.tooltip.mod_slot";

    private WeaponModSlotTooltip() {
    }

    public static List<Component> lines(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !Language.getInstance().has(KEY)) {
            return List.of();
        }
        Set<ResourceLocation> groups;
        if (stack.getItem() instanceof WeaponModItem item) {
            WeaponModProfile profile = item.profileOf(stack);
            if (profile == null) {
                return List.of();
            }
            groups = item.allowedSlotGroups(profile);
        } else if (stack.getItem() instanceof ModCardItem card) {
            ItemVariantDefinition definition = card.modCardDefinition(stack);
            if (definition == null) {
                return List.of();
            }
            groups = definition.slotGroups();
        } else {
            return List.of();
        }
        Language language = Language.getInstance();
        MutableComponent names = Component.empty();
        int shown = 0;
        for (ResourceLocation groupId : groups) {
            String nameKey = slotNameKey(groupId);
            if (nameKey == null || nameKey.isEmpty() || !language.has(nameKey)) {
                continue;
            }
            if (shown++ > 0) {
                names.append(Component.literal("§7 / §f"));
            }
            names.append(Component.translatable(nameKey));
        }
        return shown == 0 ? List.of() : List.of(Component.translatable(KEY, names));
    }

    /** 已注册槽组用其声明的名称键；未注册槽组按 {@code tooltip.<ns>.slot.<path>} 查找内容模组文案。 */
    @Nullable
    private static String slotNameKey(@Nullable ResourceLocation groupId) {
        if (groupId == null) {
            return null;
        }
        WeaponModSlotGroup group = WeaponModSlots.get(groupId);
        if (group != null && group.nameKey() != null && !group.nameKey().isEmpty()) {
            return group.nameKey();
        }
        return "tooltip." + groupId.getNamespace() + ".slot." + groupId.getPath();
    }
}
