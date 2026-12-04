package com.xlxyvergil.tcclib.config;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.util.LibAttributeBonus;
import com.xlxyvergil.tcclib.util.LibConflicts;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * tcclib 的配置真值源。
 * <p>
 * 本库的配置面被压到最小：只有三段
 * <ul>
 *   <li>{@code heaven_fire_bleeding.damagePerLevel}（见 {@link #COMMON_SPEC}），
 *       天火流血效果的跨模组共享参数，必须由库自己声明才能在注册期可用；</li>
 *   <li>{@code effect_value.*}（{@link #effectValue(String)}），本库 15 个效果各一级的加成数值。
 *       数值在<b>施加效果时</b>读取，所以改配置后新施加的效果立即生效，不必重启；
 *       注册期读不到配置也没关系——那时只登记效果本身，不登记数值；</li>
 *   <li>{@code attribute_bonus_blacklist.attributes}（{@link #attributeBonusBlacklist()}），
 *       全属性加成时要跳过的属性清单，判定见 {@link LibAttributeBonus}；</li>
 *   <li>{@code core_effect_map_guard.enabled}（{@link #coreEffectMapGuard()}），
 *       效果表层保护的运行期开关，判定见 {@link com.xlxyvergil.tcclib.util.LibEffectGuard}。</li>
 * </ul>
 * 其余配置键（最大等级、持续时间、延迟时长、各种黑名单等）一律留在各内容模组，不进库。
 * </p>
 * <p>
 * 另一段「跨族共享」的数据 {@code curio_conflicts}（饰品互斥表）仍沿用推送式注入：
 * 父模组在配置载入/重载后调用 {@link #contribute(List)} 把当前值推给本库。
 * </p>
 */
public final class LibConfig {

    /** 天火流血配置段名。 */
    private static final String HEAVEN_FIRE_BLEEDING = "heaven_fire_bleeding";

    /** 本库唯一的配置规格；由 {@link com.xlxyvergil.tcclib.Tcclib} 构造器注册为 COMMON。 */
    public static final ForgeConfigSpec COMMON_SPEC;

    /** {@code heaven_fire_bleeding.damagePerLevel}：存负数，默认 -0.1。 */
    private static final ForgeConfigSpec.DoubleValue HEAVEN_FIRE_BLEEDING_DAMAGE_PER_LEVEL;

    /** 默认值单独抽出来，避免「配置未载入」兜底值与 defineInRange 默认值漂移。 */
    private static final double HEAVEN_FIRE_BLEEDING_DAMAGE_PER_LEVEL_DEFAULT = -0.1D;

    /** 效果每级数值配置段名。 */
    private static final String EFFECT_VALUE = "effect_value";

    /** 全属性加成黑名单的段名。 */
    private static final String ATTRIBUTE_BONUS_BLACKLIST = "attribute_bonus_blacklist";

    /** {@code attribute_bonus_blacklist.attributes}：全属性加成时要跳过的属性注册名。 */
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> ATTRIBUTE_BONUS_BLACKLIST_ATTRIBUTES;

    /** 效果表层保护开关的段名。 */
    private static final String CORE_EFFECT_MAP_GUARD = "core_effect_map_guard";

    /** {@code core_effect_map_guard.enabled}：效果表层保护开关，默认开启。 */
    private static final ForgeConfigSpec.BooleanValue CORE_EFFECT_MAP_GUARD_ENABLED;

    /** 效果数值的统一取值范围：0 ~ 10（按效果自身语义是百分比或点数）。 */
    private static final double EFFECT_VALUE_MIN = 0.0D;

    /** 效果数值的统一取值范围上界。 */
    private static final double EFFECT_VALUE_MAX = 10.0D;

    /**
     * 效果 key（效果 id 的下划线名）→ 配置项句柄。
     * <p>静态初始化期填满，之后只读；配置未载入时这些句柄的 {@code get()} 会抛异常，
     * 因此一律通过 {@link #effectValue(String)} 取值。</p>
     */
    private static final Map<String, ForgeConfigSpec.DoubleValue> EFFECT_VALUES = new LinkedHashMap<>(32);

    /**
     * 效果 key → 编译期默认值。
     * <p>与各 effect 类的 {@code DEFAULT_VALUE_PER_LEVEL} 必须一致（那是存档与平衡的基线），
     * 配置未载入或 key 缺失时回落到这里，不抛异常。</p>
     */
    private static final Map<String, Double> EFFECT_VALUE_DEFAULTS = new LinkedHashMap<>(32);

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.comment("天火流血效果配置（tcclib 内置，跨模组共享）").push(HEAVEN_FIRE_BLEEDING);
        HEAVEN_FIRE_BLEEDING_DAMAGE_PER_LEVEL = builder
            .comment("每级流血伤害占目标最大生命值的比例。",
                "存负数：默认 -0.1 表示每级扣除目标 10% 最大生命值（-0.1 × 最大生命 × (等级+1)）；",
                "取值范围 [-1, 0]。使用时取负换算成正的伤害比例，0 表示不流血。")
            .defineInRange("damagePerLevel", HEAVEN_FIRE_BLEEDING_DAMAGE_PER_LEVEL_DEFAULT, -1.0D, 0.0D);
        builder.pop();

        builder.comment("本库 15 个效果的每级加成数值（tcclib 内置）",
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
            "默认空表示不排除任何属性。")
            .push(ATTRIBUTE_BONUS_BLACKLIST);
        ATTRIBUTE_BONUS_BLACKLIST_ATTRIBUTES = builder
            .comment("要跳过的属性注册名列表。")
            .defineListAllowEmpty(List.of("attributes"), List.<String>of(), o -> o instanceof String);
        builder.pop();

        // 效果表层保护开关：getActiveEffectsMap()/getActiveEffects() 是否返回受控视图
        builder.comment("效果表层保护开关（tcclib 内置）",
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

        COMMON_SPEC = builder.build();
    }

    /**
     * 登记一个效果数值键。
     *
     * @param builder      配置构建器
     * @param key          效果 key（效果 id 去掉命名空间后的下划线名）
     * @param defaultValue 编译期默认值，必须与效果类的 {@code DEFAULT_VALUE_PER_LEVEL} 一致
     */
    private static void defineEffectValue(ForgeConfigSpec.Builder builder, String key, double defaultValue) {
        builder.comment("该效果每级的属性加成值（百分比/点数按效果自身语义）。");
        EFFECT_VALUES.put(key, builder.defineInRange(key, defaultValue, EFFECT_VALUE_MIN, EFFECT_VALUE_MAX));
        EFFECT_VALUE_DEFAULTS.put(key, defaultValue);
    }

    /** curio_conflicts 的当前值；null 表示父模组尚未注入（配置还没载入）。 */
    private static volatile List<String> curioConflicts;

    /** 由 curio_conflicts 解析出的互斥表；未注入时为 null，调用方不要缓存这个结果。 */
    private static volatile Map<String, Set<String>> conflictMap;

    private LibConfig() {
    }

    /**
     * 扩展点：父模组把当前配置里的 {@code curio_conflicts} 推送进来。
     * <p>可重复调用；每次调用都会重建互斥表，因此配置重载后调用一次即可。</p>
     *
     * <p>本方法同时把这份组表转交给 {@link LibConflicts#setOwnGroups(List)}：
     * <b>判定唯一真值源是 {@link LibConflicts}</b>，{@link #conflicts()} 只是为了不打断旧调用方
     * 才继续维护一份「全限定名」视角的兼容表。新代码请直接用
     * {@link LibConflicts#isConflicting(net.minecraft.world.item.ItemStack, net.minecraft.world.item.ItemStack)}。</p>
     *
     * @param conflictGroups 每组是一串用逗号分隔的物品注册名
     */
    public static synchronized void contribute(List<? extends String> conflictGroups) {
        List<String> copy = conflictGroups == null ? List.of() : List.copyOf(conflictGroups);
        conflictMap = buildConflicts(copy);
        // 先写表再写标记，保证读到 isLoaded()==true 的一方一定能看到已建好的表
        curioConflicts = copy;
        // 互斥引擎：本库这一份走 setOwnGroups，内容模组的走 LibConflicts.setOtherGroups
        LibConflicts.setOwnGroups(copy);
        // 属性黑名单顺带刷新一次：内容模组重载时一并调用，避免库的配置后载入后永远读不到真值
        if (COMMON_SPEC.isLoaded()) {
            LibAttributeBonus.setOwn(attributeBonusBlacklist());
        }
    }

    /** 父模组是否已经注入过配置。未注入前互斥表按「空表且不缓存」处理。 */
    public static boolean isLoaded() {
        return curioConflicts != null;
    }

    /** 当前 curio_conflicts 值；未注入时返回空表。 */
    public static List<String> curioConflicts() {
        List<String> list = curioConflicts;
        return list == null ? List.of() : list;
    }

    /**
     * 解析好的互斥表：物品注册名 → 与之冲突的物品注册名集合。
     *
     * <p><b>这是兼容视图，不是判定入口。</b>键与值都是全限定名（如 {@code tcc:argon_scope}），
     * 拆分后命名空间一改就对不上；真正的判定请用
     * {@link LibConflicts#isConflicting(net.minecraft.world.item.ItemStack, net.minecraft.world.item.ItemStack)}
     * （它把名字归一化成 path 再比）。</p>
     *
     * @return 未注入配置时返回 null（调用方据此判断「还不能缓存」）
     */
    @Nullable
    public static Map<String, Set<String>> conflicts() {
        return conflictMap;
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
     * 配置键 {@code effect_value.<key>} 的当前值：该效果每级的加成数值。
     *
     * <p><b>两端同源</b>：服务端登录时把自己这份 {@code tcclib-common.toml} 全文下发给客户端，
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
        ForgeConfigSpec.DoubleValue value = EFFECT_VALUES.get(key);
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
     * 取出本库自己那份 {@code tcclib-common.toml} 的<b>全文</b>（含注释），用于整份下发给客户端。
     *
     * <p>为什么读文件而不是重新序列化 spec：文件里带着玩家自己的注释与键顺序，
     * 原样传过去，客户端写盘后本地文件与服务端逐字一致，出问题时两边可以直接对比。</p>
     *
     * <p><b>只读不写</b>；配置还没落盘、或者平台是「内存配置」时返回 {@code null}，由调用方跳过本次同步。</p>
     */
    @Nullable
    public static String toTomlString() {
        ModConfig config = findCommonConfig();
        if (config == null || !(config.getConfigData() instanceof CommentedFileConfig fileConfig)) {
            return null;
        }
        try {
            return Files.readString(fileConfig.getNioPath(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            // 读不到就是这次不发包，客户端继续用自己的本地配置，绝不能因为同步失败打断登录
            Tcclib.LOGGER.warn("tcclib: 读取本端 COMMON 配置文件失败，本次跳过配置同步", e);
            return null;
        }
    }

    /**
     * 客户端收到服务端下发的配置后调用：写盘 → 重读文件 → 灌进 spec → 重建派生数据。
     *
     * <p>四步顺序不能换：{@code acceptConfig} 读的是 {@code fileConfig} 里已载入的内存值，
     * 所以必须先 {@code load()}；而 {@code acceptConfig} <b>不会</b>触发
     * {@link net.minecraftforge.fml.event.config.ModConfigEvent}，依赖配置的数据必须显式重建。</p>
     *
     * <p>任何一步失败都只打 warn 并<b>保留本地配置</b>：同步是锦上添花，
     * 写盘失败（只读目录、磁盘满、文件被占用）不该让玩家进不了服。</p>
     *
     * @param toml 服务端下发的配置全文
     * @return 是否成功应用；失败时本地配置保持原样
     */
    public static boolean applySynced(@Nullable String toml) {
        if (toml == null || toml.isBlank()) {
            return false;
        }
        ModConfig config = findCommonConfig();
        if (config == null || !(config.getConfigData() instanceof CommentedFileConfig fileConfig)) {
            Tcclib.LOGGER.warn("tcclib: 找不到本库的 COMMON 配置文件，已忽略服务端下发的配置");
            return false;
        }
        try {
            Files.writeString(fileConfig.getNioPath(), toml, StandardCharsets.UTF_8);
            fileConfig.load();
            COMMON_SPEC.acceptConfig(fileConfig);
            rebuildDerivedData();
            Tcclib.LOGGER.debug("tcclib: 已应用服务端下发的 COMMON 配置");
            return true;
        } catch (Exception e) {
            // 同步失败时保留本地配置：本次不改任何东西，游戏照常进行
            Tcclib.LOGGER.warn("tcclib: 应用服务端下发的 COMMON 配置失败，保留本地配置", e);
            return false;
        }
    }

    /**
     * 重建从 spec 派生的数据。
     *
     * <p>两个派生层，顺序无依赖，逐个重建：</p>
     * <ul>
     *   <li>{@link LibConflicts#rebuild()}：合并所有 provider 的互斥组表（本库这份已在
     *       {@link #contribute(List)} 里写入，此处只做合并）；</li>
     *   <li>{@link LibAttributeBonus#setOwn(List)}：用新配置重建属性黑名单。</li>
     * </ul>
     *
     * <p>{@link #effectValue(String)} 与 {@link #heavenFireBleedingDamagePerLevel()} 都是「用时现读」，
     * 不需要重建；已经挂在实体上的属性修饰符由客户端主线程的 {@code SyncLibConfigS2CPacket} 重放，
     * 因为它要碰客户端玩家实例，不能放在这个公共类里。</p>
     *
     * <p>保留这个显式钩子是为了让「写盘 → 重载 → 灌 spec → 重建派生数据」四步顺序在代码里可见。</p>
     */
    private static void rebuildDerivedData() {
        LibConflicts.rebuild();
        LibAttributeBonus.setOwn(attributeBonusBlacklist());
    }

    /**
     * 取出本 mod 的 COMMON 配置，同步时用它定位配置文件。
     *
     * <p>按 modid 在 {@link ConfigTracker} 的 COMMON 集合里查，而不是缓存 {@link ModConfig} 实例：
     * 配置会在加载/卸载/重载之间换实例，缓存旧实例会读到已经失效的 {@code ConfigData}。</p>
     *
     * @return 找不到时返回 {@code null}（未加载平台的极早期、或配置注册失败）
     */
    @Nullable
    private static ModConfig findCommonConfig() {
        Set<ModConfig> configs = ConfigTracker.INSTANCE.configSets().get(ModConfig.Type.COMMON);
        if (configs == null) {
            return null;
        }
        for (ModConfig config : configs) {
            if (Tcclib.MODID.equals(config.getModId())) {
                return config;
            }
        }
        return null;
    }

    /** 同一组的成员互相冲突（含自身），与旧实现语义一致。 */
    private static Map<String, Set<String>> buildConflicts(List<String> groups) {
        Map<String, Set<String>> map = new HashMap<>();
        for (String group : groups) {
            if (group == null || group.isBlank()) {
                continue;
            }
            Set<String> groupSet = new HashSet<>();
            for (String item : group.split(",")) {
                String name = item.trim();
                if (!name.isEmpty()) {
                    groupSet.add(name);
                }
            }
            for (String name : groupSet) {
                map.computeIfAbsent(name, k -> new HashSet<>()).addAll(groupSet);
            }
        }
        return Collections.unmodifiableMap(map);
    }
}
