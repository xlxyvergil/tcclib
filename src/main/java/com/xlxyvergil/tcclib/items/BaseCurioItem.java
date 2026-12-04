package com.xlxyvergil.tcclib.items;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import com.xlxyvergil.tcclib.config.LibConfig;
import com.xlxyvergil.tcclib.gun.TaczCache;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.tcclib.util.GunTypeChecker;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Vanishable;
import net.minecraftforge.common.util.LazyOptional;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurio.DropRule;
import top.theillusivec4.curios.api.type.capability.ICurioItem;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 全部饰品的公共基类：互斥判定、栏位校验、属性声明的收集与幂等施加。
 * <p>
 * 配置读取统一走 {@link LibConfig}（跨族共享的唯一一段），本类不再认识任何内容模组的配置类；
 * 互斥判定的唯一实现是 {@link com.xlxyvergil.tcclib.util.LibConflicts}（本库与各内容模组的组表合并后按 path 比对）。
 * </p>
 */
public abstract class BaseCurioItem extends Item implements ICurioItem, Vanishable {

    /**
     * 配置加载/重载（含客户端接收服务端配置）后调用，重建互斥表。
     *
     * <p>本类<b>不再自己缓存</b>互斥表：判定统一交给 {@link com.xlxyvergil.tcclib.util.LibConflicts}，
     * 它同时保存本库与各内容模组推送的组表，并按「去命名空间只留 path」归一化后比较
     * （拆分后物品命名空间会在 {@code tcc} 与 {@code xlvergilbaubles} 之间变化，全限定名一比就永远对不上）。
     * 这里保留方法只是为了让既有的重载调用点不用改。</p>
     */
    public static synchronized void reloadConflicts() {
        com.xlxyvergil.tcclib.util.LibConflicts.rebuild();
    }

    public BaseCurioItem(Properties properties) {
        super(properties);
    }

    @Override
    public DropRule getDropRule(SlotContext slotContext, DamageSource source, int lootingLevel, boolean recentlyHit, ItemStack stack) {
        return DropRule.DEFAULT;
    }

    @Override
    public boolean canBeHurtBy(DamageSource source) {
        return false;
    }

    @Override
    public void curioTick(SlotContext slotContext, ItemStack stack) {
    }

    @Override
    public void onEquip(SlotContext slotContext, ItemStack prevStack, ItemStack stack) {
        LivingEntity entity = slotContext.entity();
        applyDeclaredEffects(entity, stack);

        TaczCache.refreshHands(entity);
    }

    @Override
    public void onUnequip(SlotContext slotContext, ItemStack newStack, ItemStack stack) {
        LivingEntity entity = slotContext.entity();
        removeModifiers(entity);

        TaczCache.refreshHands(entity);
    }

    @Override
    public boolean canEquip(SlotContext slotContext, ItemStack stack) {
        String slotId = slotContext.identifier();
        LivingEntity entity = (LivingEntity) slotContext.entity();
        if (!isAllowedInSlot(slotId, stack)) {
            return false;
        }
        if (isSameItemAlreadyWorn(entity, slotContext, stack)) {
            return false;
        }

        // 互斥判定走 LibConflicts：它把注册名归一化成 path 再比，命名空间变化不影响结果；
        // 同组成员（含物品自身）互相冲突，语义沿用旧实现，见 LibConflicts 的 javadoc。
        LazyOptional<ICuriosItemHandler> curiosInventory = CuriosApi.getCuriosInventory(entity);
        Boolean hasConflict = curiosInventory.map(inv -> {
            var handlerOpt = inv.getStacksHandler(slotId);
            if (handlerOpt.isPresent()) {
                var handler = handlerOpt.orElse(null);
                for (int i = 0; i < handler.getSlots(); i++) {
                    if (i == slotContext.index()) continue;
                    ItemStack slotStack = handler.getStacks().getStackInSlot(i);
                    if (!slotStack.isEmpty() && com.xlxyvergil.tcclib.util.LibConflicts.isConflicting(stack, slotStack)) {
                        return true;
                    }
                }
            }
            return false;
        }).orElse(false);

        return !hasConflict;
    }

    @Override
    public boolean canEquipFromUse(SlotContext slotContext, ItemStack stack) {
        return canEquip(slotContext, stack);
    }

    /**
     * 属性行由各饰品在 {@code appendHoverText} 里手写（统一走 {@code formatModifierTooltip}），
     * 所以官方属性段整段关掉：官方段只能追加在 tooltip 末尾、位置不可控，
     * 全属性加成类饰品会把每个属性各展开一行、长达上百行，且按「佩戴时当前是否生效」求值，没拿枪时整段消失。
     * 属性面板里的来源图标不受影响，那边用的是 {@code getAttributeModifiers}。
     */
    @Override
    public List<Component> getAttributesTooltip(List<Component> tooltips, ItemStack stack) {
        return List.of();
    }

    /**
     * 本模组的饰品只认自己声明过的栏位，即 data/curios/tags/items/&lt;slot&gt;.json 里登记的物品标签。
     * Curios 的 {@code isStackValid} 里写死了 {@code id.equals("curio") || slots.contains(id) || slots.contains("curio")}，
     * 通用「curio」栏位接受任何饰品；本模组的栏位分开设计（Tacz饰品栏 / 逐火之蛾 / 神之键 / 空白之键），
     * 因此不属于该饰品的栏位（含通用「curio」）一律拒绝。
     */
    protected static boolean isAllowedInSlot(String identifier, ItemStack stack) {
        if (identifier == null || identifier.equals(CURIO_GENERIC_SLOT)) {
            return false;
        }
        return stack.is(slotTag(identifier));
    }

    private static TagKey<Item> slotTag(String identifier) {
        return SLOT_TAGS.computeIfAbsent(identifier,
            id -> ItemTags.create(new ResourceLocation(CuriosApi.MODID, id)));
    }

    /** Curios 的通用栏位标识；该栏位按 Curios 设计接受一切饰品，本模组不使用。 */
    private static final String CURIO_GENERIC_SLOT = "curio";

    /** 栏位到物品标签的缓存（Curios 同款：curios:&lt;slot&gt;）。 */
    private static final Map<String, TagKey<Item>> SLOT_TAGS = new ConcurrentHashMap<>();

    /**
     * 同一件饰品不允许同时占两个槽位：修饰符 UUID 按物品固定（客户端来源图标也按物品匹配），
     * 装两件会互相覆盖，面板上只剩一个来源图标。
     */
    private static boolean isSameItemAlreadyWorn(LivingEntity entity, SlotContext slotContext, ItemStack stack) {
        if (entity == null || stack.isEmpty()) {
            return false;
        }
        return CuriosApi.getCuriosInventory(entity).map(inv -> {
            for (Map.Entry<String, ICurioStacksHandler> entry : inv.getCurios().entrySet()) {
                ICurioStacksHandler handler = entry.getValue();
                for (int i = 0; i < handler.getSlots(); i++) {
                    if (i == slotContext.index() && entry.getKey().equals(slotContext.identifier())) {
                        continue;
                    }
                    ItemStack worn = handler.getStacks().getStackInSlot(i);
                    if (!worn.isEmpty() && worn.getItem() == stack.getItem()) {
                        return true;
                    }
                }
            }
            return false;
        }).orElse(false);
    }

    public final void refreshEffects(LivingEntity entity, ItemStack stack) {
        rebuildEffects(entity, stack);
        TaczCache.refreshHands(entity);
    }

    /**
     * 重建属性效果（先移除再重新施加），但不触发 TACZ 缓存变更事件。
     * 供批量刷新入口统一调用，避免逐个饰品重复触发昂贵的缓存重算。
     */
    public final void rebuildEffects(LivingEntity entity, ItemStack stack) {
        removeModifiers(entity);
        applyDeclaredEffects(entity, stack);
    }

    /** 仅重算属性修饰符，不清理旧效果、不触发 TACZ 事件。 */
    public final void reapplyEffects(LivingEntity entity, ItemStack stack) {
        applyDeclaredEffects(entity, stack);
    }

    /**
     * 声明该饰品在当前条件下应当施加的属性修饰符，只计算、不写入实体。
     * 由 declareModifiers 经 AttributeHelper.collectDeclarations 的收集模式汇总而来，同一份数据两处使用：
     * 一是真正施加，二是经 {@code CurioAttributeModifierEvent} 交给 Curios 官方通道，
     * 属性面板与工具提示据此把修饰符映射回佩戴的饰品栈（来源图标 / 官方属性行）。
     */
    public final Multimap<Attribute, AttributeModifier> declaredEffects(LivingEntity entity, ItemStack stack) {
        if (entity == null || stack.isEmpty()) {
            return LinkedHashMultimap.create();
        }
        // 面板与工具提示会在一帧内多次查询同一件饰品；按（实体 + tick）缓存，避免逐帧重跑全部声明。
        DeclarationCache cache = DECLARATION_CACHE.get();
        if (cache.entity != entity || cache.tick != entity.tickCount) {
            cache.entity = entity;
            cache.tick = entity.tickCount;
            cache.byStack.clear();
        }
        Multimap<Attribute, AttributeModifier> cached = cache.byStack.get(stack);
        if (cached != null) {
            return cached;
        }
        Multimap<Attribute, AttributeModifier> declared =
            AttributeHelper.collectDeclarations(() -> declareModifiers(entity, stack));
        cache.byStack.put(stack, declared);
        return declared;
    }

    /**
     * 施加 declaredEffects 的结果，再执行声明之外的副作用。
     * 逐个按 UUID 比对后再写入，值与运算方式都没变就跳过，避免切枪、击杀结算这类高频刷新
     * 白白替属性实例打脏标记（丢脏即重算 + 额外同步包）。
     */
    public final void applyDeclaredEffects(LivingEntity entity, ItemStack stack) {
        if (entity == null) {
            return;
        }
        Multimap<Attribute, AttributeModifier> declared = declaredEffects(entity, stack);
        for (Map.Entry<Attribute, AttributeModifier> entry : declared.entries()) {
            applyIfChanged(entity, entry.getKey(), entry.getValue());
        }
        applySideEffects(entity, stack);
    }

    /** 用 Curios 同款原语写入单个修饰符；值/方式未变化时不写。 */
    private static void applyIfChanged(LivingEntity entity, Attribute attribute, AttributeModifier modifier) {
        AttributeInstance instance = entity.getAttributes().getInstance(attribute);
        if (instance == null) {
            return;
        }
        AttributeModifier existing = instance.getModifier(modifier.getId());
        if (existing != null
            && existing.getAmount() == modifier.getAmount()
            && existing.getOperation() == modifier.getOperation()) {
            return;
        }
        instance.addTransientModifier(modifier);
    }

    /**
     * 让本 tick 的声明缓存失效，强制下一次 {@link #declaredEffects} 重新求值。
     *
     * <p><b>为什么必须有这个方法：</b>{@code CurioEffectRefresher} 的刷新是"先写后读"两遍——
     * 第一遍重建写方（自身属性依赖别的东西的饰品），第二遍重算读方（依赖其它属性值的饰品）。
     * 但声明缓存按 (实体, tick) 记忆，同一 tick 内第二遍会直接命中第一遍的结果，
     * 于是"跨饰品属性链即时同步"会退化成滞后一 tick；若此后没人再触发刷新，就一直不收敛。</p>
     *
     * <p>清除范围限于该实体（缓存本身按线程隔离），成本只有一次 map 清空。</p>
     */
    public static void invalidateDeclarationCache(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        DeclarationCache cache = DECLARATION_CACHE.get();
        if (cache.entity == entity) {
            cache.entity = null;
            cache.tick = Integer.MIN_VALUE;
            cache.byStack.clear();
        }
    }

    /** 声明之外的副作用（直接下发药水效果等）写在这里，只在真正施加时调用，收集模式下不执行。 */
    protected void applySideEffects(LivingEntity entity, ItemStack stack) {
    }

    /** declaredEffects 的每线程缓存。客户端与集成服务端可能共用静态字段，必须按线程隔离。 */
    private static final ThreadLocal<DeclarationCache> DECLARATION_CACHE =
        ThreadLocal.withInitial(DeclarationCache::new);

    private static final class DeclarationCache {
        private LivingEntity entity;
        private int tick = Integer.MIN_VALUE;
        private final Map<ItemStack, Multimap<Attribute, AttributeModifier>> byStack = new IdentityHashMap<>();
    }

    /** 属性效果是否已改为事件驱动：不在 curioTick 里每 tick 重算，由切枪、装备变更等事件统一刷新。默认 false。 */
    public boolean isEventDriven() {
        return false;
    }

    /**
     * 该饰品的效果是否依赖其它属性的当前值。依赖则需在装备变更、击杀结算等事件里重算。默认 false。
     */
    public boolean dependsOnOtherAttributes() {
        return false;
    }

    /**
     * 声明该饰品想要施加的属性修饰符：条件判断（手持武器类型等）与数值计算都写在这里，
     * 通过 {@code AttributeHelper.applyModifier} 等方法登记。禁止副作用：收集模式下本方法只登记不施加，
     * 真正的写入由 applyDeclaredEffects 统一完成，药水效果之类的副作用放 applySideEffects。
     */
    protected abstract void declareModifiers(LivingEntity entity, ItemStack stack);

    protected abstract void removeModifiers(LivingEntity entity);

    public boolean matchesRestriction(LivingEntity entity) {
        List<String> restriction = getWeaponTypeRestriction();
        if (restriction == null || restriction.isEmpty()) {
            return true;
        }
        if (restriction.size() == 1 && "melee".equals(restriction.get(0))) {
            return GunTypeChecker.isHoldingMeleeWeapon(entity);
        }

        if (restriction.equals(GunTypeChecker.ALL_GUN_TYPES_LIST)) {
            return GunTypeChecker.isHoldingAnyGun(entity);
        }

        return GunTypeChecker.isHoldingConfiguredGunTypes(entity, restriction);
    }

    /**
     * 与 matchesRestriction 相同的武器类型限制，但主手或副手任一满足即可。
     * 用于气息遮蔽 / 生命恢复这类「佩戴者持枪就生效」的被动，副手拿着狙击枪时不该判成不合格；
     * 护甲、移速这类属性修饰符仍走 matchesRestriction（只看主手），属性面板口径不变。
     */
    protected boolean matchesRestrictionEitherHand(LivingEntity entity) {
        List<String> restriction = getWeaponTypeRestriction();
        if (restriction == null || restriction.isEmpty()) {
            return true;
        }
        if (restriction.size() == 1 && "melee".equals(restriction.get(0))) {
            return GunTypeChecker.isHoldingMeleeWeaponEitherHand(entity);
        }

        if (restriction.equals(GunTypeChecker.ALL_GUN_TYPES_LIST)) {
            return GunTypeChecker.isHoldingValidGunTypeEitherHand(entity, GunTypeChecker.ALL_GUN_TYPES);
        }

        return GunTypeChecker.isHoldingConfiguredGunTypesEitherHand(entity, restriction);
    }

    public static MutableComponent formatModifierTooltip(double value, String valueFormat, Component attrName) {
        String formatted = String.format(valueFormat, value >= 0 ? value : -value);
        String key = value >= 0 ? "attributeslib.modifier.plus" : "attributeslib.modifier.take";
        return Component.translatable(key, formatted, attrName);
    }

    @Nullable
    public List<String> getWeaponTypeRestriction() {
        return null;
    }

    /**
     * 带物品栈的限制查询：限制取决于 NBT 的物品（裂罅）覆盖此方法；默认沿用无参版本。
     * Tooltip 走这个重载，无参版本仍服务于 matchesRestriction 等实体判定路径。
     */
    @Nullable
    public List<String> getWeaponTypeRestriction(ItemStack stack) {
        return getWeaponTypeRestriction();
    }
}
