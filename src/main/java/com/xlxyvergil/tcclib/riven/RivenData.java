package com.xlxyvergil.tcclib.riven;

import com.xlxyvergil.tcclib.util.GunTypeChecker;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.weapon.WeaponModNbt;
import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.fusion.FusionData;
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
 * <p><b>类型不再单独存 NBT</b>：裂罅已并入变体体系，类型（{@link RivenType}）的唯一来源是
 * {@code tcc_variant} 变体 id —— {@code tcc:riven_pistol} … {@code tcc:riven_general}。
 * 这里只保存词条池 / 布局 / 词条 / 循环次数 / 锁定掩码这些「变体之外」的数据。
 * 旧存档没有 {@code tcc_variant} 时一律视为无效裂罅（{@link #from(ItemStack)} 返回 {@code null}），
 * 不做任何兜底。</p>
 */
public final class RivenData {

    /** 变体 id 前缀（路径部分），完整 id 形如 {@code tcc:riven_pistol}。 */
    public static final String VARIANT_PREFIX = "riven_";
    /** 全部裂罅变体所属的系列 id。 */
    public static final String SERIES_ID = "riven";

    public static final String KEY_POOL = "tcc_riven_pool";
    public static final String KEY_LAYOUT = "tcc_riven_layout";
    /** 负面词条下标，-1 表示没有。 */
    public static final String KEY_NEG = "tcc_riven_neg";
    public static final String KEY_AFFIXES = "tcc_riven_affixes";
    public static final String KEY_ROLLS = "tcc_riven_rolls";
    public static final String KEY_LOCK = "tcc_riven_lock";
    public static final String KEY_SEED = "tcc_riven_seed";

    private final RivenType type;
    private final ResourceLocation poolId;
    private final RivenLayout layout;
    private final List<RivenAffix> affixes;
    private final int rolls;
    private final int lockMask;

    public RivenData(RivenType type, ResourceLocation poolId, RivenLayout layout, List<RivenAffix> affixes,
                     int rolls, int lockMask) {
        this.type = type;
        this.poolId = poolId;
        this.layout = layout;
        this.affixes = List.copyOf(affixes);
        this.rolls = rolls;
        this.lockMask = lockMask;
    }

    /**
     * 类型的唯一来源：变体 id。{@code tcc:riven_pistol} → {@link RivenType#PISTOL}。
     *
     * @param variantId 变体 id（必须带命名空间，见 {@code WeaponModNbt}）
     * @return 无法解析成裂罅类型时返回 {@code null}（调用方按无效裂罅处理）
     */
    @Nullable
    public static RivenType typeOfVariant(@Nullable ResourceLocation variantId) {
        if (variantId == null) {
            return null;
        }
        String path = variantId.getPath();
        if (!path.startsWith(VARIANT_PREFIX)) {
            return null;
        }
        return RivenType.byId(path.substring(VARIANT_PREFIX.length()));
    }

    /** 该类型对应的变体 id（写入 {@code tcc_variant} 用）。 */
    public static ResourceLocation variantIdFor(RivenType type) {
        return ResourceLocation.fromNamespaceAndPath(RivenHosts.namespace(), VARIANT_PREFIX + type.id());
    }

    @Nullable
    public static RivenData from(ItemStack stack) {
        ResourceLocation variantId = WeaponModNbt.readVariantId(stack);
        if (variantId == null) {
            return null;
        }
        RivenType type = typeOfVariant(variantId);
        if (type == null) {
            return null;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        ResourceLocation poolId = ResourceLocation.tryParse(tag.getString(KEY_POOL));
        if (poolId == null) {
            poolId = ResourceLocation.fromNamespaceAndPath(RivenHosts.namespace(), type == RivenType.GENERAL ? "general" : "gun_" + type.id());
        }
        RivenLayout layout = RivenLayout.byId(tag.getString(KEY_LAYOUT));
        if (layout == null) {
            layout = RivenLayout.C2N0;
        }
        if (layout.hasNegative()) {
            int negativeIndex = tag.getInt(KEY_NEG);
            layout = layout.withNegativeIndex(negativeIndex);
        }
        List<RivenAffix> affixes = new ArrayList<>();
        ListTag list = tag.getList(KEY_AFFIXES, 10);
        for (int i = 0; i < list.size(); i++) {
            affixes.add(RivenAffix.load(list.getCompound(i)));
        }
        if (affixes.isEmpty()) {
            return null;
        }
        return new RivenData(type, poolId, layout, affixes,
                tag.getInt(KEY_ROLLS), tag.getInt(KEY_LOCK));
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

    public RivenType type() {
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

    public Component displayName() {
        return Component.translatable("item.tcclib.riven.name",
                        Component.translatable("riven.type." + this.type.id()))
                .withStyle(ChatFormatting.LIGHT_PURPLE);
    }

    public boolean matches(LivingEntity entity) {
        return this.type == RivenType.GENERAL
                || GunTypeChecker.isHoldingValidGunType(entity, Set.of(this.type.id()));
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
