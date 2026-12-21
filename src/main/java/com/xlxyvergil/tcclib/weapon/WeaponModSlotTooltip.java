package com.xlxyvergil.tcclib.weapon;

import com.xlxyvergil.tcclib.weapon.api.WeaponModItem;
import com.xlxyvergil.tcclib.weapon.api.WeaponModProfile;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 改装件 tooltip 的槽位类型行格式化：只依据物品数据包声明的 {@code slotGroups} 归属与已同步的槽组定义，
 * 输出「槽位：普通改装槽 / 特殊功能槽 / 赋能槽」等可读名称，不依赖内容模组硬编码。
 *
 * <p>未声明槽位、槽组未注册或对应语言键缺失时不输出原始 id；多槽归属按声明顺序以 {@code / } 连接。</p>
 */
public final class WeaponModSlotTooltip {

    public static final String KEY = "tcclib.tooltip.mod_slot";

    private WeaponModSlotTooltip() {
    }

    public static List<Component> lines(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof WeaponModItem item)
                || !Language.getInstance().has(KEY)) {
            return List.of();
        }
        WeaponModProfile profile = item.profileOf(stack);
        if (profile == null) {
            return List.of();
        }
        MutableComponent names = Component.empty();
        int shown = 0;
        for (ResourceLocation groupId : item.allowedSlotGroups(profile)) {
            WeaponModSlotGroup group = WeaponModSlots.get(groupId);
            if (group == null) {
                continue;
            }
            String nameKey = group.nameKey();
            if (nameKey == null || nameKey.isEmpty() || !Language.getInstance().has(nameKey)) {
                continue;
            }
            if (shown++ > 0) {
                names.append(Component.literal("§7 / §f"));
            }
            names.append(Component.translatable(nameKey));
        }
        return shown == 0 ? List.of() : List.of(Component.translatable(KEY, names));
    }
}
