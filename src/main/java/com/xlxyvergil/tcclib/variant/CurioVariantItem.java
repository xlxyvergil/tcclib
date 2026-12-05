package com.xlxyvergil.tcclib.variant;

import com.xlxyvergil.tcclib.items.BaseCurioItem;
import com.xlxyvergil.tcclib.registry.LibRarities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import top.theillusivec4.curios.api.SlotContext;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 变体饰品的通用物品基类（契约见 SPLIT-PLAN §13.2 / §13.10）。
 *
 * <p><b>本类是具体类，不是抽象类</b>：内容模组直接 {@code new CurioVariantItem(properties)} 注册
 * 自己的 26 个饰品 id，变体的差异全部来自物品 NBT（{@link VariantNbt}）与数据包定义
 * （{@link VariantDefinition}），类里<b>不注册任何具体物品</b>，也不引用任何内容模组的物品常量。</p>
 *
 * <p><b>数据状态的表现（无效即无效，不回落任何默认变体）：</b></p>
 * <ul>
 *   <li>没有 NBT / NBT 非法（{@link VariantNbt#read} 返回 {@code null}）或数据包查不到定义：
 *       物品被视为<b>无效物品</b>——不可装备（{@link #canEquip} 返回 {@code false}）、
 *       译名保留父类文本但整体染红、稀有度固定 {@link Rarity#COMMON}、
 *       tooltip 追加 {@code tooltip.tcclib.invalid_variant} 红字、
 *       不声明也不施加任何变体属性/副作用，模型谓词取安全值 0
 *       （内容模组把根模型指向不存在的贴图即可渲染成「紫黑格」）。</li>
 *   <li>NBT 与定义都合法：译名、稀有度、槽位、tooltip、属性全部走定义。</li>
 * </ul>
 *
 * <p><b>槽位：</b>变体写了 {@code slot} 时，只允许装进该栏位；没写时完全回落父类的标签机制
 * （{@code data/curios/tags/items/<slot>.json}）。注意两项检查是「与」关系：内容模组仍必须把物品
 * 登记进对应栏位的标签，否则父类 {@code isAllowedInSlot} 会拒绝。</p>
 *
 * <p><b>属性：</b>变体定义里的 {@code attributes} 由 {@link VariantModifier} 施加与卸载
 * （修饰符 UUID 从「变体 id + 属性 id」确定性派生，见 {@link VariantModifier#derive}）。
 * 施加挂在父类的 {@code applySideEffects} 上而不是声明通道里：父类的属性声明按
 * 「实体 + tick」缓存，声明通道可能整帧被跳过，而副作用每次真正施加都会执行。</p>
 *
 * <p><b>卸载路径：</b>父类钩子 {@code removeModifiers(LivingEntity)} 已覆盖为分发到
 * {@link #removeVariantModifiers}——该钩子只拿得到实体、拿不到物品栈，所以内容模组在这里
 * 按变体摘掉自己那几组写死的 UUID（默认空实现，本库没有变体属性要走这条路）。
 * 需要按变体 id 精确摘除、或调用方手上还持有物品栈时，用 {@link #removeAllVariantModifiers}，
 * 它把 UUID 从「变体 id + 属性 id」重算出来再摘。</p>
 */
public class CurioVariantItem extends BaseCurioItem {

    public CurioVariantItem(Properties properties) {
        super(properties);
    }

    // ------------------------------------------------------------------ 变体查询

    /**
     * 取该物品栈上的变体定义。
     *
     * <p>三步都过才算合法：{@link VariantNbt#read} 非 {@code null}（有 {@code tcc_variant} 且 id 非空）、
     * 变体 id 能在数据包里查到定义。任一步失败返回 {@code null}，调用方据此降级。</p>
     *
     * @param stack 目标物品；{@code null} 或空返回 {@code null}
     */
    @Nullable
    public static VariantDefinition definitionOf(@Nullable ItemStack stack) {
        VariantNbt variant = VariantNbt.read(stack);
        return variant == null ? null : VariantDatapackSource.get(variant.variantId());
    }

    /**
     * 取该物品栈的 NBT 变体数据（不查数据包）。
     *
     * @param stack 目标物品；没有合法 NBT 返回 {@code null}
     */
    @Nullable
    public static VariantNbt variantOf(@Nullable ItemStack stack) {
        return VariantNbt.read(stack);
    }

    // ------------------------------------------------------------------ 名称 / 稀有度

    /**
     * 译名走变体定义的 {@link VariantDefinition#translationKey()}；
     * 没有合法变体时保留父类原始译名，<b>但整体染红</b>，让玩家一眼看出这件物品无效。
     *
     * <p>刻意<b>不覆写</b> {@code getDescriptionId()}：数据包重载、翻译键缺失时，
     * 保留原版回落链路比自造一套更稳。</p>
     */
    @Override
    public Component getName(ItemStack stack) {
        VariantDefinition definition = definitionOf(stack);
        if (definition == null) {
            // 保留父类译名（不回退成原始键名），只加红色样式：无效物品必须一眼可辨
            return super.getName(stack).copy().withStyle(ChatFormatting.RED);
        }
        return Component.translatable(definition.translationKey());
    }

    /**
     * 稀有度：变体写了 {@code rarity} 且该稀有度已在 {@link LibRarities} 登记时用它；
     * 没有合法变体时固定返回 {@link Rarity#COMMON}，<b>不回落父类</b>——
     * 不给无效物品任何「看起来正常」的稀有度；有定义但没写稀有度时才回落原版逻辑
     * （{@code Properties#rarity}，默认 {@link Rarity#COMMON}）。
     */
    /**
     * 1.21.1：{@code Item} 不再有 {@code getRarity(ItemStack)} 可覆写——物品栈的稀有度改由
     * {@code DataComponents.RARITY} 组件取值。因此稀有度不再通过「覆写方法」给出，
     * 而是在造栈时写进组件（见 {@link #applyVariantRarity}，由 {@link VariantStacks} 统一调用），
     * 语义与旧实现一致：无效物品固定 {@link Rarity#COMMON}，有定义时用定义里的稀有度。
     */
    public static Rarity variantRarity(@Nullable ItemStack stack) {
        VariantDefinition definition = definitionOf(stack);
        if (definition == null || definition.rarityId() == null) {
            return Rarity.COMMON;
        }
        Rarity declared = LibRarities.get(definition.rarityId());
        return declared == null ? Rarity.COMMON : declared;
    }

    /** 把变体稀有度写进 {@code DataComponents.RARITY}，让工具提示颜色与创造页分组跟定义一致。 */
    public static void applyVariantRarity(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        stack.set(DataComponents.RARITY, variantRarity(stack));
    }

    // ------------------------------------------------------------------ tooltip

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        VariantDefinition definition = definitionOf(stack);
        if (definition == null) {
            // 无效物品：父类 tooltip 已追加，这里只补一行红字说明数据缺失（不回退任何默认变体）
            tooltip.add(Component.translatable("tooltip.tcclib.invalid_variant").withStyle(ChatFormatting.RED));
            return;
        }
        // 被铁砧改名 / 自定义名覆盖时，补一行变体原名，否则玩家无法分辨手里是哪件变体
        if (stack.has(DataComponents.CUSTOM_NAME)) {
            tooltip.add(Component.translatable(definition.translationKey()).withStyle(ChatFormatting.DARK_GRAY));
        }
        appendVariantTooltip(stack, context.level(), tooltip, flag, definition);
    }

    /**
     * 内容模组的 tooltip 扩展点：在这里追加模组自己的行（属性行、风味文本等）。
     *
     * <p>只在变体定义合法时被调用，因此可以直接信任 {@code definition} 非空。
     * 默认空实现，与父类的 {@code applySideEffects} 同一性质——这是留给子类的扩展位，不是占位桩。</p>
     */
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, VariantDefinition definition) {
    }

    // ------------------------------------------------------------------ 槽位

    /**
     * 没有合法变体定义时<b>直接返回 {@code false}</b>：裸物品（无 NBT / NBT 非法 / 数据包查不到定义）
     * 视为无效物品，绝不允许装备，也不回落到父类的那套检查。
     *
     * <p>变体声明了 {@code slot} 时，要求当前栏位标识与其一致，之后仍走父类的完整检查
     * （标签白名单、同物品只许一件）。父类的 {@code isAllowedInSlot} 是 {@code static}，
     * 无法覆写，所以这里做「前置与运算」，而不是替换槽位判断。</p>
     */
    @Override
    public boolean canEquip(SlotContext slotContext, ItemStack stack) {
        VariantDefinition definition = definitionOf(stack);
        // 无效物品必须装不上去：这是「无变体 = 无效」语义的核心，不允许任何父类回落
        if (definition == null) {
            return false;
        }
        if (definition.slot() != null && !definition.slot().equals(slotContext.identifier())) {
            return false;
        }
        return super.canEquip(slotContext, stack);
    }

    // ------------------------------------------------------------------ 属性（VariantModifier 接管）

    /**
     * 声明变体属性：分发到 {@link #declareVariantModifiers}。
     *
     * <p>本方法在父类的收集模式里运行（{@code AttributeHelper.collectDeclarations}），
     * 只登记、不施加；真正的写入由 {@link #applySideEffects} 交给 {@link VariantModifier}。</p>
     */
    @Override
    protected void declareModifiers(LivingEntity entity, ItemStack stack) {
        VariantDefinition definition = definitionOf(stack);
        // 刻意：无效物品既不声明任何修饰符，也不走内容侧的声明钩子
        if (definition == null) {
            return;
        }
        declareVariantModifiers(entity, stack, definition);
    }

    /**
     * 属性声明的扩展点：默认空实现。
     *
     * <p>变体属性的实际施加不在这里，而在 {@link #applySideEffects}（见类 javadoc）。
     * 保留这个钩子是给内容模组按「声明通道」参与属性面板的机会，本库自己不占用。</p>
     */
    protected void declareVariantModifiers(LivingEntity entity, ItemStack stack, VariantDefinition definition) {
    }

    /**
     * 真正施加变体属性：{@link VariantModifier#apply} 按 {@link VariantDefinition#attributes()}
     * 逐条写入瞬时修饰符，同一 UUID 先摘再加，因此重复调用是幂等的。
     *
     * <p>放在副作用通道而不是声明通道的原因：父类的声明结果按「实体 + tick」缓存，
     * 缓存命中时声明根本不会重跑；而副作用在每一次真正施加（装备、切枪、配置重放）时都会执行。
     * 变体定义的数值可能随数据包重载变化，走这条通道才能保证「改了定义、下次刷新即生效」。</p>
     */
    @Override
    protected void applySideEffects(LivingEntity entity, ItemStack stack) {
        VariantDefinition definition = definitionOf(stack);
        // 刻意：无效物品不得施加任何修饰符，也不调用任何内容侧副作用钩子
        if (definition == null) {
            return;
        }
        VariantModifier.apply(entity, definition);
    }

    /**
     * 父类钩子：分发到 {@link #removeVariantModifiers}，由内容模组摘掉自己的变体 UUID。
     *
     * <p>这个方法只拿得到 {@code LivingEntity}，拿不到物品栈，因此无法知道这是哪个变体、
     * 也就无法从变体定义重算 UUID——内容模组在这里摘的是「自己写死了哪几个 UUID」。
     * 需要按变体 id 精确摘除时改走 {@link #removeAllVariantModifiers}。
     * 也不要在这里遍历实体上的全部属性硬清：开销高，且会误删其它饰品的修饰符。</p>
     */
    @Override
    protected void removeModifiers(LivingEntity entity) {
        removeVariantModifiers(entity);
    }

    /** 与 {@link #declareVariantModifiers} 配对的移除扩展点；默认空实现——本库没有变体属性要摘，内容模组按自己写死的 UUID 摘除。 */
    protected void removeVariantModifiers(LivingEntity entity) {
    }

    /**
     * 卸载某件变体饰品在本体上挂的全部属性修饰符。
     *
     * <p><b>调用时机：</b>调用方（装备事件处理）在 <b>栈还在手上</b>时调用本方法，
     * 优先传 {@code definition}（数据包里可能已经查不到了，比如定义被删）；只有 {@code variantId}
     * 时也能工作，因为 UUID 是重算出来的，见 {@link VariantModifier#remove(LivingEntity, ResourceLocation)}。</p>
     *
     * <p>不需要任何缓存：同一变体同一属性每次重算都是同一个 UUID，所以「卸下」只是再算一遍再摘一次。</p>
     *
     * @param entity    挂载该饰品的生物；{@code null} 直接返回
     * @param variantId 变体 id；{@code null} 直接返回（没有 id 就什么都不敢删）
     * @param definition 变体定义，可用于免除遍历全部注册属性；{@code null} 时退化为遍历
     */
    public static void removeAllVariantModifiers(LivingEntity entity, @Nullable ResourceLocation variantId,
                                                 @Nullable VariantDefinition definition) {
        if (entity == null || variantId == null) {
            return;
        }
        if (definition != null) {
            VariantModifier.remove(entity, definition);
            return;
        }
        VariantModifier.remove(entity, variantId);
    }
}
