package com.xlxyvergil.tcclib.variant;

import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.core.registries.BuiltInRegistries;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 变体属性的施加与回收（SPLIT-PLAN §13.4 的 P1e-3）。
 *
 * <p><b>核心问题：</b>变体定义里有一张 {@code attributes}（属性 id → 数值）表，但施加上去容易、
 * 卸下来难：属性修饰符按 UUID 索引，而装备流程的
 * {@code removeModifiers(LivingEntity)} 钩子<b>拿不到物品栈</b>，也就读不到变体 id，
 * 派不出 UUID。旧工程的做法是给每件饰品写死 4 个固定 UUID（{@code RivenModifiers}），
 * 变体这种东西数量不固定，写死不可行。</p>
 *
 * <p><b>解法：UUID 不存，重算。</b>{@link #derive(ResourceLocation, ResourceLocation)} 用
 * {@code "变体id|属性id"} 的 UTF-8 字节做一次确定性哈希（{@link UUID#nameUUIDFromBytes(byte[])}，
 * 即 RFC 4122 version-3 / MD5）。同一变体配同一属性，在任何一次运行、任何一个进程、
 * 任何一台机器上都得到<b>同一个 UUID</b>。因此：</p>
 * <ul>
 *   <li>施加时不需要"记住"自己用了哪个 UUID；卸载时重算一遍就能精确定位到自己的那条修饰符，</li>
 *   <li>不需要任何静态缓存表（缓存会带来"卸下时缓存已丢"这类问题，而这正是旧实现绕不过去的坑），</li>
 *   <li>变体定义被数据包改掉（属性换了）之后，旧 UUID 仍能被算出来，不会留下清不掉的残留属性。</li>
 * </ul>
 *
 * <p>重算的前提是<b>两个入参都可复现</b>：变体 id 来自物品 NBT（{@link VariantNbt#variantId()}），
 * 属性 id 来自「所有已注册属性」的注册名。这两样都不依赖物品栈本身还在手上，
 * 所以「拿不到栈」的那条路径只需要调用方在栈还在时把变体 id 传进来一次（见
 * {@link CurioVariantItem#removeAllVariantModifiers}）。</p>
 *
 * <p><b>为什么用 {@code nameUUIDFromBytes} 而不是自造哈希：</b>它把「名字 → UUID」这件事
 * 标准化成 RFC 4122 v3，跨 JDK 实现稳定；同时与旧工程 {@code RivenModifiers} 用固定 UUID 的
 * 思路是同一类（UUID 只与语义相关，与运行时状态无关），迁移时心智模型不用换。</p>
 *
 * <p><b>线程模型：</b>无状态（除只用于抑制重复日志的集合），所有方法可在客户端与服务端线程调用；
 * 实际的属性写入发生在实体的主线程里，与 Curios 的施加路径一致。</p>
 */
public final class VariantModifier {

    /** 变体属性修饰符的统一名字（属性面板的 tooltip 里会显示这个名字）。 */
    public static final String MODIFIER_NAME = "tcclib.variant";

    /** 派生键的分隔符：变体 id 与属性 id 里都不可能出现 {@code |}，拼接无歧义。 */
    private static final String DERIVE_SEPARATOR = "|";

    /** 已经打过「属性不存在 / 数值为 0」日志的 {@code 变体id|属性id}，避免每次刷新刷屏。 */
    private static final Set<String> SKIP_LOGGED = ConcurrentHashMap.newKeySet();

    private VariantModifier() {
    }

    /**
     * 从变体 id 与属性 id 稳定派生修饰符 UUID。
     *
     * <p><b>这是"重新计算得到同一个 UUID"，不是"随机生成再记住"。</b>实现是
     * {@code UUID.nameUUIDFromBytes(("variantId|attributeId").getBytes(UTF_8))}，
     * 也就是 RFC 4122 version-3（MD5）。只要两个入参的字符串形式不变，结果就永远不变：
     * 同一次运行内、重进游戏后、换台机器、换 JDK 版本都一样。
     * 所以卸下时不需要任何缓存即可精确移除，见类注释。</p>
     *
     * <p>注意入参是 {@link ResourceLocation} 而不是字符串：它自带命名空间，
     * {@code tcc:argon_scope} 与 {@code tcc:argon_scope_v2} 不会撞，也不受大小写手误影响。</p>
     *
     * @param variantId   变体 id，来自物品 NBT
     * @param attributeId 属性注册名
     * @return 该「变体 + 属性」组合的固定 UUID
     */
    public static UUID derive(ResourceLocation variantId, ResourceLocation attributeId) {
        String key = variantId + DERIVE_SEPARATOR + attributeId;
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 按变体定义的 {@code attributes} 施加修饰符（幂等）。
     *
     * <p>用 {@link AttributeInstance#addTransientModifier} 而不是 {@code addPermanentModifier}：
     * 瞬时修饰符不写进实体存档，重登/重载区块后自动消失，由装备事件重新施加；
     * 永久修饰符会被存进存档，一旦「卸下时实体的区块没加载」就永久残留在玩家身上，
     * 且没有任何事件能让它消失——这是旧实现里最难排查的一类属性漂移。</p>
     *
     * <p>幂等：同 UUID 且值/运算方式都不变时直接跳过，避免每次刷新都摘掉重加、白打脏标记；
     * 值变了则先摘再加。仅在「属性已注册、实体确实拥有该属性、数值非 0」时施加，
     * 被跳过的条目打一条 debug 日志（同一组合只打一次，避免刷新路径刷屏）。</p>
     *
     * @param entity     目标实体；{@code null} 时什么也不做
     * @param definition 变体定义；{@code null} 时什么也不做
     */
    public static void apply(@Nullable LivingEntity entity, @Nullable VariantDefinition definition) {
        if (entity == null || definition == null) {
            return;
        }
        for (Map.Entry<ResourceLocation, Double> entry : definition.attributes().entrySet()) {
            ResourceLocation attributeId = entry.getKey();
            Double value = entry.getValue();
            if (attributeId == null) {
                continue;
            }
            if (value == null || value == 0.0D) {
                logSkipOnce(definition.id(), attributeId, "数值为 0 或缺失，跳过");
                continue;
            }
            Holder<Attribute> attribute = BuiltInRegistries.ATTRIBUTE.getHolder(attributeId).orElse(null);
            if (attribute == null) {
                logSkipOnce(definition.id(), attributeId, "属性未注册，跳过");
                continue;
            }
            AttributeInstance instance = entity.getAttributes().getInstance(attribute);
            if (instance == null) {
                logSkipOnce(definition.id(), attributeId, "实体没有该属性，跳过");
                continue;
            }
            applyTransient(instance, derive(definition.id(), attributeId), value);
        }
    }

    /** 幂等地写入一条瞬时修饰符：同 UUID 同值同运算则跳过，否则先摘再加。 */
    private static void applyTransient(AttributeInstance instance, UUID uuid, double value) {
        ResourceLocation id = AttributeHelper.modifierId(uuid);
        AttributeModifier existing = instance.getModifier(AttributeHelper.modifierId(uuid));
        if (existing != null) {
            if (existing.amount() == value && existing.operation() == AttributeModifier.Operation.ADD_VALUE) {
                return;
            }
            instance.removeModifier(id);
        }
        instance.addTransientModifier(
                new AttributeModifier(id, value, AttributeModifier.Operation.ADD_VALUE));
    }

    /**
     * 按变体定义移除它的全部修饰符（用于定义还查得到的情况）。
     *
     * <p>内部对每个属性重算 UUID 后直接 {@link AttributeInstance#removeModifier(ResourceLocation)}，
     * 找不到对应修饰符时静默返回——重复卸载是安全的。</p>
     */
    public static void remove(@Nullable LivingEntity entity, @Nullable VariantDefinition definition) {
        if (entity == null || definition == null) {
            return;
        }
        for (ResourceLocation attributeId : definition.attributes().keySet()) {
            if (attributeId == null) {
                continue;
            }
            Holder<Attribute> attribute = BuiltInRegistries.ATTRIBUTE.getHolder(attributeId).orElse(null);
            if (attribute == null) {
                continue;
            }
            AttributeInstance instance = entity.getAttributes().getInstance(attribute);
            if (instance != null) {
                instance.removeModifier(AttributeHelper.modifierId(derive(definition.id(), attributeId)));
            }
        }
    }

    /**
     * 只知道变体 id 时移除它的全部修饰符（定义已失效/属性表已被数据包改掉的兜底）。
     *
     * <p>做法：遍历<b>所有已注册属性</b>，对每个属性重算 {@code derive(variantId, attributeKey)}，
     * 命中就移除。这不需要物品栈、不需要变体定义，因此可以用在「物品已经不在手上」的时机。
     * 只删自己派生出来的那个 UUID，绝不会误删其它饰品或其它变体的修饰符。</p>
     */
    public static void remove(@Nullable LivingEntity entity, @Nullable ResourceLocation variantId) {
        if (entity == null || variantId == null) {
            return;
        }
        for (Holder.Reference<Attribute> attribute : BuiltInRegistries.ATTRIBUTE.holders().toList()) {
            ResourceLocation attributeId = attribute.key().location();
            if (attributeId == null) {
                continue;
            }
            AttributeInstance instance = entity.getAttributes().getInstance(attribute);
            if (instance == null) {
                continue;
            }
            ResourceLocation id = AttributeHelper.modifierId(derive(variantId, attributeId));
            AttributeModifier existing = instance.getModifier(id);
            // 只删自己派生出来的那条 id，不碰别人的修饰符
            if (existing != null) {
                instance.removeModifier(id);
            }
        }
    }

    /** 同一个「变体 + 属性」的跳过原因只记一次，避免刷新路径刷屏。 */
    private static void logSkipOnce(ResourceLocation variantId, ResourceLocation attributeId, String reason) {
        if (SKIP_LOGGED.add(variantId + DERIVE_SEPARATOR + attributeId + DERIVE_SEPARATOR + reason)) {
            Tcclib.LOGGER.debug("变体 {} 的属性 {} {}", variantId, attributeId, reason);
        }
    }
}
