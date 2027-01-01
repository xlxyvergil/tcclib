package com.xlxyvergil.xlvlib.riven;

import com.xlxyvergil.xlvlib.fusion.FusionData;
import com.xlxyvergil.xlvlib.registry.LibRarities;
import com.xlxyvergil.xlvlib.weapon.api.ModifierContext;
import com.xlxyvergil.xlvlib.weapon.api.ModifierSink;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModProfile;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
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
 * 已揭示的裂罅改装件基类（XLVLib 通用引擎）：变体宿主 {@code riven_pistol … riven_general}。
 *
 * <p>全生态只有 {@code xlvlib:riven} 一件已揭示宿主，类型来自 {@code xlvlib:riven_types/} 的完整类型 ID，
 * 实例数据走 {@link RivenData}；槽组固定为普通槽，全局互斥。附属不得再注册子类或宿主。</p>
 */
public class RivenItem extends WeaponModItem {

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
            Attribute attribute = RivenAttributes.resolve(affix.attr());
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

    @Override
    public Component getName(ItemStack stack) {
        if (RivenDisplaySnapshot.isDisplay(stack)) {
            var type = com.xlxyvergil.xlvlib.weapon.WeaponModNbt.readVariantId(stack);
            if (type != null) return RivenData.displayName(type);
        }
        RivenData data = RivenData.from(stack);
        return data == null ? super.getName(stack) : data.displayName();
    }

    @Override
    public net.minecraft.world.item.Rarity getRarity(ItemStack stack) {
        return LibRarities.RIFT;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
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
