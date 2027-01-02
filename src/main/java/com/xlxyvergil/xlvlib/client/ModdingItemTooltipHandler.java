package com.xlxyvergil.xlvlib.client;

import com.mojang.datafixers.util.Either;
import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.client.modding.ModdingTooltips;
import com.xlxyvergil.xlvlib.client.modding.PolarityTooltipComponent;
import com.xlxyvergil.xlvlib.modding.ModCardItem;
import com.xlxyvergil.xlvlib.modding.ModdingCapacity;
import com.xlxyvergil.xlvlib.modding.LibTooltipItem;
import com.xlxyvergil.xlvlib.modding.ModdingMetadata;
import com.xlxyvergil.xlvlib.modding.ModdingMetadataResolver;
import com.xlxyvergil.xlvlib.modding.ModdingPolarity;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlotTooltip;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModProfile;
import com.xlxyvergil.xlvlib.weapon.api.WeaponRestriction;
import com.xlxyvergil.xlvlib.fusion.FusionData;
import com.xlxyvergil.xlvlib.fusion.FusionUpgradeUtil;
import com.xlxyvergil.xlvlib.registry.LibRarities;
import com.xlxyvergil.xlvlib.util.GunTypeChecker;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.registries.Registries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 武器改装件 tooltip 层（取代旧版改装件融合 tooltip 处理器与库的改装件 tooltip 事件入口）。
 *
 * <p>只对 {@link WeaponModItem}（含内置宿主与裂罅）生效，集中处理改装件的显示行为：</p>
 * <ol>
 *   <li>融合等级行：仅 当前变体 JSON 配置了 maxLevel &gt; 0 且语言键存在时显示；
 *       未配置 maxLevel 的变体没有等级系统，不显示等级行。使用 {@link FusionData#displayLevel()}/{@link FusionData#displayMaxLevel()}（显示相对等级，
 *       与内部存档/倍率/费用同一口径）；</li>
 *   <li>改装元数据行（仅 经 {@link ModdingMetadataResolver} 判定）：
 *       合法元数据在等级行之后追加极性行（极性标签 + 极性图标，不重复显示极性名）与当前等级的基础容量消耗行
 *       （{@code ModdingCapacity.baseCost(meta, level + 1)}，0 级按容量第 1 档；空槽/无匹配前的原价）；
 *       元数据缺失/非法的 带元数据的卡显示红色诊断行；无元数据卡完全豁免、不加任何行；</li>
 *   <li>稀有度整行：取 {@link LibRarities#lines}（数据包定义的 rarity，退回物品当前稀有度反查）；</li>
 *   <li>槽位类型行：调用 XLVLib {@link WeaponModSlotTooltip}，按变体数据包声明与实际槽组定义输出
 *       「槽位：普通改装槽 / 特殊功能槽 / 赋能槽」；</li>
 *   <li>武器类型限定行：按变体画像的 {@link WeaponRestriction} 输出「限定：近战武器 / 全枪械 / 限定枪械：…」；</li>
 *   <li>出售价行：调用 {@link FusionUpgradeUtil#sellValue(ItemStack)} 按该卡牌栈自身的稀有度与融合等级现算，
 *       &gt; 0 且语言键存在时追加「可换取 N 内融核心」。Lv.0 显示基础售价，带等级数据的卡牌显示对应等级的
 *       实际售价，不可出售的卡牌不显示。这是卡牌出售价的唯一 tooltip 出口，工作台与 JEI 共用同一份逻辑；</li>
 *   <li>以上各类行一起插在物品名之后（index 1），顺序 等级 → 极性 → 基础容量消耗（或缺失诊断）→ 稀有度 → 槽位 → 限定 → 出售价；
 *       各宿主自己的效果行由 {@code appendVariantTooltip} 生成，排在这些行之后；</li>
 *   <li>渲染阶段：tooltip 限宽 160，并把底部夹到屏幕底部预留 64px 之上；{@code GatherComponents} 同时把极性文本行
 *       至多替换一次为「§7极性：+ 10×10 极性图标」的 {@link PolarityTooltipComponent}
 *       （找不到该行/无有效图标/缺标签语言键时保留纯文字回退「极性：极性名」）。</li>
 * </ol>
 *
 * <p>{@code value = Dist.CLIENT}：专用服务器上 FML 的自动订阅扫描会跳过本类，不会加载客户端类。</p>
 */
@Mod.EventBusSubscriber(modid = Xlvlib.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ModdingItemTooltipHandler {

    /** 融合等级行语言键（沿用旧键名，不新增）。 */
    private static final String LEVEL_KEY = "xlvlib.tooltip.fusion_level";

    /** 卡极性行语言键（{@code §7极性：§f%s}）；纯文字回退与文本匹配用。 */
    private static final String MOD_POLARITY_KEY = ModdingTooltips.MOD_POLARITY_KEY;
    /** 基础容量消耗行语言键（{@code §7基础容量消耗：§e%s}）。 */
    private static final String CAPACITY_BASE_KEY = "xlvlib.tooltip.capacity_base";
    /** 卡元数据缺失/非法的红色诊断行语言键。 */
    private static final String MODDING_INVALID_KEY = "xlvlib.tooltip.modding_invalid";
    /** 出售价行语言键；与泰辛工作台出售区、JEI 悬停共用同一份文案。 */
    private static final String SELL_VALUE_KEY = "xlvlib.shop.sell.value";

    /** tooltip 宽度上限（像素），与旧版改装件 tooltip 一致。 */
    private static final int MAX_TOOLTIP_WIDTH = 160;

    /** 屏幕底部为其它模组的固定 UI（如 JEI 面板）预留的高度。 */
    private static final int RESERVED_BOTTOM = 64;

    private ModdingItemTooltipHandler() {
    }

    /** 物品提示文本：把等级、极性/基础容量（或诊断）、稀有度、槽位类型、限定行插到物品名下方（index 1）。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (com.xlxyvergil.xlvlib.riven.RivenDisplaySnapshot.isDisplay(stack)) return;
        if (!isTooltipItem(stack)) {
            return;
        }
        List<Component> tooltip = event.getToolTip();
        List<Component> lines = new ArrayList<>(8);

        // ① 融合等级：仅 weapon_mods 标签内 + 可升级的改装件；只读显示等级（偏移不改内部 level/NBT/倍率）
        FusionData data = FusionData.from(stack);
        if (data.isUpgradeable() && Language.getInstance().has(LEVEL_KEY)) {
            int maxLevel = data.displayMaxLevel();
            lines.add(Component.literal(Component.translatable(LEVEL_KEY,
                    Math.min(data.displayLevel(), maxLevel), maxLevel).getString()));
        }

        // ①b 极性 + 当前显示等级的基础容量消耗（缺失/非法只给红色诊断；无元数据豁免）
        ModdingTooltips.appendModdingLines(stack, data.level(), lines);

        // ② 稀有度整行：缺键时库返回空列表（不会多出空行）
        ResourceLocation rarityId = rarityIdOf(stack);
        if (rarityId != null) {
            lines.addAll(LibRarities.lines(rarityId));
            if (!tooltip.isEmpty()) {
                tooltip.set(0, LibRarities.colorize(tooltip.get(0), rarityId));
            }
        }

        // ③ 槽位类型行
        lines.addAll(WeaponModSlotTooltip.lines(stack));

        // ④ 武器类型限定行
        lines.addAll(restrictionLines(stack));

        // ⑤ 出售价：按当前卡牌栈的实际等级现算，与工作台、JEI 共用 FusionUpgradeUtil.sellValue
        int sellValue = FusionUpgradeUtil.sellValue(stack);
        if (sellValue > 0 && Language.getInstance().has(SELL_VALUE_KEY)) {
            lines.add(Component.translatable(SELL_VALUE_KEY, sellValue));
        }

        if (lines.isEmpty()) {
            return;
        }
        tooltip.addAll(Math.min(1, tooltip.size()), lines);
    }

    /** 限宽：改装件 tooltip 压到 160px 以内，避免宽屏下伸进其它模组 UI。 */
    @SubscribeEvent
    public static void onGatherComponents(RenderTooltipEvent.GatherComponents event) {
        if (!ModCardItem.isCard(event.getItemStack())) {
            return;
        }
        int max = event.getMaxWidth();
        if (max < 0 || max > MAX_TOOLTIP_WIDTH) {
            event.setMaxWidth(MAX_TOOLTIP_WIDTH);
        }
        replacePolarityLine(event, event.getItemStack());
    }

    /** 底部夹紧：把 tooltip 往上夹，底边不进入屏幕底部的预留区域。 */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onTooltipPre(RenderTooltipEvent.Pre event) {
        if (!ModCardItem.isCard(event.getItemStack())) {
            return;
        }
        Font font = event.getFont();
        int height = 8; // 上下内边距
        for (ClientTooltipComponent component : event.getComponents()) {
            height += component.getHeight();
        }
        int screenHeight = event.getScreenHeight();
        int desiredY = Math.max(4, screenHeight - RESERVED_BOTTOM - height);
        int maxAnchorY = desiredY + 12;
        if (event.getY() > maxAnchorY) {
            event.setY(maxAnchorY);
        }
    }

    // ------------------------------------------------------------------ 内部

    /** 改装件卡牌与实现 {@link LibTooltipItem} 的普通道具均走 Lib 统一 tooltip 行。 */
    private static boolean isTooltipItem(ItemStack stack) {
        return ModCardItem.isCard(stack) || stack.getItem() instanceof LibTooltipItem;
    }

    /**
     * 等级行之后追加 改装元数据行（顺序：极性 → 基础容量消耗；或单行红色诊断）。
     * 无元数据卡（其他模组 WeaponModItem/空栈/普通物品）与无有效元数据的卡不加任何行。
     * 全部行先经语言键存在性检查；缺失键不显示原始 key。
     */
    private static void appendModdingLines(ItemStack stack, FusionData data, List<Component> lines) {
        ModdingMetadataResolver.Resolution resolution = ModdingMetadataResolver.resolve(stack);
        if (resolution.isExempt()) {
            return;
        }
        Language language = Language.getInstance();
        if (resolution.isMissingMetadata()) {
            if (language.has(MODDING_INVALID_KEY)) {
                lines.add(Component.literal(Component.translatable(MODDING_INVALID_KEY).getString()));
            }
            return;
        }
        ModdingMetadata metadata = resolution.metadata();
        if (metadata == null) {
            return; // 防御：Resolution 保证 VALID 时非 null
        }
        ModdingPolarity polarity = metadata.polarity();
        if (language.has(MOD_POLARITY_KEY) && language.has(polarity.translationKey())) {
            lines.add(Component.literal(polarityLine(polarity).getString()));
        }
        if (language.has(CAPACITY_BASE_KEY)) {
            // 容量成长把内部 0 级当作第 1 档（档位=level+1）；未配置 maxLevel 的卡有效等级恒为 0。
            long base = ModdingCapacity.baseCost(metadata, Math.max(0, data.level()) + 1);
            lines.add(Component.literal(Component.translatable(CAPACITY_BASE_KEY, Long.toString(base)).getString()));
        }
    }

    /** 极性行（未烘焙格式码的 Component）；onTooltip 与 GatherComponents 的文本匹配共用同一份构造。 */
    private static Component polarityLine(ModdingPolarity polarity) {
        return Component.translatable(MOD_POLARITY_KEY, Component.translatable(polarity.translationKey()));
    }

    /**
     * 在 {@code GatherComponents} 的可修改元素表里，把 onTooltip 加入的那一条极性文本行替换为
     * 「极性标签 + 真实 10×10 极性图标」的 {@link PolarityTooltipComponent}（极性名由图标取代）。
     * 只替换第一次命中的 left 文本；不改动/不新增其它元素；找不到（例如非物品事件路径、文本被别的模组改写、
     * 标签或极性语言键缺失）时什么都不做，保留纯文字回退「极性：极性名」。{@code none} 极性没有对应贴图，同样保留文字。
     */
    private static void replacePolarityLine(RenderTooltipEvent.GatherComponents event, ItemStack stack) {
        ModdingMetadataResolver.Resolution resolution = ModdingMetadataResolver.resolve(stack);
        if (!resolution.isValid()) {
            return;
        }
        ModdingMetadata metadata = resolution.metadata();
        if (metadata == null) {
            return;
        }
        ModdingPolarity polarity = metadata.polarity();
        if (!polarity.isSelectable()) {
            return; // 卡极性 none：无图标贴图，保留文字行
        }
        Language language = Language.getInstance();
        if (!language.has(MOD_POLARITY_KEY) || !language.has(ModdingTooltips.MOD_POLARITY_LABEL_KEY)
                || !language.has(polarity.translationKey())) {
            return;
        }
        String expected = ModdingTooltips.polarityLine(polarity).getString();
        if (expected.isEmpty()) {
            return;
        }
        List<Either<FormattedText, TooltipComponent>> elements = event.getTooltipElements();
        for (int i = 0; i < elements.size(); i++) {
            Either<FormattedText, TooltipComponent> element = elements.get(i);
            if (element == null || element.right().isPresent()) {
                continue;
            }
            FormattedText text = element.left().orElse(null);
            if (text == null || !expected.equals(text.getString())) {
                continue;
            }
            try {
                elements.set(i, Either.<FormattedText, TooltipComponent>right(
                        new PolarityTooltipComponent(polarity, ModdingTooltips.polarityLabel())));
            } catch (RuntimeException ignored) {
                // 只读列表等异常：放弃替换，纯文字行照常显示，绝不影响其它行
            }
            return; // 仅替换一次
        }
    }

    /**
     * 取该物品栈当前稀有度在 {@link LibRarities} 里的 id：变体物品优先读定义上的 {@code rarity}；
     * 没有定义（或定义稀有度未登记）时按物品当前 {@link Rarity} 反查已登记表。
     */
    @Nullable
    private static ResourceLocation rarityIdOf(ItemStack stack) {
        return LibRarities.rarityIdOf(stack);
    }

    /**
     * 武器类型限定行：不设限 → 无；近战专属 → 近战两行；全枪械 → 全枪械两行；其余按枪型列表
     * 由 {@link GunTypeChecker#formatGunTypes} 本地化后输出「限定枪械：xxx」两行。
     * 键缺失时整行跳过（不把原始键名塞进 tooltip）。
     */
    private static List<Component> restrictionLines(ItemStack stack) {
        if (stack.getItem() instanceof ModCardItem card) {
            return card.modCardRestrictionLines(stack);
        }
        if (!(stack.getItem() instanceof WeaponModItem item)) {
            return List.of();
        }
        WeaponModProfile profile = item.profileOf(stack);
        if (profile == null) {
            return List.of();
        }
        WeaponRestriction restriction = profile.restriction();
        if (restriction == null || restriction.isAny()) {
            return List.of();
        }
        List<Component> lines = new ArrayList<>(2);
        if (restriction.isMeleeOnly()) {
            addLineIfTranslated(lines, "tooltip.xlvlib.restricted_melee.line1");
            addLineIfTranslated(lines, "tooltip.xlvlib.restricted_melee.line2");
            return lines;
        }
        if (restriction.isBowOnly()) {
            addLineIfTranslated(lines, "tooltip.xlvlib.restricted_bow.line1");
            addLineIfTranslated(lines, "tooltip.xlvlib.restricted_bow.line2");
            return lines;
        }
        List<String> gunTypes = restriction.gunTypes();
        if (gunTypes == null || gunTypes.isEmpty()) {
            return List.of();
        }
        if (gunTypes.equals(GunTypeChecker.ALL_GUN_TYPES_LIST)) {
            addLineIfTranslated(lines, "tooltip.xlvlib.restricted_all_guns.line1");
            addLineIfTranslated(lines, "tooltip.xlvlib.restricted_all_guns.line2");
            return lines;
        }
        String formatted = GunTypeChecker.formatGunTypes(gunTypes);
        addLineIfTranslated(lines, "tooltip.xlvlib.restricted_gun_types.line1");
        addLineIfTranslated(lines, "tooltip.xlvlib.restricted_gun_types.line2", formatted);
        return lines;
    }

    /** 键缺失时整行跳过；存在时按有无参数组装。 */
    private static void addLineIfTranslated(List<Component> lines, String translationKey, Object... args) {
        if (!Language.getInstance().has(translationKey)) {
            return;
        }
        lines.add(args.length == 0
                ? Component.translatable(translationKey)
                : Component.translatable(translationKey, args));
    }
}
