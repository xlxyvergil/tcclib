package com.xlxyvergil.tcclib.util;

import com.xlxyvergil.tcclib.config.LibConfig;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 效果保护的唯一门面：命名空间判据、运行期开关、{@code getActiveEffects*()} 视图缓存。
 *
 * <p><b>三层保护的分工</b>（从外到内，任一层挡不住时由下一层兜住）：</p>
 * <ol>
 *   <li><b>API 级</b>：{@code LivingEntity#removeEffect} / {@code MobEffectEvent.Remove} 的取消，
 *       在内容模组的事件监听里做；</li>
 *   <li><b>getter 视图级</b>：{@link #guarded(LivingEntity, Map)} 给出 {@link GuardedEffectMap}，
 *       拦 {@code getActiveEffectsMap().remove(...)}、{@code getActiveEffects().clear()} 这类
 *       绕过 API 直接改表的写法；本类 + {@code LivingEntityActiveEffectsGuardMixin} 负责这一层；</li>
 *   <li><b>字段级</b>：<b>本库不做</b>。{@code activeEffects} 字段始终是原版那张表。</li>
 * </ol>
 *
 * <p><b>前提：不替换 {@code activeEffects} 字段。</b>原版自己的批量移除、到期、死亡清空、
 * NBT 读档走的都是原表，因此本层只影响「外部通过 getter 拿到表再改」这条路径；
 * 一旦改成替换字段，原版内部逻辑会一并被拦，效果将永远不会自然到期。</p>
 *
 * <p><b>命名空间注册而非写死</b>：本库被 tcc / xlvergilbaubles 等下游共用，
 * 「哪些效果受保护」不能由本库猜。各模组在构造器里调 {@link #registerNamespace(String)}
 * 登记自己的命名空间；未登记的命名空间一律视为不受保护。</p>
 */
public final class LibEffectGuard {

    private LibEffectGuard() {
    }

    /**
     * 受保护的命名空间集合。
     * <p>注册发生在 mod 构造器（单线程），读取发生在任意线程的 getter 调用里，故用并发集合；
     * 用 set 而非 list 是因为重复登记必须幂等——下游可能在多个入口重复调用。</p>
     */
    private static final Set<String> NAMESPACES = ConcurrentHashMap.newKeySet();

    /**
     * 每只实体复用一个视图，保证 {@code getActiveEffectsMap()} 的身份稳定。
     * <p>用 {@link WeakHashMap} 是必须的：实体卸载后不能被这张表钉住；
     * 外部（第三方 mod、其他 mixin）可能缓存了某次 getter 的返回值并按引用相等比较，
     * 所以同一实体 + 同一张原始表必须永远返回同一个视图实例。</p>
     */
    private static final Map<LivingEntity, GuardedEffectMap> VIEWS =
            Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * 登记一个「效果受保护」的命名空间。幂等，重复登记无副作用。
     *
     * <p>只登记自己的命名空间：tcclib 登记 {@code "tcclib"}，内容模组各自登记自己的，
     * 本库不替下游登记，否则拆包后下游效果会被静默放行。</p>
     *
     * @param namespace 效果注册 id 的命名空间，例如 {@code "tcclib"}
     */
    public static void registerNamespace(String namespace) {
        if (namespace == null || namespace.isBlank()) {
            return;
        }
        NAMESPACES.add(namespace);
    }

    /**
     * 该效果是否受保护：其注册名是否落在已登记的命名空间内。
     *
     * <p>未在 {@link ForgeRegistries#MOB_EFFECTS} 里注册的效果（理论上不该出现）返回 {@code false}。</p>
     *
     * @param effect 待判定的效果，可为 {@code null}
     */
    public static boolean isProtectedEffect(MobEffect effect) {
        if (effect == null) {
            return false;
        }
        var key = BuiltInRegistries.MOB_EFFECT.getKey(effect);
        return key != null && NAMESPACES.contains(key.getNamespace());
    }

    /**
     * 表层保护开关，对应配置 {@code core_effect_map_guard.enabled}。
     *
     * <p>配置尚未载入（注册期、极早期）时视为 {@code true}：宁可在启动阶段就带着保护，
     * 也不要因为「配置还没读到」而出现一段无保护的窗口。</p>
     */
    public static boolean isMapGuardEnabled() {
        return LibConfig.coreEffectMapGuard();
    }

    /**
     * 给 {@code getActiveEffectsMap()} / {@code getActiveEffects()} 用的受控视图。
     *
     * <p>开关关闭或原表为 {@code null} 时原样返回 {@code original}（调用方据此判断是否需要改返回值）。
     * 否则按「同一实体 + 同一张原表」复用同一个视图；原表被换成新实例时重建。</p>
     *
     * @param entity   持有该表的实体
     * @param original 原版 {@code activeEffects} 字段
     * @return 受控视图，或原表本身
     */
    public static Map<Holder<MobEffect>, MobEffectInstance> guarded(LivingEntity entity, Map<Holder<MobEffect>, MobEffectInstance> original) {
        if (original == null || !isMapGuardEnabled()) {
            return original;
        }
        synchronized (VIEWS) {
            GuardedEffectMap view = VIEWS.get(entity);
            if (view != null && view.backingMap() == original) {
                return view;
            }
            view = new GuardedEffectMap(entity, original);
            VIEWS.put(entity, view);
            return view;
        }
    }
}
