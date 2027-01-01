package com.xlxyvergil.xlvlib.weapon.api;

import com.xlxyvergil.xlvlib.weapon.WeaponModNbt;
import com.xlxyvergil.xlvlib.registry.LibRarities;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlots;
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
 * 武器改装件的公开基类（附属模组可直接继承）：普通 {@link Item}；0.3.0 起由 XLVLib 提供。
 *
 * <p>普通宿主由完整槽组 ID 和定义数据共同确定；裂罅由独立实例数据确定。</p>
 *
 * <p><b>属性钩子</b>由 {@code WeaponModAttributeHandler} 在 {@code ItemAttributeModifierEvent}
 * 中收集，经 {@link #collectModifiersFor} 桥转调到 {@link #collectModifiers}；宿主只输出修饰符，
 * 不触碰实体属性。特效钩子由 {@code WeaponModEffectHandler} 经各 {@code *For} 桥分派。</p>
 */
public class WeaponModItem extends Item {

    /** A slot-group host; definitions determine accepted variants. */
    public WeaponModItem(Item.Properties properties) {
        super(properties);
    }

    /**
     * 读 {@code xlcc_variant} → {@link ItemVariantDatapackSource#get}；不检查物品类型/白名单。
     *
     * @return 定义不存在或没有合法变体 NBT 时返回 {@code null}
     */
    @Nullable
    public static ItemVariantDefinition definitionOf(@Nullable ItemStack stack) {
        ResourceLocation id = WeaponModNbt.readVariantId(stack);
        if (id == null || stack == null || !(stack.getItem() instanceof WeaponModItem)) return null;
        return WeaponModHosts.matches(stack, WeaponModHosts.header(id))
                ? com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions.get(id) : null;
    }

    /**
     * 合法变体 → 画像；否则 {@code null}。
     * 要求宿主、定义和槽组完整 ID 相互匹配。
     */
    @Nullable
    public final WeaponModProfile profileOf(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getItem() != this) {
            return null;
        }
        if (this instanceof com.xlxyvergil.xlvlib.riven.RivenItem) {
            if (com.xlxyvergil.xlvlib.util.ItemNbtHelper.getTag(stack).getBoolean("xlvlib_riven_display")) return null;
            var data = com.xlxyvergil.xlvlib.riven.RivenData.from(stack);
            if (data == null || com.xlxyvergil.xlvlib.riven.RivenPolarity.read(stack) == null) return null;
            var spec = com.xlxyvergil.xlvlib.riven.RivenTypeManager.byId(data.type());
            if (spec == null) return null;
            return new WeaponModProfile(data.type().getPath(),
                    com.xlxyvergil.xlvlib.weapon.WeaponTypeRestriction.restriction(spec),
                    Set.of(ResourceLocation.tryParse("xlvlib:normal")));
        }
        ResourceLocation id = WeaponModNbt.readVariantId(stack);
        WeaponModDefinitionHeader header = WeaponModHosts.header(id);
        if (!WeaponModHosts.matches(stack, header)) return null;
        var spec = com.xlxyvergil.xlvlib.weapon.WeaponTypeRestriction.parse(
                com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions.source().rawJson(id));
        if (spec == null) return null;
        WeaponRestriction restriction = com.xlxyvergil.xlvlib.weapon.WeaponTypeRestriction.restriction(spec);
        return new WeaponModProfile(id.getPath(), restriction, Set.of(header.identity().slotGroupId()));
    }

    /**
     * 合法画像对应的允许槽组 id（保序不可变、非 null）。画像为空或其变体不在本宿主白名单时返回空集合。
     * <b>必须</b>由变体数据包 {@code slotGroups} 显式声明归属；未声明（空集合）返回空集合，不允许安装到任何槽，
     * 不再回退旧版代码解析器或默认普通槽。安装准入与 NBT 结构校验都以此为准；运行期属性/特效不再检查槽组。
     */
    public final Set<ResourceLocation> allowedSlotGroups(@Nullable WeaponModProfile profile) {
        if (profile == null) {
            return Set.of();
        }
        Set<ResourceLocation> declared = profile.slotGroups();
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
    public final boolean canBeInstalledBy(ItemStack self, @Nullable Player player) {
        if (this instanceof com.xlxyvergil.xlvlib.riven.RivenItem) return true;
        ItemVariantDefinition def = definitionOf(self);
        if (def == null) return false;
        VariantBehavior behavior = VariantBehaviors.get(def.id());
        return behavior == null || behavior.canBeInstalledBy(self, player, def);
    }

    /**
     * 武器兼容钩子（按改装件自身变体/NBT 限制可安装的武器，例如事件计数件的枪型限定）。
     * 默认放行；在通用槽位/类型限制之后、服务端实际放入时调用。weapon 是待安装武器栈。
     */
    public final boolean canBeInstalledOn(ItemStack self, ItemStack weapon) {
        if (this instanceof com.xlxyvergil.xlvlib.riven.RivenItem) return true;
        ItemVariantDefinition def = definitionOf(self);
        if (def == null) return false;
        VariantBehavior behavior = VariantBehaviors.get(def.id());
        return behavior == null || behavior.canBeInstalledOn(self, weapon, def);
    }

    // ------------------------------------------------------------------ 属性钩子

    /**
     * 输出该变体的原生物品属性修饰符。默认空实现（纯特效宿主）。
     * 通过 {@link ModifierSink#add} 输出；同一调用内 {@code key} 必须唯一。
     */
    protected void collectModifiers(ItemStack self, ItemVariantDefinition def, WeaponModProfile profile,
                                    ModifierContext ctx, ModifierSink sink) {
        WeaponModDefaultData.collect(self, def, sink);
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
        VariantBehavior behavior = VariantBehaviors.get(def.id());
        if (behavior != null) behavior.collectModifiers(self, def, profile, ctx, sink);
        else this.collectModifiers(self, def, profile, ctx, sink);
    }

    /**
     * 改装页左侧「武器属性加成」的展示专用扩展点，<b>只在客户端统计视图调用，绝不写入实体属性</b>。
     *
     * <p>默认直接转发 {@link #collectModifiers}：原生 Data-Driven 属性改装件（XLCC 属性件/裂罅等）
     * 的属性仍只在原生通道输出一次，展示与实际主手加成同口径。功能型改装件（例如由自身处理器
     * 直接给持有者施加实体属性的成长件/全属性件）不覆写 {@code collectModifiers}，可只覆写本方法把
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
        VariantBehavior behavior = VariantBehaviors.get(def.id());
        if (behavior != null) behavior.collectPanelModifiers(self, def, profile, ctx, sink);
        else this.collectPanelModifiers(self, def, profile, ctx, sink);
    }

    // ------------------------------------------------------------------ 特效钩子
    /** 持有者造成近战/通用伤害（LivingHurtEvent，LOW 优先级分派）。 */
    protected void onHurt(OwnerHurtContext ctx) {
    }

    /** 持有者击杀目标（LivingDeathEvent）。 */
    protected void onLivingDeath(OwnerKillContext ctx) {
    }

    /** 受伤/伤害桥。 */
    public final void onHurtFor(OwnerHurtContext ctx) {
        if (ctx == null || ctx.profile() == null || ctx.installed() == null
                || ctx.installed().stack().getItem() != this) {
            return;
        }
        com.xlxyvergil.xlvlib.effect.TriggeredEffects.apply(ctx.attacker(), ctx.modStack(),
                com.xlxyvergil.xlvlib.effect.TriggeredEffects.ON_OWNER_HURT);
        WeaponModEffectTypes.apply(ctx);
        var definition = definitionOf(ctx.modStack());
        var behavior = definition == null ? null : VariantBehaviors.get(definition.id());
        if (behavior != null) behavior.onHurt(ctx);
        else this.onHurt(ctx);
    }

    /** 击杀事件桥。 */
    public final void onLivingDeathFor(OwnerKillContext ctx) {
        if (ctx == null || ctx.profile() == null || ctx.installed() == null
                || ctx.installed().stack().getItem() != this) {
            return;
        }
        com.xlxyvergil.xlvlib.effect.TriggeredEffects.apply(ctx.attacker(), ctx.modStack(),
                com.xlxyvergil.xlvlib.effect.TriggeredEffects.ON_OWNER_KILL);
        WeaponModEffectTypes.apply(ctx);
        var definition = definitionOf(ctx.modStack());
        var behavior = definition == null ? null : VariantBehaviors.get(definition.id());
        if (behavior != null) behavior.onLivingDeath(ctx);
        else this.onLivingDeath(ctx);
    }

    // ------------------------------------------------------------------ tooltip

    /** 变体 tooltip 扩展点：只在变体定义合法时调用。默认空实现。 */
    protected void appendVariantTooltip(ItemStack self, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, ItemVariantDefinition def) {
        WeaponModDefaultData.appendTooltip(self, def, tooltip);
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
            tooltip.add(Component.translatable("tooltip.xlvlib.invalid_variant").withStyle(ChatFormatting.RED));
            return;
        }
        if (stack.hasCustomHoverName()) {
            tooltip.add(Component.translatable(def.translationKey()).withStyle(ChatFormatting.DARK_GRAY));
        }
        VariantBehavior behavior = VariantBehaviors.get(def.id());
        if (behavior != null) behavior.appendTooltip(stack, level, tooltip, flag, def);
        else this.appendVariantTooltip(stack, level, tooltip, flag, def);
    }

    /** 供子类工具：判断属性对象非空（避免重复 null 检查）。 */
    protected static boolean validModifier(Attribute attribute, AttributeModifier.Operation operation,
                                           double amount, String key) {
        return attribute != null && operation != null && key != null && !key.isEmpty() && Double.isFinite(amount)
                && Objects.nonNull(attribute);
    }
}
