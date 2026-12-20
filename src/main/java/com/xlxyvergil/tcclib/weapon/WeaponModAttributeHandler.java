package com.xlxyvergil.tcclib.weapon;

import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.tcclib.weapon.api.ModifierContext;
import com.xlxyvergil.tcclib.weapon.api.WeaponModItem;
import com.xlxyvergil.tcclib.weapon.api.WeaponModProfile;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantDefinition;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.bus.api.SubscribeEvent;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * 属性改装件的原生 Forge 物品属性输出：在主手 {@code ItemAttributeModifierEvent} 中把武器
 * {@code tcc_mods} 里各安装项的修饰符追加到物品上（仅 {@code addModifier}，不改默认属性、
 * 不写实体属性、不读世界、无共享可变缓存）。
 *
 * <p>UUID 由逻辑键 {@code tcc:mod/<slot>/<variantId>/<key>} 派生（确定性 v3），与数值无关；
 * 修饰符名 {@code tcc.mod.<slot>.<variantId>.<key>}。</p>
 */
public final class WeaponModAttributeHandler {

    private WeaponModAttributeHandler() {
    }

    /**
     * 遍历该武器当前安装的全部改装件所生成的属性修饰符（id 使用确定性 UUID 字符串，命名空间固定 tcclib）。
     * 物品属性事件与 tooltip 过滤共用这一份收集逻辑，保证“实际生效的修饰符集合 == tooltip 过滤所依据的集合”。
     */
    public static void forEachWeaponModModifier(ItemStack weapon,
                                                BiConsumer<Holder<Attribute>, AttributeModifier> consumer) {
        List<InstalledWeaponMod> installed = WeaponMods.readInstalled(weapon);
        if (installed.isEmpty()) {
            return;
        }
        ModifierContext ctx = new ModifierContext(installed);
        for (InstalledWeaponMod inst : installed) {
            if (!(inst.stack().getItem() instanceof WeaponModItem item)) {
                continue;
            }
            ItemVariantDefinition def = WeaponModItem.definitionOf(inst.stack());
            WeaponModProfile profile = item.profileOf(inst.stack());
            if (def == null || profile == null) {
                continue;
            }
            final String group = inst.group().toString();
            final int index = inst.index();
            final String variantId = profile.variantId();
            item.collectModifiersFor(inst.stack(), def, profile, ctx, (attr, op, amount, key) -> {
                if (attr == null || op == null || key == null || key.isEmpty() || !Double.isFinite(amount)) {
                    return;
                }
                String logicalKey = "tcclib:mod/" + group + "/" + index + "/" + variantId + "/" + key;
                UUID uuid = UUID.nameUUIDFromBytes(logicalKey.getBytes(StandardCharsets.UTF_8));
                // 1.21.1：AttributeModifier 是 (ResourceLocation id, amount, operation) 记录；id 用确定性 UUID 的字符串保证合法
                ResourceLocation modifierId = ResourceLocation.fromNamespaceAndPath("tcclib", uuid.toString());
                consumer.accept(attr, new AttributeModifier(modifierId, amount, op));
            });
        }
    }

    /** 该武器上由 TCCLib 改装件生成的全部修饰符 id；tooltip 层据此精确跳过自己的属性行。 */
    public static Set<ResourceLocation> weaponModModifierIds(ItemStack weapon) {
        Set<ResourceLocation> ids = new HashSet<>();
        forEachWeaponModModifier(weapon, (attr, modifier) -> ids.add(modifier.id()));
        return ids;
    }

    @SubscribeEvent
    public static void onItemAttributes(ItemAttributeModifierEvent event) {
        forEachWeaponModModifier(event.getItemStack(),
                (attr, modifier) -> event.addModifier(attr, modifier, EquipmentSlotGroup.MAINHAND));
    }
}
