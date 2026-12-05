package com.xlxyvergil.tcclib.client;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.annotation.Nullable;

import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.api.items.IBindable;
import com.xlxyvergil.tcclib.compat.maid.MaidCompat;
import com.xlxyvergil.tcclib.items.BaseCurioItem;
import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import com.xlxyvergil.tcclib.util.GunTypeChecker;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 本库的客户端 tooltip 基座行为。
 *
 * <p>由旧工程的 {@code TaczCuriosClientTooltip} 移植改名而来，做了两件事：</p>
 * <ol>
 *   <li><b>删掉一切内容物品牌的 {@code instanceof}</b>（绑定类饰品改走 {@link IBindable}，
 *       成就/进化条件这类纯内容逻辑整体迁回内容模组），本类只保留「任何内容模组都用得上」的部分。</li>
 *   <li>新增 {@link #extraLines(ItemStack, TooltipBuilder)} 扩展钩子：内容模组注册
 *       {@link TooltipExtension} 后即可在物品 tooltip 末尾追加自己的行，本库不感知其内容。</li>
 * </ol>
 *
 * <p>本类是<b>普通工具类</b>，不挂事件订阅；事件注册统一在 {@link CurioTooltipHandler}。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class LibClientTooltip {

    /**
     * 本库语言键的默认前缀（完整键形如 {@code tooltip.tcclib.restricted_melee.line1}）。
     * 与稀有度键 {@code tooltip.<namespace>.rarity.<path>} 同一套前缀规则。
     */
    public static final String DEFAULT_LANG_PREFIX = "tooltip.tcclib";

    private static final List<TooltipExtension> EXTENSIONS = new CopyOnWriteArrayList<>();

    private static volatile String langPrefix = DEFAULT_LANG_PREFIX;

    private LibClientTooltip() {}

    // ------------------------------------------------------------ 语言键前缀

    /**
     * 让内容模组复用自己已有的语言键前缀（例如旧的 {@code "tcc.tooltip"}）。
     * 传入后所有限制行改用 {@code <prefix>.restricted_melee.line1} 这类键，
     * 迁移期不必把语言文件搬家。
     */
    public static void bindLangPrefix(String prefix) {
        if (prefix == null || prefix.isBlank()) {
            return;
        }
        langPrefix = prefix.replaceAll("\\.$", "");
    }

    /** 当前语言键前缀。 */
    public static String langPrefix() {
        return langPrefix;
    }

    private static String key(String suffix) {
        return langPrefix + "." + suffix;
    }

    // ---------------------------------------------------------------- 扩展钩子

    /** 内容模组的 tooltip 扩展：在物品 tooltip 末尾追加自己的行。 */
    @FunctionalInterface
    public interface TooltipExtension {

        /**
         * @param stack   正在渲染的物品
         * @param builder 链式构造器，可直接 {@code builder.line(...)}；也可以忽略 builder 自己改列表
         */
        void append(ItemStack stack, TooltipBuilder builder);
    }

    /** 注册扩展（幂等去重，重复注册同一个实例不会加两次）。 */
    public static void registerExtension(TooltipExtension extension) {
        if (extension != null && !EXTENSIONS.contains(extension)) {
            EXTENSIONS.add(extension);
        }
    }

    /** 注销扩展。 */
    public static void unregisterExtension(TooltipExtension extension) {
        EXTENSIONS.remove(extension);
    }

    /** 清空扩展（仅供测试/重载）。 */
    public static void clearExtensions() {
        EXTENSIONS.clear();
    }

    /**
     * 扩展钩子入口：把所有已注册的 {@link TooltipExtension} 依次跑一遍。
     * <p>单个扩展抛异常只记日志并继续下一个，不允许一个内容模组的 bug 让整个 tooltip 消失。</p>
     */
    public static void extraLines(ItemStack stack, TooltipBuilder builder) {
        for (TooltipExtension extension : EXTENSIONS) {
            try {
                extension.append(stack, builder);
            } catch (RuntimeException e) {
                Tcclib.LOGGER.error("[tcclib] tooltip 扩展 {} 抛异常，已跳过", extension.getClass().getName(), e);
            }
        }
    }

    // ---------------------------------------------------------------- 绑定提示

    /**
     * 已绑定饰品的提示行（替代旧实现里对 {@code BoundCurioItem} 的 instanceof）。
     * <p>物品实现 {@link IBindable} 且 {@link IBindable#isBound(ItemStack)} 为真时，
     * 追加 {@link IBindable#getBindHint(ItemStack)}；返回 {@code null} 则用本库兜底键
     * {@code <prefix>.bound}。</p>
     */
    public static void appendBindHint(ItemStack stack, List<Component> tooltip) {
        if (stack == null || stack.isEmpty() || tooltip == null) {
            return;
        }
        if (!(stack.getItem() instanceof IBindable bindable) || !bindable.isBound(stack)) {
            return;
        }
        Component hint = bindable.getBindHint(stack);
        String fallbackKey = key("bound");
        if (hint == null) {
            if (!net.minecraft.locale.Language.getInstance().has(fallbackKey)) {
                return;
            }
            hint = Component.translatable(fallbackKey);
        }
        tooltip.add(hint.copy().withStyle(ChatFormatting.RED, ChatFormatting.ITALIC));
    }

    // ---------------------------------------------------------------- 限制行

    /**
     * 武器类型限制行（限定近战 / 限定全部枪械 / 限定若干枪械）。
     * <p>旧实现把这三行插在物品名下方（index 1），这里只负责产出文本，插入位置由
     * {@link CurioTooltipHandler} 决定，保持旧行为。</p>
     *
     * @return 0~2 行；无限制返回空列表
     */
    public static List<Component> restrictionLines(ItemStack stack) {
        if (!(stack.getItem() instanceof BaseCurioItem curioItem)) {
            return List.of();
        }
        List<String> restriction = curioItem.getWeaponTypeRestriction(stack);
        if (restriction == null || restriction.isEmpty()) {
            return List.of();
        }
        return buildRestrictionComponents(restriction);
    }

    /**
     * 「限定：xxx」统一两行：前缀一行、内容一行。
     *
     * <p>每一行都先查语言文件里有没有这个键：缺键时整行跳过，绝不把 raw key 直接塞进 tooltip。</p>
     */
    private static List<Component> buildRestrictionComponents(List<String> restriction) {
        List<Component> lines = new ArrayList<>(2);
        if (restriction.size() == 1 && "melee".equals(restriction.get(0))) {
            addLineIfTranslated(lines, key("restricted_melee.line1"));
            addLineIfTranslated(lines, key("restricted_melee.line2"));
            return lines;
        }
        if (restriction.equals(GunTypeChecker.ALL_GUN_TYPES_LIST)) {
            addLineIfTranslated(lines, key("restricted_all_guns.line1"));
            addLineIfTranslated(lines, key("restricted_all_guns.line2"));
            return lines;
        }
        String gunTypes = GunTypeChecker.formatGunTypes(restriction);
        addLineIfTranslated(lines, key("restricted_gun_types.line1"));
        addLineIfTranslated(lines, key("restricted_gun_types.line2"), gunTypes);
        return lines;
    }

    /**
     * 键缺失时整行跳过（P1 缺键保护）；存在时按有无参数组装。
     */
    private static void addLineIfTranslated(List<Component> lines, String translationKey, Object... args) {
        if (!net.minecraft.locale.Language.getInstance().has(translationKey)) {
            return;
        }
        lines.add(args.length == 0
                ? Component.translatable(translationKey)
                : Component.translatable(translationKey, args));
    }

    // ---------------------------------------------------------------- 佩戴者

    /** 客户端当前语言（{@code en_us} / {@code zh_cn} ...），异常时回落 {@code en_us}。 */
    public static String getClientLocale() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getLanguageManager() != null) {
                return mc.getLanguageManager().getSelected();
            }
        } catch (Exception ignored) {
            // 极早期（语言管理器尚未就绪）时静默回落
        }
        return "en_us";
    }

    /**
     * 解析当前 tooltip 里这只饰品「戴在谁身上」。
     * <ol>
     *   <li>当前打开的是女仆界面（含女仆 Curios 界面）→ 取界面绑定的女仆，免遍历世界；</li>
     *   <li>其它场景（创造物品栏 / 背包 / 玩家 Curios 界面）→ 玩家自己。</li>
     * </ol>
     *
     * @return 佩戴者；没有佩戴者返回 {@code null}
     */
    @Nullable
    public static LivingEntity resolveWearer(ItemStack stack) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) {
            return null;
        }
        LivingEntity maid = MaidCompat.resolveScreenMaid(mc.screen);
        if (maid != null && isEquippedWith(maid, stack)) {
            return maid;
        }
        Player player = mc.player;
        if (player != null && isEquippedWith(player, stack)) {
            return player;
        }
        return null;
    }

    /** 该实体身上是否戴着同一物品。 */
    private static boolean isEquippedWith(LivingEntity entity, ItemStack stack) {
        return !CurioSearchHelper.findFirstEquippedStack(entity, s -> ItemStack.isSameItem(s, stack)).isEmpty();
    }
}
