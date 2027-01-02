package com.xlxyvergil.xlvlib.riven;

import com.xlxyvergil.xlvlib.util.GunTypeChecker;
import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvlib.weapon.WeaponModNbt;
import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.fusion.FusionData;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * 裂罅物品的 NBT 数据。
 *
 * <p><b>类型不再单独存 NBT</b>：裂罅已并入变体体系，类型（完整类型 ID）的唯一来源是
 * {@code xlvlib_variant} 变体 id —— 即 {@code riven_types} 中定义的完整 id（如 {@code xlvlib:<pack>/pistol}）。
 * 这里只保存词条池 / 布局 / 词条 / 循环次数 / 锁定掩码这些「变体之外」的数据。
 * 旧存档没有 {@code xlvlib_variant} 时一律视为无效裂罅（{@link #from(ItemStack)} 返回 {@code null}），
 * 不做任何兜底。</p>
 */
public final class RivenData {

    /** 变体 id 前缀（路径部分），完整 id 形如 {@code xlvlib:<pack>/pistol}。 */
    public static final String VARIANT_PREFIX = "riven_";
    /** 全部裂罅变体所属的系列 id。 */
    public static final String SERIES_ID = "riven";

    public static final String KEY_POOL = "xlvlib_riven_pool";
    public static final String KEY_LAYOUT = "xlvlib_riven_layout";
    /** 负面词条下标，-1 表示没有。 */
    public static final String KEY_NEG = "xlvlib_riven_neg";
    public static final String KEY_AFFIXES = "xlvlib_riven_affixes";
    public static final String KEY_ROLLS = "xlvlib_riven_rolls";
    public static final String KEY_LOCK = "xlvlib_riven_lock";
    public static final String KEY_SEED = "xlvlib_riven_seed";

    private final ResourceLocation type;
    private final ResourceLocation poolId;
    private final RivenLayout layout;
    private final List<RivenAffix> affixes;
    private final int rolls;
    private final int lockMask;

    public RivenData(ResourceLocation type, ResourceLocation poolId, RivenLayout layout, List<RivenAffix> affixes,
                     int rolls, int lockMask) {
        this.type = type;
        this.poolId = poolId;
        this.layout = layout;
        this.affixes = List.copyOf(affixes);
        this.rolls = rolls;
        this.lockMask = lockMask;
    }

    /**
     * 类型的唯一来源是完整变体 ID。
     *
     * @param variantId 变体 id（必须带命名空间，见 {@code WeaponModNbt}）
     * @return 无法解析成裂罅类型时返回 {@code null}（调用方按无效裂罅处理）
     */
    @Nullable
    public static ResourceLocation typeOfVariant(@Nullable ResourceLocation variantId) {
        return RivenTypeManager.byId(variantId) == null ? null : variantId;
    }

    @Nullable
    public static RivenData from(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getCount() != 1 || !stack.is(com.xlxyvergil.xlvlib.registry.LibContent.RIVEN.get()) || !ItemNbtHelper.hasTag(stack)) return null;
        if (!SERIES_ID.equals(ItemNbtHelper.getTag(stack).getString(WeaponModNbt.KEY_SERIES))) return null;
        ResourceLocation variantId = WeaponModNbt.readVariantId(stack);
        if (variantId == null) {
            return null;
        }
        ResourceLocation type = typeOfVariant(variantId);
        if (type == null) {
            return null;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        String poolText = tag.getString(KEY_POOL);
        ResourceLocation poolId = poolText.indexOf(':') > 0 ? ResourceLocation.tryParse(poolText) : null;
        if (poolId == null || !poolId.getNamespace().equals("xlvlib")) {
            return null;
        }
        RivenLayout layout = RivenLayout.byId(tag.getString(KEY_LAYOUT));
        if (layout == null) return null;
        int negativeIndex = tag.getInt(KEY_NEG);
        if (layout.hasNegative()) {
            if (negativeIndex < 0 || negativeIndex >= layout.count()) return null;
            layout = layout.withNegativeIndex(negativeIndex);
        } else if (negativeIndex != -1) return null;
        List<RivenAffix> affixes = new ArrayList<>();
        ListTag list = tag.getList(KEY_AFFIXES, 10);
        for (int i = 0; i < list.size(); i++) {
            affixes.add(RivenAffix.load(list.getCompound(i)));
        }
        int lock = tag.getInt(KEY_LOCK);
        int rolls = tag.getInt(KEY_ROLLS);
        if (affixes.size() != layout.count() || lock < 0 || (lock >>> affixes.size()) != 0 || rolls < 0) return null;
        Set<String> ids = new java.util.HashSet<>();
        for (int i = 0; i < affixes.size(); i++) {
            RivenAffix affix = affixes.get(i);
            if (affix.id().isBlank() || affix.attr().isBlank() || !Double.isFinite(affix.value())
                    || !ids.add(affix.id()) || affix.beneficial() == layout.isNegativeSlot(i)) return null;
        }
        return new RivenData(type, poolId, layout, affixes, rolls, lock);
    }

    /**
     * 写入词条数据。类型不写（类型由变体 id 表达，见类 javadoc），变体键由调用方用
     * {@link WeaponModNbt#writeVariant(ItemStack, ResourceLocation, String)} 写。
     */
    public void write(ItemStack stack) {
        ItemNbtHelper.updateTag(stack, tag -> {
            tag.putString(KEY_POOL, this.poolId.toString());
            tag.putString(KEY_LAYOUT, this.layout.id());
            tag.putInt(KEY_NEG, this.layout.negativeIndex());
            ListTag list = new ListTag();
            for (RivenAffix affix : this.affixes) {
                list.add(affix.save());
            }
            tag.put(KEY_AFFIXES, list);
            tag.putInt(KEY_ROLLS, this.rolls);
            tag.putInt(KEY_LOCK, this.lockMask);
        });
    }

    /** 清掉词条数据；变体键属于变体体系，这里不动（要清变体用 {@link WeaponModNbt#clearVariant(ItemStack)}）。 */
    public static void clear(ItemStack stack) {
        ItemNbtHelper.updateTag(stack, tag -> {
            tag.remove(KEY_POOL);
            tag.remove(KEY_LAYOUT);
            tag.remove(KEY_NEG);
            tag.remove(KEY_AFFIXES);
            tag.remove(KEY_ROLLS);
            tag.remove(KEY_LOCK);
            tag.remove(KEY_SEED);
        });
    }

    public ResourceLocation type() {
        return this.type;
    }

    public ResourceLocation poolId() {
        return this.poolId;
    }

    public RivenLayout layout() {
        return this.layout;
    }

    public List<RivenAffix> affixes() {
        return this.affixes;
    }

    public RivenAffix affix(int index) {
        return this.affixes.get(index);
    }

    public int rolls() {
        return this.rolls;
    }

    public int lockMask() {
        return this.lockMask;
    }

    public boolean isLocked(int index) {
        return (this.lockMask & (1 << index)) != 0;
    }

    public int lockCount() {
        return Integer.bitCount(this.lockMask);
    }

    /** 该槽位词条是否对玩家有益。 */
    public boolean isBeneficial(int index) {
        return this.affixes.get(index).beneficial();
    }

    /** 显示顺序：有益在前，组内按 |value| 降序。 */
    public int[] displayOrder() {
        int size = this.affixes.size();
        Integer[] order = new Integer[size];
        final boolean[] beneficial = new boolean[size];
        for (int i = 0; i < size; i++) {
            order[i] = i;
            beneficial[i] = isBeneficial(i);
        }
        Arrays.sort(order, (a, b) -> {
            if (beneficial[a] != beneficial[b]) {
                return beneficial[a] ? -1 : 1;
            }
            int byValue = Double.compare(Math.abs(this.affixes.get(b).value()),
                    Math.abs(this.affixes.get(a).value()));
            if (byValue != 0) {
                return byValue;
            }
            return Integer.compare(a, b);
        });
        int[] result = new int[size];
        for (int i = 0; i < size; i++) {
            result[i] = order[i];
        }
        return result;
    }

    public Component displayName() { return displayName(this.type); }

    public static Component displayName(ResourceLocation type) {
        var definition = RivenTypeManager.byId(type);
        Component typeName = definition != null && definition.translationKey() != null
                ? Component.translatableWithFallback(definition.translationKey(), type.toString())
                : Component.literal(type.toString());
        return Component.translatable("item.xlvlib.riven.name", typeName).withStyle(ChatFormatting.LIGHT_PURPLE);
    }

    public boolean matches(LivingEntity entity) {
        var spec = RivenTypeManager.byId(this.type);
        var weapon = entity.getMainHandItem();
        var kind = com.xlxyvergil.xlvlib.weapon.WeaponModCompatibility.classify(weapon);
        if (!com.xlxyvergil.xlvlib.weapon.WeaponTypeRestriction.matchesWeapon(spec, weapon, kind)) return false;
        return spec.fireModes().isEmpty() || kind.isGun() && net.minecraftforge.fml.ModList.get().isLoaded("tacz")
                && com.xlxyvergil.xlvlib.weapon.WeaponTypeRestriction.acceptsModes(spec, true,
                    com.xlxyvergil.xlvlib.compat.tacz.TaczGunBackend.fireModes(weapon));
    }

    public List<Component> tooltipLines(@Nullable FusionData fusion) {
        List<Component> lines = new ArrayList<>();
        for (int index : displayOrder()) {
            RivenAffix affix = this.affixes.get(index);
            double shown = RivenModifiers.actualValue(affix, fusion);
            ChatFormatting color = isBeneficial(index) ? ChatFormatting.GREEN : ChatFormatting.RED;
            lines.add(RivenModifiers.formatTooltipLine(affix, shown,
                    Component.translatable("riven.affix." + affix.id())).withStyle(color));
        }
        return lines;
    }
}
