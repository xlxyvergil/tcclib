package com.xlxyvergil.tcclib.weapon.api;

import com.xlxyvergil.tcclib.weapon.WeaponModNbt;
import com.xlxyvergil.tcclib.registry.LibRarities;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.tcclib.weapon.WeaponModRules;
import com.xlxyvergil.tcclib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.tcclib.weapon.WeaponModSlots;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 武器改装件的公开基类（附属模组可直接继承）：普通 {@link Item}；0.3.0 起由 TCCLib 提供。
 *
 * <p>一个宿主物品可承载多个变体（{@code tcc_variant} NBT → {@link ItemVariantDefinition}），
 * 构造时用 {@code allowedVariantIds}（变体 id 的 path 部分，保序）声明本物品允许的变体。</p>
 *
 * <p><b>命名空间校验：</b>白名单存的是 path（如 {@code focus_prime}），{@link #profileOf(ItemStack)}
 * 额外要求定义命名空间 == 物品注册命名空间（内置物品为 {@code tcc}），否则伪造
 * {@code tcc_variant=other:focus_prime} 可冒用他模组定义。</p>
 *
 * <p><b>属性钩子</b>由 {@code WeaponModAttributeHandler} 在 {@code ItemAttributeModifierEvent}
 * 中收集，经 {@link #collectModifiersFor} 桥转调到 {@link #collectModifiers}；宿主只输出修饰符，
 * 不触碰实体属性。特效钩子由 {@code WeaponModEffectHandler} 经各 {@code *For} 桥分派。</p>
 */
public class WeaponModItem extends Item {

    /** 本物品允许的变体 id（path 部分），LinkedHashSet 保序。 */
    private final Set<String> variantIds;

    /**
     * @param properties        物品属性（通常 {@code stacksTo(1)}）
     * @param allowedVariantIds 允许的变体 id（path 部分），非空、无 null、无重复
     */
    public WeaponModItem(Item.Properties properties, String... allowedVariantIds) {
        super(properties);
        if (allowedVariantIds == null || allowedVariantIds.length == 0) {
            throw new IllegalArgumentException("WeaponModItem 至少需要一个变体 id");
        }
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (String variantId : allowedVariantIds) {
            if (variantId == null || variantId.isBlank()) {
                throw new IllegalArgumentException("WeaponModItem 变体 id 不能为空");
            }
            if (!set.add(variantId)) {
                throw new IllegalArgumentException("WeaponModItem 变体 id 重复：" + variantId);
            }
        }
        this.variantIds = Collections.unmodifiableSet(set);
    }

    /** 本物品允许的变体 id（不可变、保序）。 */
    public final Set<String> variantIds() {
        return this.variantIds;
    }

    /**
     * 读 {@code tcc_variant} → {@link ItemVariantDatapackSource#get}；不检查物品类型/白名单。
     *
     * @return 定义不存在或没有合法变体 NBT 时返回 {@code null}
     */
    @Nullable
    public static ItemVariantDefinition definitionOf(@Nullable ItemStack stack) {
        ResourceLocation id = WeaponModNbt.readVariantId(stack);
        return id == null ? null : ItemVariantDatapackSource.get(id);
    }

    /**
     * 合法变体 → 画像；否则 {@code null}。
     * 要求：{@code stack.getItem() == this}、定义存在、定义命名空间 == 物品注册命名空间、
     * {@link #variantIds()} 含 {@code def.id().getPath()}。
     */
    @Nullable
    public final WeaponModProfile profileOf(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getItem() != this) {
            return null;
        }
        ItemVariantDefinition definition = definitionOf(stack);
        if (definition == null) {
            return null;
        }
        ResourceLocation itemKey = ForgeRegistries.ITEMS.getKey(this);
        if (itemKey == null || !itemKey.getNamespace().equals(definition.namespace())) {
            return null;
        }
        String path = definition.id().getPath();
        if (!this.variantIds.contains(path)) {
            return null;
        }
        WeaponRestriction restriction = this.restrictionFor(path);
        return new WeaponModProfile(path, restriction == null ? WeaponRestriction.any() : restriction);
    }

    /**
     * 该变体允许装在哪些武器。默认询问 {@link WeaponModRules}（由内容模组注册的解析器，按显式优先级）；
     * 无解析器认领时回退通用。附属可直接覆写。
     */
    protected WeaponRestriction restrictionFor(String variantId) {
        return WeaponModRules.restrictionFor(variantId);
    }

    /**
     * 该变体允许装进哪些槽组（命名空间槽组 id，见 {@link WeaponModSlots}）。默认询问
     * {@link WeaponModRules} 的槽组解析器；无解析器认领时回退 {@code tcclib:normal}。
     * 返回空集合表示该变体不允许安装到任何槽位。
     */
    protected Set<ResourceLocation> slotGroupsFor(String variantId) {
        return WeaponModRules.slotGroupsFor(variantId);
    }

    /**
     * 合法画像对应的允许槽组 id（不可变、非 null）。画像为空或其变体不在本宿主白名单时返回空集合。
     * 安装准入与 NBT 结构校验都以此为准；运行期属性/特效不再检查槽组。
     */
    public final Set<ResourceLocation> allowedSlotGroups(@Nullable WeaponModProfile profile) {
        if (profile == null || !this.variantIds.contains(profile.variantId())) {
            return Set.of();
        }
        Set<ResourceLocation> declared = this.slotGroupsFor(profile.variantId());
        if (declared == null || declared.isEmpty()) {
            return Set.of();
        }
        LinkedHashSet<ResourceLocation> copy = new LinkedHashSet<>();
        for (ResourceLocation group : declared) {
            if (group != null) {
                copy.add(group);
            }
        }
        return copy.isEmpty() ? Set.of() : Collections.unmodifiableSet(copy);
    }

    /** 该画像的改装件是否允许安装到指定槽组的指定格（组未注册或下标越界为 false）。 */
    public final boolean supportsSlot(@Nullable WeaponModProfile profile, @Nullable ResourceLocation groupId, int index) {
        WeaponModSlotGroup group = WeaponModSlots.get(groupId);
        if (group == null || index < 0 || index >= group.count()) {
            return false;
        }
        return this.allowedSlotGroups(profile).contains(groupId);
    }

    /**
     * 安装者资格钩子（可绑定玩家的改装件覆写；默认任何人可装）。
     * 仅由泰辛改装页安装准入调用，参数为当前打开工作台的玩家；返回 false 时服务端拒绝放入/安装。
     */
    public boolean canBeInstalledBy(ItemStack self, @Nullable Player player) {
        return true;
    }

    /**
     * 武器兼容钩子（按改装件自身变体/NBT 限制可安装的武器，例如事件计数件的枪型限定）。
     * 默认放行；在通用槽位/类型限制之后、服务端实际放入时调用。weapon 是待安装武器栈。
     */
    public boolean canBeInstalledOn(ItemStack self, ItemStack weapon) {
        return true;
    }

    // ------------------------------------------------------------------ 属性钩子

    /**
     * 输出该变体的原生物品属性修饰符。默认空实现（纯特效宿主）。
     * 通过 {@link ModifierSink#add} 输出；同一调用内 {@code key} 必须唯一。
     */
    protected void collectModifiers(ItemStack self, ItemVariantDefinition def, WeaponModProfile profile,
                                    ModifierContext ctx, ModifierSink sink) {
    }

    /** 引擎调用桥：校验非空 / profile 与 def 匹配后转调 {@link #collectModifiers}；附属不得直接调。 */
    public final void collectModifiersFor(ItemStack self, ItemVariantDefinition def, WeaponModProfile profile,
                                          ModifierContext ctx, ModifierSink sink) {
        if (self == null || def == null || profile == null || ctx == null || sink == null) {
            return;
        }
        if (!def.id().getPath().equals(profile.variantId())) {
            return;
        }
        this.collectModifiers(self, def, profile, ctx, sink);
    }

    /**
     * 改装页左侧「武器属性加成」的展示专用扩展点，<b>只在客户端统计视图调用，绝不写入实体属性</b>。
     *
     * <p>默认直接转发 {@link #collectModifiers}：原生 Data-Driven 属性改装件（TCC 属性件/裂罅等）
     * 的属性仍只在原生通道输出一次，展示与实际主手加成同口径。功能型改装件（例如 xlvb 由自身 handler
     * 直接给持有者上实体属性的成长件/全属性件）不覆写 {@code collectModifiers}，可只覆写本方法把
     * 「当前配置/成长下会显示在属性面板上的贡献」报告给面板；这些值不会经
     * {@code WeaponModAttributeHandler} 重复施加到实体。</p>
     */
    protected void collectPanelModifiers(ItemStack self, ItemVariantDefinition def, WeaponModProfile profile,
                                         ModifierContext ctx, ModifierSink sink) {
        this.collectModifiers(self, def, profile, ctx, sink);
    }

    /** 面板展示调用桥：校验与 {@link #collectModifiersFor} 相同，只转调 {@link #collectPanelModifiers}。 */
    public final void collectPanelModifiersFor(ItemStack self, ItemVariantDefinition def, WeaponModProfile profile,
                                               ModifierContext ctx, ModifierSink sink) {
        if (self == null || def == null || profile == null || ctx == null || sink == null) {
            return;
        }
        if (!def.id().getPath().equals(profile.variantId())) {
            return;
        }
        this.collectPanelModifiers(self, def, profile, ctx, sink);
    }

    // ------------------------------------------------------------------ 特效钩子

    /** 开火（服务端、扣弹前）；触发武器为开火枪。 */
    protected void onGunFire(GunFireContext ctx) {
    }

    /** 枪械爆头（非致死与致死共用一个钩子，用 {@link GunHeadshotContext#lethal()} 区分）。 */
    protected void onGunHeadshot(GunHeadshotContext ctx) {
    }

    /** 枪械击杀（含爆头击杀）。 */
    protected void onGunKill(GunKillContext ctx) {
    }

    /** 枪械命中结算 Pre（服务端），由开火快照分派到开火枪的安装项。 */
    protected void onGunHurtPre(GunHurtContext ctx) {
    }

    /** 持有者造成近战/通用伤害（LivingHurtEvent，LOW 优先级分派）。 */
    protected void onHurt(OwnerHurtContext ctx) {
    }

    /** 持有者击杀目标（LivingDeathEvent）。 */
    protected void onLivingDeath(OwnerKillContext ctx) {
    }

    /** 开火桥：校验 ctx 非空、安装项物品为 this 且画像非空。 */
    public final void onGunFireFor(GunFireContext ctx) {
        if (ctx == null || ctx.profile() == null || ctx.installed() == null
                || ctx.installed().stack().getItem() != this) {
            return;
        }
        this.onGunFire(ctx);
    }

    /** 爆头桥。 */
    public final void onGunHeadshotFor(GunHeadshotContext ctx) {
        if (ctx == null || ctx.profile() == null || ctx.installed() == null
                || ctx.installed().stack().getItem() != this) {
            return;
        }
        this.onGunHeadshot(ctx);
    }

    /** 击杀桥。 */
    public final void onGunKillFor(GunKillContext ctx) {
        if (ctx == null || ctx.profile() == null || ctx.installed() == null
                || ctx.installed().stack().getItem() != this) {
            return;
        }
        this.onGunKill(ctx);
    }

    /** 命中 Pre 桥。 */
    public final void onGunHurtPreFor(GunHurtContext ctx) {
        if (ctx == null || ctx.profile() == null || ctx.installed() == null
                || ctx.installed().stack().getItem() != this) {
            return;
        }
        this.onGunHurtPre(ctx);
    }

    /** 受伤/伤害桥。 */
    public final void onHurtFor(OwnerHurtContext ctx) {
        if (ctx == null || ctx.profile() == null || ctx.installed() == null
                || ctx.installed().stack().getItem() != this) {
            return;
        }
        this.onHurt(ctx);
    }

    /** 击杀事件桥。 */
    public final void onLivingDeathFor(OwnerKillContext ctx) {
        if (ctx == null || ctx.profile() == null || ctx.installed() == null
                || ctx.installed().stack().getItem() != this) {
            return;
        }
        this.onLivingDeath(ctx);
    }

    // ------------------------------------------------------------------ tooltip

    /** 变体 tooltip 扩展点：只在变体定义合法时调用。默认空实现。 */
    protected void appendVariantTooltip(ItemStack self, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition def) {
    }

    // ------------------------------------------------------------------ Item 覆写

    @Override
    public Component getName(ItemStack stack) {
        ItemVariantDefinition def = definitionOf(stack);
        if (def != null) {
            return Component.translatable(def.translationKey());
        }
        return super.getName(stack).copy().withStyle(ChatFormatting.RED);
    }

    @Override
    public Rarity getRarity(ItemStack stack) {
        ItemVariantDefinition def = definitionOf(stack);
        if (def == null) {
            return Rarity.COMMON;
        }
        Rarity declared = LibRarities.get(def.rarityId());
        if (declared != null) {
            return declared;
        }
        return super.getRarity(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        ItemVariantDefinition def = definitionOf(stack);
        if (def == null) {
            tooltip.add(Component.translatable("tooltip.tcclib.invalid_variant").withStyle(ChatFormatting.RED));
            return;
        }
        if (stack.hasCustomHoverName()) {
            tooltip.add(Component.translatable(def.translationKey()).withStyle(ChatFormatting.DARK_GRAY));
        }
        this.appendVariantTooltip(stack, level, tooltip, flag, def);
    }

    /** 供子类工具：判断属性对象非空（避免重复 null 检查）。 */
    protected static boolean validModifier(Attribute attribute, AttributeModifier.Operation operation,
                                           double amount, String key) {
        return attribute != null && operation != null && key != null && !key.isEmpty() && Double.isFinite(amount)
                && Objects.nonNull(attribute);
    }
}
