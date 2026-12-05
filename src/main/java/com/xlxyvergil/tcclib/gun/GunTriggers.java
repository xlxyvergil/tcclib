package com.xlxyvergil.tcclib.gun;

import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.tacz.guns.api.event.common.EntityKillByGunEvent;
import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.compat.maid.MaidCompat;
import com.xlxyvergil.tcclib.items.BaseCurioItem;
import com.xlxyvergil.tcclib.util.CurioSearchHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.LogicalSide;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.common.EventBusSubscriber;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 枪械命中 / 击杀事件的统一骨架：内容模组只登记「我是哪件饰品、命中时想做什么」，
 * 其余的判定全部由本类完成。
 * <p>
 * <b>重要：致死一击 TACZ 只发 {@link EntityKillByGunEvent}，非致死才发
 * {@link EntityHurtByGunEvent.Post}。</b>所以 {@link #onHeadshot} 必须同时监听两者，
 * 否则「爆头击杀」永远不触发——旧工程 15 件饰品就因为这个语义在致死一击上全部失效。
 * {@link #onKill} / {@link #onHeadshotKill} 只走 Kill 事件，{@link #onHit} 只走 Post 事件。
 * </p>
 * <p>
 * <b>绝不订阅 {@link EntityHurtByGunEvent.Pre}。</b>Pre 侧的伤害改写归内容模组自己（那是各模组的
 * 数值口径，不是库的职责）；本类只读 Post / Kill 的既有结果，不参与伤害计算。
 * </p>
 * <p>
 * 库内部负责这些前置条件，内容模组不必重复实现：
 * </p>
 * <ol>
 *     <li>只跑服务端（{@code getLogicalSide() == SERVER} 且实体侧非客户端）；</li>
 *     <li>attacker → {@link Player} 解析：玩家直接取用，<b>女仆持枪时换算成其主人</b>，其余生物一律跳过；</li>
 *     <li>装备校验：该玩家此刻确实佩戴着这件饰品（走 {@link CurioSearchHelper}，同一件饰品只触发一次）；</li>
 *     <li>枪型门禁：{@link WeaponGate}，等价于 {@code curio.matchesRestriction(attacker)}。</li>
 * </ol>
 * <p>
 * <b>事件优先级契约：</b>本类订阅在 Forge 默认的 {@code NORMAL} 优先级，且回调在监听器内同步执行。
 * 这<b>不是随手选的</b>：内容侧把「开镜蓄力清零」放在 {@code LOWEST}（旧工程是
 * {@code RavenKeyAimHandler} 的 {@code onGunHurtPost/onGunKill}，两者都是 LOWEST），
 * 而 {@code LOWEST} 已经是最后一档、无法再往后排。要让回调读到「本发尚未清零的蓄力」，
 * 分发器就必须<b>早于</b>它——{@code NORMAL} 是这一档的落点。
 * </p>
 * <p>
 * 由此推出对内容模组的约束：<b>在 {@code Post}/{@code Kill} 上读开镜蓄力、读待清零状态的处理器，
 * 优先级不得低于 {@code NORMAL}</b>；只想观察最终结果（不读那些会被清零的状态）的处理器放
 * {@code LOWEST} 与清零同档亦可，但若要保证顺序应显式指定而非依赖注册顺序。
 * </p>
 * <p>
 * 回调参数只用原版类型 + {@link ResourceLocation}（枪 id），不出现任何 {@code com.tacz.*} 类型，
 * 内容模组可以在不感知 TACZ 的前提下接入。
 * </p>
 */
@EventBusSubscriber(modid = Tcclib.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class GunTriggers {

    private GunTriggers() {
    }

    /** 任意命中（只含非致死的一次命中）。{@code headShot} 表示是否爆头。 */
    @FunctionalInterface
    public interface HitCallback {
        void onHit(ItemStack curioStack, Player attacker, Entity hurtEntity,
                   ResourceLocation gunId, boolean headShot);
    }

    /** 爆头（覆盖非致死的 Post 与致死的 Kill 两条路径）。 */
    @FunctionalInterface
    public interface HeadshotCallback {
        void onHeadshot(ItemStack curioStack, Player attacker, Entity hurtEntity,
                        ResourceLocation gunId);
    }

    /** 击杀。{@code headShot} 表示这一击是否爆头。 */
    @FunctionalInterface
    public interface KillCallback {
        void onKill(ItemStack curioStack, Player attacker, LivingEntity killedEntity,
                    ResourceLocation gunId, boolean headShot);
    }

    private record HitBinding(BaseCurioItem curio, HitCallback callback) {
    }

    private record HeadshotBinding(BaseCurioItem curio, HeadshotCallback callback) {
    }

    private record KillBinding(BaseCurioItem curio, KillCallback callback) {
    }

    private static final List<HitBinding> HIT_BINDINGS = new ArrayList<>();
    private static final List<HeadshotBinding> HEADSHOT_BINDINGS = new ArrayList<>();
    private static final List<KillBinding> HEADSHOT_KILL_BINDINGS = new ArrayList<>();
    private static final List<KillBinding> KILL_BINDINGS = new ArrayList<>();

    /** 登记「任意命中」回调（只对应非致死的 Post 事件）。 */
    public static void onHit(BaseCurioItem curio, HitCallback callback) {
        if (curio == null || callback == null) {
            return;
        }
        HitBinding binding = new HitBinding(curio, callback);
        if (!HIT_BINDINGS.contains(binding)) {
            HIT_BINDINGS.add(binding);
        }
    }

    /**
     * 登记「爆头」回调。同时订阅 Post 与 Kill —— 致死一击只有 Kill 事件，
     * 只挂 Post 会让爆头击杀静默失效。
     */
    public static void onHeadshot(BaseCurioItem curio, HeadshotCallback callback) {
        if (curio == null || callback == null) {
            return;
        }
        HeadshotBinding binding = new HeadshotBinding(curio, callback);
        if (!HEADSHOT_BINDINGS.contains(binding)) {
            HEADSHOT_BINDINGS.add(binding);
        }
    }

    /** 登记「爆头击杀」回调（只对应 Kill 事件，且仅当这一击是爆头）。 */
    public static void onHeadshotKill(BaseCurioItem curio, KillCallback callback) {
        if (curio == null || callback == null) {
            return;
        }
        KillBinding binding = new KillBinding(curio, callback);
        if (!HEADSHOT_KILL_BINDINGS.contains(binding)) {
            HEADSHOT_KILL_BINDINGS.add(binding);
        }
    }

    /** 登记「击杀」回调（只对应 Kill 事件，不区分是否爆头）。 */
    public static void onKill(BaseCurioItem curio, KillCallback callback) {
        if (curio == null || callback == null) {
            return;
        }
        KillBinding binding = new KillBinding(curio, callback);
        if (!KILL_BINDINGS.contains(binding)) {
            KILL_BINDINGS.add(binding);
        }
    }

    /**
     * 非致死命中：TACZ 的 Post 事件。
     *
     * <p>优先级固定 {@code LOWEST}：Post 的伤害已定值，本类只做分发，不做数值改写。
     * 与内容模组自己直接订阅同事件的处理器保持同一档，避免"走本类分发比直接订阅更早"
     * 这种隐式差异；回调里若产生新的伤害（溅射等），也是在这一档里产生。</p>
     */
    @SubscribeEvent
    public static void onHurtByGunPost(EntityHurtByGunEvent.Post event) {
        if (event.getLogicalSide() != LogicalSide.SERVER) {
            return;
        }
        if (HIT_BINDINGS.isEmpty() && HEADSHOT_BINDINGS.isEmpty()) {
            return;
        }
        Player attacker = resolvePlayer(event.getAttacker());
        if (attacker == null) {
            return;
        }
        ResourceLocation gunId = event.getGunId();
        if (gunId == null) {
            return;
        }
        boolean headShot = event.isHeadShot();
        Entity hurt = event.getHurtEntity();

        if (!HIT_BINDINGS.isEmpty()) {
            for (HitBinding binding : List.copyOf(HIT_BINDINGS)) {
                ItemStack stack = resolveWornStack(attacker, binding.curio());
                if (!stack.isEmpty()) {
                    binding.callback().onHit(stack, attacker, hurt, gunId, headShot);
                }
            }
        }
        if (headShot && !HEADSHOT_BINDINGS.isEmpty()) {
            for (HeadshotBinding binding : List.copyOf(HEADSHOT_BINDINGS)) {
                ItemStack stack = resolveWornStack(attacker, binding.curio());
                if (!stack.isEmpty()) {
                    binding.callback().onHeadshot(stack, attacker, hurt, gunId);
                }
            }
        }
    }

    /**
     * 击杀：TACZ 的 Kill 事件（致死一击的唯一来源）。
     *
     * <p>优先级固定 {@code LOWEST}，理由同 {@link #onHurtByGunPost}：本类只分发、不改数值，
     * 且要与内容模组直接订阅同事件的处理器处于同一档。</p>
     */
    @SubscribeEvent
    public static void onKillByGun(EntityKillByGunEvent event) {
        if (event.getLogicalSide() != LogicalSide.SERVER) {
            return;
        }
        if (KILL_BINDINGS.isEmpty() && HEADSHOT_KILL_BINDINGS.isEmpty() && HEADSHOT_BINDINGS.isEmpty()) {
            return;
        }
        Player attacker = resolvePlayer(event.getAttacker());
        if (attacker == null) {
            return;
        }
        ResourceLocation gunId = event.getGunId();
        if (gunId == null) {
            return;
        }
        LivingEntity killed = event.getKilledEntity();
        boolean headShot = event.isHeadShot();

        if (!KILL_BINDINGS.isEmpty()) {
            for (KillBinding binding : List.copyOf(KILL_BINDINGS)) {
                ItemStack stack = resolveWornStack(attacker, binding.curio());
                if (!stack.isEmpty()) {
                    binding.callback().onKill(stack, attacker, killed, gunId, headShot);
                }
            }
        }
        if (headShot) {
            if (!HEADSHOT_BINDINGS.isEmpty()) {
                for (HeadshotBinding binding : List.copyOf(HEADSHOT_BINDINGS)) {
                    ItemStack stack = resolveWornStack(attacker, binding.curio());
                    if (!stack.isEmpty()) {
                        binding.callback().onHeadshot(stack, attacker, killed, gunId);
                    }
                }
            }
            if (!HEADSHOT_KILL_BINDINGS.isEmpty()) {
                for (KillBinding binding : List.copyOf(HEADSHOT_KILL_BINDINGS)) {
                    ItemStack stack = resolveWornStack(attacker, binding.curio());
                    if (!stack.isEmpty()) {
                        binding.callback().onKill(stack, attacker, killed, gunId, true);
                    }
                }
            }
        }
    }

    /**
     * 装备校验 + 枪型门禁：返回该玩家身上这件饰品的栈，不满足条件时返回 {@link ItemStack#EMPTY}。
     * <p>同一 tick 内多次查询共享 {@link CurioSearchHelper} 的快照；{@code findFirstEquippedStack}
     * 只取第一件，因此同名饰品（多栏位重复佩戴）只会触发一次回调。</p>
     */
    private static ItemStack resolveWornStack(Player attacker, BaseCurioItem curio) {
        ItemStack stack = CurioSearchHelper.findFirstEquippedStack(attacker, s -> s.getItem() == curio);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return gate(curio, stack).test(attacker) ? stack : ItemStack.EMPTY;
    }

    /**
     * 由饰品声明的武器类型限制构造门禁。
     * <p>取带栈的版本：限制取决于 NBT 的饰品（裂罅）能给出本栈专用的类型表，
     * 不覆盖该方法的饰品会自动回落到无参版本，与 {@code curio.matchesRestriction} 完全等价。</p>
     */
    private static WeaponGate gate(BaseCurioItem curio, ItemStack stack) {
        return WeaponGate.of(curio.getWeaponTypeRestriction(stack));
    }

    /**
     * attacker → 玩家：玩家直接返回；<b>女仆持枪时换算成其主人</b>，其余情况一律返回 null。
     * <p><b>校验对象是主人的饰品，不是女仆身上的饰品</b>——这是刻意约定：女仆开火产生的进度
     * 一律记在主人名下，因此装备校验也只看主人。女仆自己佩戴的饰品不参与本类的回调触发。</p>
     * <p>未装车万女仆时 {@link MaidCompat#resolveOwnerPlayer} 自己短路，调用方不需要额外判断。</p>
     */
    @Nullable
    private static Player resolvePlayer(@Nullable LivingEntity attacker) {
        if (attacker == null || attacker.level().isClientSide) {
            return null;
        }
        return MaidCompat.resolveOwnerPlayer(attacker);
    }
}
