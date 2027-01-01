package com.xlxyvergil.xlvlib.client.workbench;

import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.xlvlib.weapon.api.ModifierContext;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModProfile;
import com.xlxyvergil.xlvlib.weapon.WeaponMods;
import com.xlxyvergil.xlvlib.util.AttributeHelper;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 改装页左侧「武器属性加成」的纯客户端视图数据。
 *
 * <p>按已安装列表收集后走 {@code collectPanelModifiersFor}：原生属性件默认转发
 * {@code collectModifiers}，与 {@code WeaponModAttributeHandler} 的主手数值同口径；功能型改装件可只覆写
 * 面板扩展点报告自身贡献。这里只把结果按属性合并成展示行，不修改玩家属性，也不需要该武器真的在主手。
 * 套装类宿主（牺牲斩铁/压迫）因此能拿到与其他槽位相同的 {@link ModifierContext}。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class WeaponModStats {

    /** 一行属性加成：属性 + 所有已安装改装件对该属性的数值之和（原始修饰符 amount）。 */
    public record Entry(Attribute attribute, double amount) {
    }

    private WeaponModStats() {
    }

    /** 面板数值显示口径：百分比（默认）、平值整数、平值两位小数。 */
    public enum ValueFormat {
        PERCENT,
        FLAT_INTEGER,
        FLAT_DECIMAL
    }

    /** 属性 → 显示口径。原生值本身不变，只影响面板怎么带单位/百分号；内容模组可注册自己的自定义属性。 */
    private static final Map<Attribute, ValueFormat> FORMATS = new ConcurrentHashMap<>();

    static {
        // 原版幸运与击退抗性都是平值点数（旧 tooltip 显示 %.0f），不是 0..1 的比例。
        FORMATS.put(Attributes.LUCK, ValueFormat.FLAT_INTEGER);
        FORMATS.put(Attributes.KNOCKBACK_RESISTANCE, ValueFormat.FLAT_INTEGER);
    }

    /** 内容模组登记自定义属性的显示口径（幂等；建议客户端初始化时调用）。 */
    public static void registerFormat(@Nullable Attribute attribute, @Nullable ValueFormat format) {
        if (attribute == null || format == null) {
            return;
        }
        FORMATS.put(attribute, format);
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
        Map<Attribute, Double> totals = new LinkedHashMap<>();
        for (InstalledWeaponMod entry : installed) {
            ItemStack stack = entry.stack();
            if (!(stack.getItem() instanceof WeaponModItem item)) {
                continue;
            }
            WeaponModProfile profile = item.profileOf(stack);
            ItemVariantDefinition definition = WeaponModItem.definitionOf(stack);
            if (profile == null || (definition == null && !(item instanceof com.xlxyvergil.xlvlib.riven.RivenItem))) {
                continue;
            }
            com.xlxyvergil.xlvlib.weapon.api.ModifierSink sink = (attribute, operation, amount, key) -> {
                if (attribute != null && Double.isFinite(amount) && amount != 0.0D) {
                    totals.merge(attribute, amount, Double::sum);
                }
            };
            if (item instanceof com.xlxyvergil.xlvlib.riven.RivenItem riven) {
                riven.collectRivenModifiers(stack, sink);
            } else {
                item.collectPanelModifiersFor(stack, definition, profile, ctx, sink);
            }
        }
        List<Entry> result = new ArrayList<>(totals.size());
        for (Map.Entry<Attribute, Double> e : totals.entrySet()) {
            if (e.getValue() != 0.0D) {
                result.add(new Entry(e.getKey(), e.getValue()));
            }
        }
        return result;
    }

    /**
     * 显示值：默认按「+N%」；平值属性（实体交互距离/幸运/击退抗性/内容模组登记的自定义点数属性）
     * 按平值显示，不乘 100、不带百分号。
     */
    public static String formatValue(Attribute attribute, double amount) {
        if (attribute == AttributeHelper.ENTITY_REACH) {
            return String.format(Locale.ROOT, "%+.2f", amount);
        }
        ValueFormat format = FORMATS.get(attribute);
        if (format == ValueFormat.FLAT_INTEGER) {
            return String.format(Locale.ROOT, "%+.0f", amount);
        }
        if (format == ValueFormat.FLAT_DECIMAL) {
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
