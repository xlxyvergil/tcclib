package com.xlxyvergil.tcclib.client.workbench;

import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.tcclib.weapon.api.ModifierContext;
import com.xlxyvergil.tcclib.weapon.api.WeaponModItem;
import com.xlxyvergil.tcclib.weapon.api.WeaponModProfile;
import com.xlxyvergil.tcclib.weapon.WeaponMods;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 改装页左侧「武器属性加成」的纯客户端视图数据。
 *
 * <p>和 {@code WeaponModAttributeHandler} 用同一套收集入口（宿主只输出修饰符，不碰实体属性）：
 * 按已安装列表收集并调用 {@code collectPanelModifiersFor}（原生属性件默认转发 {@code collectModifiers}，
 * 功能型件可只覆写面板扩展点），这里把结果按属性合并成展示行，
 * 不修改玩家属性，也不需要该武器真的在主手。套装类宿主（牺牲斩铁/压迫）因此能拿到与其他槽位
 * 相同的 {@link ModifierContext}，左侧数值与主手实际加成口径一致。</p>
 */
public final class WeaponModStats {

    /** 一行属性加成：属性 + 所有已安装改装件对该属性的数值之和（原始修饰符 amount）。 */
    public record Entry(Holder<Attribute> attribute, double amount) {
    }

    private WeaponModStats() {
    }

    /** 按槽位升序收集并合并同一属性；没有有效改装件时返回空表。 */
    public static List<Entry> collect(@Nullable ItemStack weapon) {
        if (weapon == null || weapon.isEmpty()) {
            return List.of();
        }
        List<InstalledWeaponMod> installed = WeaponMods.readInstalled(weapon);
        if (installed.isEmpty()) {
            return List.of();
        }
        ModifierContext ctx = new ModifierContext(installed);
        Map<Holder<Attribute>, Double> totals = new LinkedHashMap<>();
        for (InstalledWeaponMod entry : installed) {
            ItemStack stack = entry.stack();
            if (!(stack.getItem() instanceof WeaponModItem item)) {
                continue;
            }
            WeaponModProfile profile = item.profileOf(stack);
            ItemVariantDefinition definition = WeaponModItem.definitionOf(stack);
            if (profile == null || definition == null) {
                continue;
            }
            item.collectPanelModifiersFor(stack, definition, profile, ctx, (attribute, operation, amount, key) -> {
                if (attribute != null && Double.isFinite(amount) && amount != 0.0D) {
                    totals.merge(attribute, amount, Double::sum);
                }
            });
        }
        List<Entry> result = new ArrayList<>(totals.size());
        for (Map.Entry<Holder<Attribute>, Double> e : totals.entrySet()) {
            if (e.getValue() != 0.0D) {
                result.add(new Entry(e.getKey(), e.getValue()));
            }
        }
        return result;
    }

    /**
     * 显示值：绝大多数 TAA / Fused Critical / 原版伤害属性都是「+N%」口径；只有实体交互距离
     * （{@code ENTITY_REACH}，对应剑风类改装件 tooltip 的 {@code %.1f}）是平值，不带百分号。
     */
    public static String formatValue(Holder<Attribute> attribute, double amount) {
        if (attribute == AttributeHelper.ENTITY_REACH) {
            return String.format(Locale.ROOT, "%+.2f", amount);
        }
        double percent = amount * 100.0D;
        if (Math.abs(percent) < 0.05D) {
            percent = 0.0D;
        }
        if (Math.abs(percent - Math.rint(percent)) < 0.05D) {
            return String.format(Locale.ROOT, "%+.0f%%", percent);
        }
        return String.format(Locale.ROOT, "%+.1f%%", percent);
    }
}
