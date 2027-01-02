package com.xlxyvergil.xlvlib.riven;

import com.xlxyvergil.xlvlib.weapon.api.ModifierContext;
import com.xlxyvergil.xlvlib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModProfile;
import com.xlxyvergil.xlvlib.registry.LibRarities;
import com.xlxyvergil.xlvlib.fusion.FusionData;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 已揭示的裂罅改装件（Lib 独占宿主 {@code xlvlib:riven}）。
 *
 * <p>类型只由完整类型 ID 表达（{@code xlvlib_variant} 写 {@code xlvlib:<提供者>/<类型>}），
 * 定义来自 {@code data/xlvlib/riven_types/}；实例词条、池、布局、锁位与循环次数走 {@link RivenData}，
 * 实例极性走 {@link RivenPolarity}。槽组固定为普通槽，全局互斥。</p>
 */
public class RivenItem extends WeaponModItem {

    /** 非法词条属性 id 只 warn 一次（键为属性 id）。 */
    private static final Set<String> WARNED_ATTRS = ConcurrentHashMap.newKeySet();

    public RivenItem(Item.Properties properties) {
        super(properties);
    }

    @Nullable
    public static RivenData dataOf(ItemStack stack) {
        return RivenData.from(stack);
    }

    /** 按默认裂罅稀有度（RIFT）与上界构造属性。 */
    public static Item.Properties defaultProperties() {
        return new Item.Properties().stacksTo(1).rarity(LibRarities.RIFT);
    }

    /**
     * 属性输出：对词条按原顺序输出修饰符（等级缩放 + 属性解析；非法属性 id 只 warn 一次并跳过）。
     * 不做枪型门控、不写零、不早退（准入由安装时校验保证）。
     */
    @Override
    protected void collectModifiers(ItemStack self, ItemVariantDefinition def, WeaponModProfile profile,
                                    ModifierContext ctx, ModifierSink sink) {
        collectRivenModifiers(self, sink);
    }

    public void collectRivenModifiers(ItemStack self, ModifierSink sink) {
        if (RivenDisplaySnapshot.isDisplay(self) || RivenPolarity.read(self) == null) return;
        RivenData data = RivenData.from(self);
        if (data == null) {
            return;
        }
        FusionData fusion = FusionData.from(self);
        List<RivenAffix> affixes = data.affixes();
        int size = affixes.size();
        for (int i = 0; i < size; i++) {
            RivenAffix affix = affixes.get(i);
            Holder<Attribute> attribute = RivenAttributes.resolve(affix.attr());
            if (attribute == null) {
                if (WARNED_ATTRS.add(affix.attr())) {
                    com.mojang.logging.LogUtils.getLogger().warn("xlvlib: 裂罅词条属性 id '{}' 无法解析，已跳过", affix.attr());
                }
                continue;
            }
            double value = RivenModifiers.actualValue(affix, fusion);
            String key;
            if (size <= 4) {
                key = i < 3 ? "riven_pos" + i : "riven_neg" + (i - 3);
            } else {
                key = "riven_extra_" + i;
            }
            sink.add(attribute, affix.operation(), value, key);
        }
    }

    /** 动态名：词条数据齐全时用「类型名 + 裂罅」的旧写法，否则退回变体译名。 */
    @Override
    public Component getName(ItemStack stack) {
        if (RivenDisplaySnapshot.isDisplay(stack)) {
            var type = com.xlxyvergil.xlvlib.weapon.WeaponModNbt.readVariantId(stack);
            if (type != null) return RivenData.displayName(type);
        }
        RivenData data = RivenData.from(stack);
        return data == null ? super.getName(stack) : data.displayName();
    }

    /** 词条 / rolls 行；blank 与「变体无效」提示由父类负责。 */
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (RivenDisplaySnapshot.isDisplay(stack)) {
            double chance = com.xlxyvergil.xlvlib.util.ItemNbtHelper.getTag(stack).getDouble(RivenDisplaySnapshot.CHANCE_KEY);
            tooltip.add(Component.translatableWithFallback("tooltip.xlvlib.riven.display", "Display only; cannot be installed or rerolled").withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatableWithFallback("tooltip.xlvlib.riven.chance", "Reveal chance: %s", String.format(java.util.Locale.ROOT, "%.2f%%", chance * 100.0D)).withStyle(ChatFormatting.GRAY));
            return;
        }
        if (RivenData.from(stack) == null || RivenPolarity.read(stack) == null) {
            tooltip.add(Component.translatable("tooltip.xlvlib.invalid_variant").withStyle(ChatFormatting.RED));
            return;
        }
        appendRivenTooltip(stack, tooltip);
    }

    private void appendRivenTooltip(ItemStack stack, List<Component> tooltip) {
        RivenData data = RivenData.from(stack);
        if (data == null) {
            return;
        }
        FusionData fusion = FusionData.from(stack);
        tooltip.addAll(data.tooltipLines(fusion));
        tooltip.add(Component.translatable("tooltip.xlvlib.riven.rolls", data.rolls())
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
