package com.xlxyvergil.xlvlib.client.workbench;

import com.xlxyvergil.xlvlib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.xlvlib.weapon.api.ModifierContext;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModProfile;
import com.xlxyvergil.xlvlib.weapon.WeaponMods;
import com.xlxyvergil.xlvlib.util.AttributeHelper;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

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
 * <p>和 {@code WeaponModAttributeHandler} 用同一套收集入口（宿主只输出修饰符，不碰实体属性）：
 * 按已安装列表收集并调用 {@code collectPanelModifiersFor}（原生属性件默认转发 {@code collectModifiers}，
 * 功能型件可只覆写面板扩展点），这里把结果按属性合并成展示行，
 * 不修改玩家属性，也不需要该武器真的在主手。套装类宿主（牺牲斩铁/压迫）因此能拿到与其他槽位
 * 相同的 {@link ModifierContext}，左侧数值与主手实际加成口径一致。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class WeaponModStats {

    /** 一行属性加成：属性 + 所有已安装改装件对该属性的数值之和（原始修饰符 amount）。 */
    public record Entry(Holder<Attribute> attribute, double amount) {
    }

    private WeaponModStats() {
    }

    /** 面板数值显示口径：百分比（默认）、平值整数、平值两位小数。 */
    public enum ValueFormat {
        PERCENT,
        FLAT_INTEGER,
        FLAT_DECIMAL
    }

    private static final Map<Holder<Attribute>, ValueFormat> FORMATS = new ConcurrentHashMap<>();

    static {
        FORMATS.put(Attributes.LUCK, ValueFormat.FLAT_INTEGER);
        FORMATS.put(Attributes.KNOCKBACK_RESISTANCE, ValueFormat.FLAT_INTEGER);
    }

    /** 内容模组登记自定义属性的显示口径（幂等；建议客户端初始化时调用）。 */
    public static void registerFormat(@Nullable Holder<Attribute> attribute, @Nullable ValueFormat format) {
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
        Map<Holder<Attribute>, Double> totals = new LinkedHashMap<>();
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
        for (Map.Entry<Holder<Attribute>, Double> e : totals.entrySet()) {
            if (e.getValue() != 0.0D) {
                result.add(new Entry(e.getKey(), e.getValue()));
            }
        }
        return result;
    }

    /** 默认百分比；平值属性按登记口径显示，不乘 100、不带百分号。 */
    public static String formatValue(Holder<Attribute> attribute, double amount) {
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
