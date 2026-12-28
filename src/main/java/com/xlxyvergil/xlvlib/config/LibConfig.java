package com.xlxyvergil.xlvlib.config;

import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.util.LibAttributeBonus;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.fml.loading.FMLPaths;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * xlvlib 的配置真值源。
 * <p>
 * 本库的配置面被压到最小：只有下面几段
 * <ul>
 *   <li>{@code heaven_fire_bleeding.damagePerLevel}（见 {@link #COMMON_SPEC}），
 *       天火流血效果的跨模组共享参数，必须由库自己声明才能在注册期可用；</li>
 *   <li>{@code effect_value.*}（{@link #effectValue(String)}），本库 15 个效果各一级的加成数值。
 *       数值在<b>施加效果时</b>读取，所以改配置后新施加的效果立即生效，不必重启；
 *       注册期读不到配置也没关系——那时只登记效果本身，不登记数值；</li>
 *   <li>{@code attribute_bonus_blacklist.attributes}（{@link #attributeBonusBlacklist()}），
 *       全属性加成时要跳过的属性清单，判定见 {@link LibAttributeBonus}；</li>
 *   <li>{@code golden_buff_blacklist.effects}（{@link #goldenBeneficialBuffBlacklist()}）与
 *       {@code discipline_buff_blacklist.effects}（{@link #disciplineHarmfulBuffBlacklist()}），
 *       黄金系列正面池 / 戒律系列负面池的黑名单，效果池在
 *       {@link com.xlxyvergil.xlvlib.util.MobEffectPoolHelper}。这两张表的作用对象是本库的效果，
 *       放在内容模组里会让「库的效果被内容模组过滤」——已从内容模组迁回本库；</li>
 *   <li>{@code core_effect_map_guard.enabled}（{@link #coreEffectMapGuard()}），
 *       效果表层保护的运行期开关，判定见 {@link com.xlxyvergil.xlvlib.util.LibEffectGuard}。</li>
 * </ul>
 * 其余配置键（最大等级、持续时间、延迟时长、各种黑名单等）一律留在各内容模组，不进库。
 * </p>
 */
public final class LibConfig {

    /** 天火流血配置段名。 */
    private static final String HEAVEN_FIRE_BLEEDING = "heaven_fire_bleeding";

    /** 本库唯一的配置规格；由 {@link com.xlxyvergil.xlvlib.Xlvlib} 构造器注册为 COMMON。 */
    public static final ModConfigSpec COMMON_SPEC;

    /** {@code heaven_fire_bleeding.damagePerLevel}：存负数，默认 -0.1。 */
    private static final ModConfigSpec.DoubleValue HEAVEN_FIRE_BLEEDING_DAMAGE_PER_LEVEL;

    /** 默认值单独抽出来，避免「配置未载入」兜底值与 defineInRange 默认值漂移。 */
    private static final double HEAVEN_FIRE_BLEEDING_DAMAGE_PER_LEVEL_DEFAULT = -0.1D;

    // ---- 改装材料战利品配置（自 XLCC 迁入，默认值与旧配置一致） ----
    private static final ModConfigSpec.IntValue OROKIN_CATALYST_LOOT_NETHER_MIN;
    private static final ModConfigSpec.IntValue OROKIN_CATALYST_LOOT_NETHER_MAX;
    private static final ModConfigSpec.IntValue OROKIN_CATALYST_LOOT_END_MIN;
    private static final ModConfigSpec.IntValue OROKIN_CATALYST_LOOT_END_MAX;
    private static final ModConfigSpec.DoubleValue OROKIN_CATALYST_LOOT_NETHER_CHANCE;
    private static final ModConfigSpec.DoubleValue OROKIN_CATALYST_LOOT_END_CHANCE;
    private static final ModConfigSpec.IntValue FORMA_LOOT_NETHER_MIN;
    private static final ModConfigSpec.IntValue FORMA_LOOT_NETHER_MAX;
    private static final ModConfigSpec.IntValue FORMA_LOOT_END_MIN;
    private static final ModConfigSpec.IntValue FORMA_LOOT_END_MAX;
    private static final ModConfigSpec.DoubleValue FORMA_LOOT_NETHER_CHANCE;
    private static final ModConfigSpec.DoubleValue FORMA_LOOT_END_CHANCE;

    /** 效果每级数值配置段名。 */
    private static final String EFFECT_VALUE = "effect_value";

    /** 全属性加成黑名单的段名。 */
    private static final String ATTRIBUTE_BONUS_BLACKLIST = "attribute_bonus_blacklist";

    /** {@code attribute_bonus_blacklist.attributes}：全属性加成时要跳过的属性注册名。 */
    private static final ModConfigSpec.ConfigValue<List<? extends String>> ATTRIBUTE_BONUS_BLACKLIST_ATTRIBUTES;

    /** 黄金系列正面效果黑名单的段名。 */
    private static final String GOLDEN_BUFF_BLACKLIST = "golden_buff_blacklist";

    /** {@code golden_buff_blacklist.effects}：黄金系列随机正面效果时要排除的效果注册名。 */
    private static final ModConfigSpec.ConfigValue<List<? extends String>> GOLDEN_BUFF_BLACKLIST_EFFECTS;

    /** 戒律系列负面效果黑名单的段名。 */
    private static final String DISCIPLINE_BUFF_BLACKLIST = "discipline_buff_blacklist";

    /** {@code discipline_buff_blacklist.effects}：戒律系列随机负面效果时要排除的效果注册名。 */
    private static final ModConfigSpec.ConfigValue<List<? extends String>> DISCIPLINE_BUFF_BLACKLIST_EFFECTS;

    /**
     * 黄金系列正面池的默认黑名单。
     *
     * <p>旧工程默认就是这两个：都是「越小越好」的负面语义效果（{@code heaven_fire_bleeding} 持续掉血、
     * {@code qi_xi_zhe_bi} 气息遮蔽），被正面池随机抽到等于给玩家上减益。
     * 拆分后两个效果的命名空间都变成 {@code xlvlib}（效果本体在
     * {@link com.xlxyvergil.xlvlib.registry.LibMobEffects}），所以旧默认值里的 {@code xlcc:} 前缀必须换成
     * {@code xlvlib:}，否则黑名单里的条目永远匹配不到任何效果。</p>
     */
    private static final List<String> GOLDEN_BUFF_BLACKLIST_DEFAULT = List.of(
        "xlvlib:heaven_fire_bleeding", "xlvlib:qi_xi_zhe_bi");

    /** 戒律系列负面池的默认黑名单：旧工程就是空表，照旧留空。 */
    private static final List<String> DISCIPLINE_BUFF_BLACKLIST_DEFAULT = List.of();

    /** 效果表层保护开关的段名。 */
    private static final String CORE_EFFECT_MAP_GUARD = "core_effect_map_guard";

    /** {@code core_effect_map_guard.enabled}：效果表层保护开关，默认开启。 */
    private static final ModConfigSpec.BooleanValue CORE_EFFECT_MAP_GUARD_ENABLED;

    /** 武器改装页面板调试选项段名。 */
    private static final String WEAPON_MOD_PANEL = "weapon_mod_panel";

    /** {@code weapon_mod_panel.show_module_frame}：是否绘制调试用模块范围金框，默认关闭。 */
    private static final ModConfigSpec.BooleanValue WEAPON_MOD_PANEL_SHOW_MODULE_FRAME;

    /** 效果数值的统一取值范围：0 ~ 10（按效果自身语义是百分比或点数）。 */
    private static final double EFFECT_VALUE_MIN = 0.0D;

    /** 效果数值的统一取值范围上界。 */
    private static final double EFFECT_VALUE_MAX = 10.0D;

    /**
     * 效果 key（效果 id 的下划线名）→ 配置项句柄。
     * <p>静态初始化期填满，之后只读；配置未载入时这些句柄的 {@code get()} 会抛异常，
     * 因此一律通过 {@link #effectValue(String)} 取值。</p>
     */
    private static final Map<String, ModConfigSpec.DoubleValue> EFFECT_VALUES = new LinkedHashMap<>(32);

    /**
     * 效果 key → 编译期默认值。
     * <p>与各 effect 类的 {@code DEFAULT_VALUE_PER_LEVEL} 必须一致（那是存档与平衡的基线），
     * 配置未载入或 key 缺失时回落到这里，不抛异常。</p>
     */
    private static final Map<String, Double> EFFECT_VALUE_DEFAULTS = new LinkedHashMap<>(32);

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.comment("天火流血效果配置（xlvlib 内置，跨模组共享）").push(HEAVEN_FIRE_BLEEDING);
        HEAVEN_FIRE_BLEEDING_DAMAGE_PER_LEVEL = builder
            .comment("每级流血伤害占目标最大生命值的比例。",
                "存负数：默认 -0.1 表示每级扣除目标 10% 最大生命值（-0.1 × 最大生命 × (等级+1)）；",
                "取值范围 [-1, 0]。使用时取负换算成正的伤害比例，0 表示不流血。")
            .defineInRange("damagePerLevel", HEAVEN_FIRE_BLEEDING_DAMAGE_PER_LEVEL_DEFAULT, -1.0D, 0.0D);
        builder.pop();

        builder.comment("本库 15 个效果的每级加成数值（xlvlib 内置）",
            "这些数值在施加效果时读取，改完配置后新施加的效果立即生效；",
            "已经挂在玩家身上的修饰符会被刷新（重载时本库会重新施加一遍）。")
            .push(EFFECT_VALUE);
        defineEffectValue(builder, "argon_scope", 0.15D);
        defineEffectValue(builder, "fragment_shot", 0.11D);
        defineEffectValue(builder, "gilded_argon_scope", 0.11D);
        defineEffectValue(builder, "gilded_argon_scope_kill", 0.033D);
        defineEffectValue(builder, "gilded_bullet_spread", 0.025D);
        defineEffectValue(builder, "gilded_hydraulic_crosshair", 0.11D);
        defineEffectValue(builder, "gilded_hydraulic_crosshair_kill", 0.033D);
        defineEffectValue(builder, "gilded_infernal_chamber", 0.025D);
        defineEffectValue(builder, "gilded_split_chamber", 0.025D);
        defineEffectValue(builder, "gilded_steel_slash", 0.025D);
        defineEffectValue(builder, "heaven_fire_apocalypse_buff", 0.5D);
        defineEffectValue(builder, "hydraulic_crosshair", 0.15D);
        defineEffectValue(builder, "laser_scope", 0.13D);
        defineEffectValue(builder, "sharp_ammo", 0.08D);
        defineEffectValue(builder, "sharp_bullet", 0.13D);
        builder.pop();

        // 全属性加成黑名单：属性注册名如 minecraft:generic.attack_damage
        builder.comment("全属性加成时要跳过的属性清单（本库不自己用，供内容模组的「全属性」类饰品读取）",
            "写属性注册名，例如 minecraft:generic.attack_damage；也可只写 path（generic.attack_damage）。",
            "默认值照旧工程原样迁入：这些属性越小越好（后坐力/扩散/击退）、或是布尔/阈值类（点燃、爆炸启用），不应被全属性加成拉一遍。")
            .push(ATTRIBUTE_BONUS_BLACKLIST);
        ATTRIBUTE_BONUS_BLACKLIST_ATTRIBUTES = builder
            .comment("要跳过的属性注册名列表。")
            .defineListAllowEmpty(List.of("attributes"), List.of(
                "gunsmithlib:bullet_damage",
        // 默认排除的属性注册名（按实际命名空间登记）
                "xlvergilbaubles:imaginary_damage_resistance",
                "minecraft:generic.movement_speed", "minecraft:bounciness", "minecraft:burning_time", "minecraft:gravity",
                // 1.20.5 起原版有了体型属性：全属性不该把玩家撑大，碰撞箱和视高都会跟着变
                "minecraft:generic.scale", "minecraft:generic.step_height",
                "taa:explosion_knockbacknew", "taa:explosion_enabled",
                "taa:ignitefire", "taa:inaccuracy", "taa:inaccuracy_stand",
                "taa:inaccuracy_move", "taa:inaccuracy_sneak", "taa:inaccuracy_lie",
                "taa:inaccuracy_aim", "taa:knockback", "taa:recoil",
                "taa:recoil_pitch", "taa:recoil_yaw", "taa:silencenew",
                "taa:weight", "taa:bounciness", "taa:burning_time", "taa:gravity",
                "taa:ads_time", "taa:heat_overheat_time", "taa:reload_time",
                "taa:explosion_destroy_blocknew", "taa:explosion_delay",
                "gunsmithlib:vert_recoil", "gunsmithlib:horz_recoil", "gunsmithlib:reload_speed",
                "sometaczaddon:gun_recoil_effect", "forge:step_height_addition", "forge:entity_gravity"
            ), o -> o instanceof String);
        builder.pop();

        // 黄金系列正面池黑名单：命中的效果不会被随机施加
        builder.comment("黄金系列（伊甸 / 璀耀之歌 / 黄金）随机正面效果的黑名单",
            "命中的效果不会被随机施加，填效果注册名（如 minecraft:speed）。",
            "默认排除天火流血与气息遮蔽：这两个效果是负面语义，抽到等于给佩戴者上减益。")
            .push(GOLDEN_BUFF_BLACKLIST);
        GOLDEN_BUFF_BLACKLIST_EFFECTS = builder
            .comment("黑名单中的正面效果注册名列表。")
            .defineListAllowEmpty(List.of("effects"), GOLDEN_BUFF_BLACKLIST_DEFAULT, o -> o instanceof String);
        builder.pop();

        // 戒律系列负面池黑名单：命中的效果不会被随机施加
        builder.comment("戒律系列（阿波尼亚 / 深罪之槛 / 戒律）随机负面效果的黑名单",
            "命中的效果不会被随机施加，填效果注册名（如 minecraft:poison）。",
            "默认空表，与旧工程一致。")
            .push(DISCIPLINE_BUFF_BLACKLIST);
        DISCIPLINE_BUFF_BLACKLIST_EFFECTS = builder
            .comment("黑名单中的负面效果注册名列表。")
            .defineListAllowEmpty(List.of("effects"), DISCIPLINE_BUFF_BLACKLIST_DEFAULT, o -> o instanceof String);
        builder.pop();

        // 效果表层保护开关：getActiveEffectsMap()/getActiveEffects() 是否返回受控视图
        builder.comment("效果表层保护开关（xlvlib 内置）",
            "开启时 LivingEntity#getActiveEffectsMap() / getActiveEffects() 返回受控视图，",
            "拦掉「拿到效果表后直接 remove / clear」这条绕过 API 的路径；",
            "死亡清空与迭代器删除始终放行（vanilla 自己的清理逻辑不受影响）。")
            .push(CORE_EFFECT_MAP_GUARD);
        CORE_EFFECT_MAP_GUARD_ENABLED = builder
            .comment("关掉后第三方 mod 或牛奶桶可以摘掉本模组的效果（它们常常直接改效果表）；",
                "关闭后只剩 API 级保护（removeEffect / MobEffectEvent.Remove 的取消），",
                "库里所有已登记命名空间的效果一并失去这层保护。默认 true。")
            .define("enabled", true);
        builder.pop();

        builder.comment("武器改装页槽位面板的调试显示选项").push(WEAPON_MOD_PANEL);
        WEAPON_MOD_PANEL_SHOW_MODULE_FRAME = builder
            .comment("是否给库分配的每个模块区域绘制 1px 金色调试外框。",
                "边框只用于查看模块范围和调试布局，不参与槽位摆放、命中或业务结算。",
                "默认 false；需要检查各模组模块占位时再改为 true 并重载/重启。")
            .define("show_module_frame", false);
        builder.pop();

        // ---------------------------------------------------------- 改装材料战利品（催化剂 / Forma，自 XLCC 迁入，默认值保持一致）
        builder.comment("OrokinCatalystLoot：奥罗金催化剂战利品（下界要塞/堡垒遗迹与末地城宝箱；由 XLVLib 注入）。").push("orokin_catalyst_loot");
        OROKIN_CATALYST_LOOT_NETHER_MIN = builder.comment("下界要塞/堡垒遗迹宝箱中每次掉落的奥罗金催化剂最小数量（默认: 1）").defineInRange("netherMin", 1, 1, 64);
        OROKIN_CATALYST_LOOT_NETHER_MAX = builder.comment("下界要塞/堡垒遗迹宝箱中每次掉落的奥罗金催化剂最大数量（默认: 1）").defineInRange("netherMax", 1, 1, 64);
        OROKIN_CATALYST_LOOT_END_MIN = builder.comment("末地城宝箱中每次掉落的奥罗金催化剂最小数量（默认: 1）").defineInRange("endMin", 1, 1, 64);
        OROKIN_CATALYST_LOOT_END_MAX = builder.comment("末地城宝箱中每次掉落的奥罗金催化剂最大数量（默认: 1）").defineInRange("endMax", 1, 1, 64);
        OROKIN_CATALYST_LOOT_NETHER_CHANCE = builder.comment("下界要塞/堡垒遗迹宝箱中出现奥罗金催化剂的几率（0~1，默认: 0.05 = 5%）").defineInRange("netherChance", 0.05D, 0.0D, 1.0D);
        OROKIN_CATALYST_LOOT_END_CHANCE = builder.comment("末地城宝箱中出现奥罗金催化剂的几率（0~1，默认: 0.05 = 5%）").defineInRange("endChance", 0.05D, 0.0D, 1.0D);
        builder.pop();

        builder.comment("FormaLoot：福马战利品（下界要塞/堡垒遗迹与末地城宝箱；由 XLVLib 注入）。").push("forma_loot");
        FORMA_LOOT_NETHER_MIN = builder.comment("下界要塞/堡垒遗迹宝箱中每次掉落的福马最小数量（默认: 1）").defineInRange("netherMin", 1, 1, 64);
        FORMA_LOOT_NETHER_MAX = builder.comment("下界要塞/堡垒遗迹宝箱中每次掉落的福马最大数量（默认: 1）").defineInRange("netherMax", 1, 1, 64);
        FORMA_LOOT_END_MIN = builder.comment("末地城宝箱中每次掉落的福马最小数量（默认: 1）").defineInRange("endMin", 1, 1, 64);
        FORMA_LOOT_END_MAX = builder.comment("末地城宝箱中每次掉落的福马最大数量（默认: 1）").defineInRange("endMax", 1, 1, 64);
        FORMA_LOOT_NETHER_CHANCE = builder.comment("下界要塞/堡垒遗迹宝箱中出现福马的几率（0~1，默认: 0.05 = 5%）").defineInRange("netherChance", 0.05D, 0.0D, 1.0D);
        FORMA_LOOT_END_CHANCE = builder.comment("末地城宝箱中出现福马的几率（0~1，默认: 0.05 = 5%）").defineInRange("endChance", 0.05D, 0.0D, 1.0D);
        builder.pop();

        COMMON_SPEC = builder.build();
    }

    /**
     * 登记一个效果数值键。
     *
     * @param builder      配置构建器
     * @param key          效果 key（效果 id 去掉命名空间后的下划线名）
     * @param defaultValue 编译期默认值，必须与效果类的 {@code DEFAULT_VALUE_PER_LEVEL} 一致
     */
    private static void defineEffectValue(ModConfigSpec.Builder builder, String key, double defaultValue) {
        builder.comment("该效果每级的属性加成值（百分比/点数按效果自身语义）。");
        EFFECT_VALUES.put(key, builder.defineInRange(key, defaultValue, EFFECT_VALUE_MIN, EFFECT_VALUE_MAX));
        EFFECT_VALUE_DEFAULTS.put(key, defaultValue);
    }

    private LibConfig() {
    }

    /**
     * 扩展点：内容模组在配置载入/重载后调用一次，让本库按最新配置刷新属性黑名单。
     *
     * <p>可重复调用。参数是旧互斥组表的兼容入口，互斥机制移除后不再读取，保留签名只为不打断既有调用方。</p>
     *
     * @param ignored 历史参数，当前实现忽略
     */
    public static synchronized void contribute(List<? extends String> ignored) {
        // 属性黑名单顺带刷新一次：内容模组重载时一并调用，避免库的配置后载入后永远读不到真值
        if (COMMON_SPEC.isLoaded()) {
            LibAttributeBonus.setOwn(attributeBonusBlacklist());
        }
    }

    /**
     * 配置键 {@code heaven_fire_bleeding.damagePerLevel} 的当前值，<b>语义是负数</b>。
     *
     * <p>默认 {@code -0.1} 表示：每级流血伤害 = 目标最大生命值 × 10%。调用方需要自己取负换算：
     * {@code double ratio = -LibConfig.heavenFireBleedingDamagePerLevel();}</p>
     *
     * <p>为什么保留「存负数」而不是改成存正数：天火流血的设计意图本来就是「目标生命值越高、扣得越狠」，
     * 旧工程的键名 {@code damagePerLevel} 在数值上一直是负的（{@code -CONFIG.get()} 这种写法遍布旧代码），
     * 存负数与旧配置文件的写法保持一致，玩家把旧配置抄过来数值不用取反。</p>
     *
     * <p>配置尚未载入（注册期、数据包阶段）时返回默认值 {@code -0.1}，不抛异常。</p>
     */
    public static double heavenFireBleedingDamagePerLevel() {
        if (!COMMON_SPEC.isLoaded()) {
            return HEAVEN_FIRE_BLEEDING_DAMAGE_PER_LEVEL_DEFAULT;
        }
        return HEAVEN_FIRE_BLEEDING_DAMAGE_PER_LEVEL.get();
    }

    /**
     * 配置键 {@code core_effect_map_guard.enabled} 的当前值：效果表层保护是否开启。
     *
     * <p>语义：开启时 {@code getActiveEffectsMap()} / {@code getActiveEffects()} 返回受控视图，
     * 直接改表删除本库（及所有已登记命名空间）的效果不生效；关闭后这两条路径全部放行。</p>
     *
     * <p>配置尚未载入（注册期、数据包阶段、纯服务端极早期）时返回 {@code true}，
     * 与旧实现 {@code !SPEC.isLoaded() || value.get()} 等价：宁可先带着保护，
     * 也不要因为「配置还没读到」出现一段无保护的窗口。</p>
     */
    public static boolean coreEffectMapGuard() {
        if (!COMMON_SPEC.isLoaded()) {
            return true;
        }
        return CORE_EFFECT_MAP_GUARD_ENABLED.get();
    }

    /**
     * 配置键 {@code weapon_mod_panel.show_module_frame}：是否显示模块范围调试金框。
     * 默认 {@code false}；配置尚未载入时同样返回 {@code false}，正式界面不出现调试线。
     */
    public static boolean showWeaponModPanelModuleFrame() {
        if (!COMMON_SPEC.isLoaded()) {
            return false;
        }
        return WEAPON_MOD_PANEL_SHOW_MODULE_FRAME.get();
    }

    /**
     * 配置键 {@code effect_value.<key>} 的当前值：该效果每级的加成数值。
     *
     * <p><b>两端同源</b>：服务端登录时把自己这份 {@code xlvlib-common.toml} 全文下发给客户端，
     * 客户端写盘并 {@code acceptConfig} 之后，两端读的都是「服务端那份配置」，
     * 所以客户端不再需要单独缓存一份同步数值。</p>
     *
     * <p>未载入配置（注册期、数据包阶段）或 key 不认识时返回编译期默认值，不抛异常；
     * 完全不认识的 key 返回 {@code 0.0}（等价于「没有加成」）。</p>
     *
     * @param key 效果 key，即效果 id 去掉命名空间后的下划线名，例如 {@code argon_scope}
     */
    public static double effectValue(String key) {
        if (key == null) {
            return 0.0D;
        }
        Double defaultValue = EFFECT_VALUE_DEFAULTS.get(key);
        if (defaultValue == null) {
            return 0.0D;
        }
        ModConfigSpec.DoubleValue value = EFFECT_VALUES.get(key);
        if (value == null || !COMMON_SPEC.isLoaded()) {
            return defaultValue;
        }
        return value.get();
    }

    /**
     * 配置键 {@code attribute_bonus_blacklist.attributes} 的当前值：全属性加成时要跳过的属性。
     *
     * <p>默认空表（不排除任何属性）。条目既可以写全限定名 {@code minecraft:generic.attack_damage}，
     * 也可以只写 path {@code generic.attack_damage}；归一化与判定见
     * {@link LibAttributeBonus#isBlacklisted(net.minecraft.world.entity.ai.attributes.Attribute)}。</p>
     *
     * <p>配置尚未载入时返回空表，不抛异常（等价于「还没有黑名单」，与旧实现未接入时一致）。</p>
     */
    public static List<String> attributeBonusBlacklist() {
        if (!COMMON_SPEC.isLoaded()) {
            return List.of();
        }
        List<? extends String> raw = ATTRIBUTE_BONUS_BLACKLIST_ATTRIBUTES.get();
        return raw == null ? List.of() : List.copyOf(raw);
    }

    /**
     * 配置键 {@code golden_buff_blacklist.effects} 的当前值：黄金系列随机正面效果时要排除的效果。
     *
     * <p>条目写效果注册名 {@code minecraft:speed} 或只写 path {@code speed}；归一化与判定在
     * {@link com.xlxyvergil.xlvlib.util.MobEffectPoolHelper}。默认值来自旧工程
     * （{@code xlcc:heaven_fire_bleeding} / {@code xlcc:qi_xi_zhe_bi}），拆分后前缀换成 {@code xlvlib:}。</p>
     *
     * <p>配置尚未载入时返回默认清单，而不是空表：与旧实现「读不到配置就按默认过滤」一致，
     * 避免在极早期把天火流血抽成「正面 buff」。任何条目解析失败都只是被跳过，不抛异常。</p>
     */
    public static List<String> goldenBeneficialBuffBlacklist() {
        if (!COMMON_SPEC.isLoaded()) {
            return GOLDEN_BUFF_BLACKLIST_DEFAULT;
        }
        List<? extends String> raw = GOLDEN_BUFF_BLACKLIST_EFFECTS.get();
        return raw == null ? GOLDEN_BUFF_BLACKLIST_DEFAULT : List.copyOf(raw);
    }

    /**
     * 配置键 {@code discipline_buff_blacklist.effects} 的当前值：戒律系列随机负面效果时要排除的效果。
     *
     * <p>与 {@link #goldenBeneficialBuffBlacklist()} 同构，作用对象是负面池。旧工程默认空表，
     * 这里照旧留空——空表表示「不排除任何负面效果」，不是「禁用随机」。</p>
     */
    public static List<String> disciplineHarmfulBuffBlacklist() {
        if (!COMMON_SPEC.isLoaded()) {
            return DISCIPLINE_BUFF_BLACKLIST_DEFAULT;
        }
        List<? extends String> raw = DISCIPLINE_BUFF_BLACKLIST_EFFECTS.get();
        return raw == null ? DISCIPLINE_BUFF_BLACKLIST_DEFAULT : List.copyOf(raw);
    }

    // ── 服务端 → 客户端的配置同步状态 ─────────────────────────────────────────

    /**
     * 最近一次成功应用的服务端配置正文。
     *
     * <p>用来让 {@link #applySynced(String)} 幂等——同一份正文再次到达时什么都不做。
     * 这不是省性能的缓存，而是断环的开关，原因见 {@link #applySynced(String)}。</p>
     */
    @Nullable
    private static volatile String lastAppliedSync;

    /** 最近一次应用所用的 {@link ModConfig} 实例；配置会在加载/卸载/重载之间换实例，所以必须一起比对。 */
    @Nullable
    private static volatile ModConfig lastAppliedSyncConfig;

    /**
     * 当前线程是否正在应用服务端下发的配置。
     *
     * <p>{@link ConfigTracker#acceptSyncedConfig(ModConfig, byte[])} 内部走的是
     * {@code ModConfig.setConfig(...)}，会<b>同步</b>派发 {@code ModConfigEvent.Reloading}；
     * {@code LibNetSync#onConfigReload} 靠这个标记认出「这是我自己应用配置的副作用」，不把配置再广播一遍。</p>
     *
     * <p>用 {@link ThreadLocal} 而不是普通字段：事件确实在调用线程上同步派发，
     * 而真正的配置重载还可能在 FML 的 {@code FileWatcher} 线程上发生，那一份不该被误挡。</p>
     */
    private static final ThreadLocal<Boolean> APPLYING_SYNC = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** 当前线程是否正在应用服务端下发的配置（见 {@link #applySynced(String)}）。 */
    public static boolean isApplyingSync() {
        return APPLYING_SYNC.get();
    }

    /**
     * 取出本库自己那份 {@code xlvlib-common.toml} 的<b>全文</b>（含注释），用于整份下发给客户端。
     *
     * <p>为什么读文件而不是重新序列化 spec：文件里带着玩家自己的注释与键顺序，
     * 原样传过去，客户端写盘后本地文件与服务端逐字一致，出问题时两边可以直接对比。</p>
     *
     * <p><b>只读不写</b>；配置还没落盘、或者平台是「内存配置」时返回 {@code null}，由调用方跳过本次同步。</p>
     */
    @Nullable
    public static String toTomlString() {
        ModConfig config = findCommonConfig();
        if (config == null) {
            return null;
        }
        try {
            return Files.readString(configPath(config), StandardCharsets.UTF_8);
        } catch (Exception e) {
            // 读不到就是这次不发包，客户端继续用自己的本地配置，绝不能因为同步失败打断登录
            Xlvlib.LOGGER.warn("xlvlib: 读取本端 COMMON 配置文件失败，本次跳过配置同步", e);
            return null;
        }
    }

    /**
     * 客户端收到服务端下发的配置后调用：写盘 → 交给 FML 的 {@code acceptSyncedConfig} → 重建派生数据。
     *
     * <p>1.21.1 的 {@code ModConfig} 不再暴露 {@code getConfigData()}，因此不再自己 {@code load()} 文件，
     * 而是走与 SERVER 配置同步同一条官方路径 {@link ConfigTracker#acceptSyncedConfig(ModConfig, byte[])}：
     * 它解析正文、换掉 {@code LoadedConfig} 并灌进 spec。</p>
     *
     * <p><b>这个方法必须幂等，否则单人游戏会自激</b>（0.1.3 的真实故障）：
     * {@code acceptSyncedConfig} 内部走 {@code ModConfig.setConfig(...)}，会<b>同步派发</b>
     * {@link net.neoforged.fml.event.config.ModConfigEvent.Reloading}；
     * {@code LibNetSync#onConfigReload} 收到 Reloading 就把服务端配置广播给所有玩家。
     * 单人游戏（内置服务端）里客户端与服务端同处一个 JVM，于是构成
     * 「应用 → Reloading → 广播 → 再应用 → ……」的无限环：实测约 65 次/秒，
     * 66 秒刷出 4336 条 {@code ConfigTracker} 的 {@code Overwriting non-null config} 警告。
     * 所以同一份正文 + 同一个 {@link ModConfig} 实例第二次进来时直接返回，不写盘、不重灌 spec；
     * {@code LibNetSync#onConfigReload} 另外用 {@link #isApplyingSync()} 挡掉自己那一发回响。</p>
     *
     * <p>写盘也只在正文与磁盘内容不同时进行：写盘会唤醒 FML 的 {@code FileWatcher}
     * （{@code ConfigWatcher} → {@code ModConfigEvent.Reloading}），单人游戏里客户端与内置服务端
     * 共用同一个 config 目录，写一次等于两边各收到一次重载。</p>
     *
     * <p>任何一步失败都只打 warn 并<b>保留本地配置</b>：同步是锦上添花，
     * 写盘失败（只读目录、磁盘满、文件被占用）不该让玩家进不了服。</p>
     *
     * @param toml 服务端下发的配置全文
     * @return 是否真的应用了新配置；正文未变化（幂等跳过）与失败都返回 {@code false}，
     *         调用方据此决定要不要重施玩家身上的效果修饰符
     */
    public static boolean applySynced(@Nullable String toml) {
        if (toml == null || toml.isBlank()) {
            return false;
        }
        ModConfig config = findCommonConfig();
        if (config == null) {
            Xlvlib.LOGGER.warn("xlvlib: 找不到本库的 COMMON 配置文件，已忽略服务端下发的配置");
            return false;
        }
        if (alreadyApplied(config, toml)) {
            // 幂等跳过：这一行就是断环点，别改成「无论如何都应用一次」
            Xlvlib.LOGGER.debug("xlvlib: 服务端下发的 COMMON 配置与本端已应用的一致，跳过");
            return false;
        }
        boolean previous = APPLYING_SYNC.get();
        APPLYING_SYNC.set(Boolean.TRUE);
        try {
            writeIfChanged(configPath(config), toml);
            ConfigTracker.acceptSyncedConfig(config, toml.getBytes(StandardCharsets.UTF_8));
            lastAppliedSyncConfig = config;
            lastAppliedSync = toml;
            rebuildDerivedData();
            Xlvlib.LOGGER.debug("xlvlib: 已应用服务端下发的 COMMON 配置");
            return true;
        } catch (Exception e) {
            // 同步失败时保留本地配置：本次不改任何东西，游戏照常进行
            Xlvlib.LOGGER.warn("xlvlib: 应用服务端下发的 COMMON 配置失败，保留本地配置", e);
            return false;
        } finally {
            APPLYING_SYNC.set(previous);
        }
    }

    /**
     * 判断这份正文是否已经应用过：正文一致、{@link ModConfig} 实例没换、且磁盘上的文件仍是这份正文。
     *
     * <p>最后一条不能省：玩家可能在我们应用完之后手改本地文件（FileWatcher 会把它重载进 spec），
     * 这时 spec 里已经不是服务端那份值，即使正文相同也必须重新应用一次。</p>
     */
    private static boolean alreadyApplied(ModConfig config, String toml) {
        if (config != lastAppliedSyncConfig || !toml.equals(lastAppliedSync)) {
            return false;
        }
        try {
            return toml.equals(Files.readString(configPath(config), StandardCharsets.UTF_8));
        } catch (Exception e) {
            // 读不出来就不当作「已应用」：宁可多应用一次，也不要漏应用
            return false;
        }
    }

    /** 正文与磁盘内容一致时就不写盘，避免无谓地唤醒 FML 的 {@code FileWatcher}（见 {@link #applySynced(String)}）。 */
    private static void writeIfChanged(Path path, String toml) throws IOException {
        if (Files.exists(path) && toml.equals(Files.readString(path, StandardCharsets.UTF_8))) {
            return;
        }
        Files.createDirectories(path.getParent());
        Files.writeString(path, toml, StandardCharsets.UTF_8);
    }

    /** COMMON 配置固定落在 config 目录下，按 FML 的默认命名规则定位文件。 */
    private static Path configPath(ModConfig config) {
        return FMLPaths.CONFIGDIR.get().resolve(config.getFileName());
    }

    /**
     * 重建从 spec 派生的数据。
     *
     * <p>当前只有一个派生层：{@link LibAttributeBonus#setOwn(List)} 用新配置重建属性黑名单。</p>
     *
     * <p>{@link #effectValue(String)} 与 {@link #heavenFireBleedingDamagePerLevel()} 都是「用时现读」，
     * 不需要重建；已经挂在实体上的属性修饰符由客户端主线程的 {@code SyncLibConfigS2CPacket} 重放，
     * 因为它要碰客户端玩家实例，不能放在这个公共类里。</p>
     *
     * <p>保留这个显式钩子是为了让「写盘 → 重载 → 灌 spec → 重建派生数据」四步顺序在代码里可见。</p>
     */
    private static void rebuildDerivedData() {
        LibAttributeBonus.setOwn(attributeBonusBlacklist());
    }

    /**
     * 取出本 mod 的 COMMON 配置，同步时用它定位配置文件。
     *
     * <p>按 modid 走 1.21.1 的 {@link ModConfigs#getModConfigs(String)} 查，而不是缓存
     * {@link ModConfig} 实例：配置会在加载/卸载/重载之间换实例，缓存旧实例会读到已经失效的配置。</p>
     *
     * @return 找不到时返回 {@code null}（未加载平台的极早期、或配置注册失败）
     */
    @Nullable
    private static ModConfig findCommonConfig() {
        for (ModConfig config : ModConfigs.getModConfigs(Xlvlib.MODID)) {
            if (config.getType() == ModConfig.Type.COMMON) {
                return config;
            }
        }
        return null;
    }

    // ---------------------------------------------------------- 改装材料战利品读取口径（未加载配置时回落旧默认值）

    public static float orokinCatalystLootNetherChance() { return COMMON_SPEC.isLoaded() ? OROKIN_CATALYST_LOOT_NETHER_CHANCE.get().floatValue() : 0.05F; }
    public static float orokinCatalystLootEndChance() { return COMMON_SPEC.isLoaded() ? OROKIN_CATALYST_LOOT_END_CHANCE.get().floatValue() : 0.05F; }
    public static int orokinCatalystLootNetherMin() { return COMMON_SPEC.isLoaded() ? OROKIN_CATALYST_LOOT_NETHER_MIN.get() : 1; }
    public static int orokinCatalystLootNetherMax() { return COMMON_SPEC.isLoaded() ? OROKIN_CATALYST_LOOT_NETHER_MAX.get() : 1; }
    public static int orokinCatalystLootEndMin() { return COMMON_SPEC.isLoaded() ? OROKIN_CATALYST_LOOT_END_MIN.get() : 1; }
    public static int orokinCatalystLootEndMax() { return COMMON_SPEC.isLoaded() ? OROKIN_CATALYST_LOOT_END_MAX.get() : 1; }
    public static float formaLootNetherChance() { return COMMON_SPEC.isLoaded() ? FORMA_LOOT_NETHER_CHANCE.get().floatValue() : 0.05F; }
    public static float formaLootEndChance() { return COMMON_SPEC.isLoaded() ? FORMA_LOOT_END_CHANCE.get().floatValue() : 0.05F; }
    public static int formaLootNetherMin() { return COMMON_SPEC.isLoaded() ? FORMA_LOOT_NETHER_MIN.get() : 1; }
    public static int formaLootNetherMax() { return COMMON_SPEC.isLoaded() ? FORMA_LOOT_NETHER_MAX.get() : 1; }
    public static int formaLootEndMin() { return COMMON_SPEC.isLoaded() ? FORMA_LOOT_END_MIN.get() : 1; }
    public static int formaLootEndMax() { return COMMON_SPEC.isLoaded() ? FORMA_LOOT_END_MAX.get() : 1; }
}
