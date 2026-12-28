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
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 已揭示的裂罅改装件（变体宿主，普通 {@code Item}）。
 *
 * <p>类型只由 {@code xlcc_variant} 表达：{@code xlcc:riven_pistol} … {@code xlcc:riven_general} 共 8 个变体，
 * 与 {@code data/xlcc/weapon_mods/riven_*.json} 一一对应。词条（affix / rolls / lock）仍走
 * {@link RivenData} 写在同一个根 tag 上，两者互不覆盖（都用 {@code ItemNbtHelper.updateTag} 合并写）。</p>
 *
 * <p>没有变体定义的栈（裸 {@code /give}、数据包缺失）一律按无效裂罅处理：名字走红字 / 变体译名，
 * 不做任何兜底。武器类型准入由 {@code WeaponModRestrictions} 静态表按变体 id 提供。</p>
 */
public class RivenItem extends WeaponModItem {

    /** 8 个裂罅变体 id（path 部分），顺序与 {@link RivenType} 声明顺序一致。 */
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

    /** 非法词条属性 id 只 warn 一次（键为属性 id）。 */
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

    /**
     * 属性输出：对词条按原顺序输出修饰符（等级缩放 + 属性解析；非法属性 id 只 warn 一次并跳过）。
     * 不做枪型门控、不写零、不早退（准入由安装时校验保证）。
     */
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
        RivenData data = RivenData.from(stack);
        return data == null ? super.getName(stack) : data.displayName();
    }

    /** 词条 / rolls 行；blank 与「变体无效」提示由父类负责。 */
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
