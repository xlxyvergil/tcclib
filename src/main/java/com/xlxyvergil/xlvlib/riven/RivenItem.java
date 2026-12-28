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
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 已揭示的裂罅改装件基类（XLVLib 通用引擎）：变体宿主 {@code riven_pistol … riven_general}。
 *
 * <p>类型只由物品的变体 id（{@code <ns>:riven_<type>}）表达，词条数据走 {@link RivenData}。
 * 武器类型准入与槽组由 {@code WeaponModRules} 注册的解析器提供（XLCC 注册了全部 riven_* 变体规则）；
 * 扩展模组可继承本类注册自己的宿主物品（{@code xlcc:riven} 即 XLCC 的宿主子类）。</p>
 */
public class RivenItem extends WeaponModItem {

    /** 8 个裂罅变体 id（path 部分）。 */
    public static final String[] RIVEN_VARIANTS = {
            "riven_pistol",
            "riven_rifle",
            "riven_shotgun",
            "riven_sniper",
            "riven_smg",
            "riven_mg",
            "riven_rpg",
            "riven_general"
    };

    private static final Set<String> WARNED_ATTRS = ConcurrentHashMap.newKeySet();

    public RivenItem(Item.Properties properties) {
        super(properties, RIVEN_VARIANTS);
    }

    @Nullable
    public static RivenData dataOf(ItemStack stack) {
        return RivenData.from(stack);
    }

    /**
     * 裂罅循环成功后的通用扩展钩子：此时新词条、循环次数和锁定掩码已写回 {@code stack}，
     * 赤毒即将按成功事务扣除。仅有锁词条无法重抽等失败路径不会调用。
     * 默认空实现；内容模组宿主可覆写以维护自己的卡牌实例状态（例如随机极性）。
     */
    protected void onRivenRerolled(ItemStack stack, RandomSource random) {
    }

    /** 按默认裂罅稀有度（RIFT）与上界构造属性。 */
    public static Item.Properties defaultProperties() {
        return new Item.Properties().stacksTo(1).rarity(LibRarities.RIFT);
    }

    @Override
    protected void collectModifiers(ItemStack self, ItemVariantDefinition def, WeaponModProfile profile,
                                    ModifierContext ctx, ModifierSink sink) {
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
        RivenData data = RivenData.from(stack);
        return data == null ? super.getName(stack) : data.displayName();
    }

    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level,
                                        List<Component> tooltip, TooltipFlag flag, ItemVariantDefinition definition) {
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
