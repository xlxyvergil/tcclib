package com.xlxyvergil.xlvlib.weapon.api;

import com.xlxyvergil.xlvlib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.xlvlib.workbench.menu.NativePage;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlots;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 泰辛商店「改装页」槽位面板模块注册表与布局解析器（common 侧，通用中性）。
 *
 * <p>本类不认识任何具体模组的业务或槽组；只按 {@link WeaponModPanelModule#claimedGroups()} 认领、
 * 按全页唯一的 {@link WeaponModPanelModule#order()}（升序，数值小在上）裁决顺序，并用库内置默认模块
 * （{@link #DEFAULT_MODULE_ID} {@code xlvlib:default}，不认领任何组）兜底未认领槽位。</p>
 *
 * <h2>严格模块布局</h2>
 * <p><b>不存在旧布局回退。</b>任何声明/布局/容量错误都立即抛出 {@link IllegalStateException} 并指明模块与原因，
 * 由开发期暴露问题，绝不再猜测一套旧几何掩盖配置错误。</p>
 * <ol>
 *   <li><b>序号</b>：每个显式注册模块声明唯一正整数 {@code order()}；重复序号注册直接抛
 *       {@link IllegalArgumentException}。所有列表、认领、绘制与输入派发统一按序号升序。</li>
 *   <li><b>认领</b>：每个已注册槽组取其所有认领者中序号最小者；没有任何认领者的槽组留给默认模块的托盘规则。</li>
 *   <li><b>区域分配（从上到下，可纵向滚动）</b>：只对至少认领了一个已注册槽组的模块调用
 *       {@code size(frame)} 与 {@code layout(frame)}。宽度上限为改装页右侧内容区
 *       {@code frame.panelW() - PANEL_PAD - frame.modInventoryX()}；可视高度为
 *       {@code frame.contentBottom() - frame.moduleTop()}。生效模块按序号升序依次向下排：
 *       每块宽高就是其声明尺寸，水平居中于背包中轴，Y 从模块区顶部开始紧密相接，互不重叠。
 *       尺寸为 {@code null}/抛异常、宽或高非正、宽度超过内容区仍立即失败；累计高度超出可视高度
 *       <b>不再失败</b>，全部模块照常按声明尺寸排布，由 {@link WeaponModPanelResolution#atScroll(int)}
 *       提供纵向滚动视图。</li>
 *   <li><b>模块本地布局</b>：{@code layout(frame)} 返回相对自己区域左上角的坐标。必须完整覆盖且仅覆盖它实际拥有的
 *       已注册槽组；任何已拥有槽组的格、请求的武器格、声明的托盘格越出自身区域，都立即失败。</li>
 *   <li><b>认领槽位</b>：本地槽位坐标加上拥有者区域原点得到最终面板坐标；库界面跳过这些槽位的默认绘制，
 *       真实 {@code Slot} 仍由库创建并位于该坐标。</li>
 *   <li><b>武器格</b>：按序号取第一个通过 {@link WeaponModPanelLayout#hasWeaponSlot()} 请求的位置，
 *       加该模块区域原点；无人请求则抛 {@link IllegalStateException}（不再回退旧默认武器位）。</li>
 *   <li><b>未认领槽位</b>：按槽组注册顺序、组内 index 升序，依次填入各生效模块按序号提供的
 *       {@link WeaponModPanelLayout#defaultTrays()}（本地坐标加各自区域原点）。没有托盘或容量不足立即失败。</li>
 *   <li><b>属性列</b>：始终由库按 {@link WeaponModPanelFrame#statsX()} 等默认几何绘制，不从模块读取。</li>
 * </ol>
 *
 * <p>注册是线程安全的：写入时整体替换不可变有序快照。重复注册同一实例忽略；同一 id 注册不同实例时保留先注册者。</p>
 */
public final class WeaponModPanelModules {

    /** 库内置默认模块的稳定 id（不认领任何槽组，仅作未认领槽位的拥有者与 {@code canInstall} 默认放行兜底）。 */
    public static final ResourceLocation DEFAULT_MODULE_ID = ResourceLocation.fromNamespaceAndPath("xlvlib", "default");

    /** 相邻生效模块盒子之间的垂直间隔（GUI 像素）；首个模块前与末个模块后不额外占用。 */
    public static final int MODULE_GAP = 10;

    /**
     * 单个模块允许声明的最大宽度（GUI 像素）：与库内置默认模块在固定面板 341×240 下的声明尺寸一致。
     * 超出部分按上限裁剪，不抛异常；规则同时写在 README_PANEL_API.md。
     */
    private static final int MAX_MODULE_W = 180;
    /** 单个模块允许声明的最大高度（GUI 像素）：与库内置默认模块在固定面板 341×240 下的声明尺寸一致。 */
    private static final int MAX_MODULE_H = 96;

    private static final Object REGISTER_LOCK = new Object();
    private static volatile List<WeaponModPanelModule> modules = List.of();

    private static final WeaponModPanelModule DEFAULT_MODULE = new WeaponModPanelModule() {
        @Override
        public ResourceLocation id() {
            return DEFAULT_MODULE_ID;
        }

        @Override
        public int order() {
            return Integer.MAX_VALUE;
        }

        @Override
        public WeaponModPanelSize size(WeaponModPanelFrame frame) {
            return new WeaponModPanelSize(1, 1);
        }

        @Override
        public Set<ResourceLocation> claimedGroups() {
            return Set.of();
        }
    };

    private WeaponModPanelModules() {
    }

    /** 内置默认模块（不认领任何槽组；仅作未认领槽位拥有者与安装校验兜底）。 */
    public static WeaponModPanelModule defaultModule() {
        return DEFAULT_MODULE;
    }

    /**
     * 注册一个面板模块。{@code null} 忽略；{@code xlvlib:default} 为库保留 id；
     * 序号必须为正整数且不能与其它模块重复（冲突抛 {@link IllegalArgumentException}）；
     * 同一实例重复注册忽略；同一 id 已有不同实例时保留先注册者并忽略本次。
     */
    public static void register(@Nullable WeaponModPanelModule module) {
        if (module == null) {
            return;
        }
        ResourceLocation id = module.id();
        if (id == null) {
            throw new IllegalArgumentException("WeaponModPanelModule.id() 不能为 null");
        }
        if (DEFAULT_MODULE_ID.equals(id)) {
            throw new IllegalArgumentException("槽组面板模块 id 不能使用保留值 " + DEFAULT_MODULE_ID);
        }
        int order = module.order();
        if (order <= 0) {
            throw new IllegalArgumentException("槽组面板模块 " + id + " 的 order() 必须为正整数，实际 " + order);
        }
        synchronized (REGISTER_LOCK) {
            List<WeaponModPanelModule> current = modules;
            for (WeaponModPanelModule existing : current) {
                if (existing == module) {
                    return;
                }
                if (existing.id().equals(id)) {
                    System.err.println("[XLVLib] 忽略重复的面板模块 id " + id + "（保留先注册者 "
                            + existing.getClass().getName() + "，忽略 " + module.getClass().getName() + "）");
                    return;
                }
                if (existing.order() == order) {
                    throw new IllegalArgumentException("槽组面板模块序号冲突：order=" + order + " 已被 "
                            + existing.id() + " 占用，不能再分配给 " + id);
                }
            }
            List<WeaponModPanelModule> next = new ArrayList<>(current.size() + 1);
            next.addAll(current);
            next.add(module);
            // 序号全局唯一，升序即确定的从下到上顺序，不依赖注册先后或 id 字典序。
            next.sort(Comparator.comparingInt(WeaponModPanelModule::order));
            modules = List.copyOf(next);
        }
    }

    /** 当前显式注册的模块（按唯一序号升序的只读快照；不含内置默认模块）。 */
    public static List<WeaponModPanelModule> registered() {
        return modules;
    }

    /**
     * 某槽组的拥有者模块：序号最小的认领者；无人认领返回 {@link #defaultModule()}。
     * 认领判断若抛异常按未认领处理。
     */
    public static WeaponModPanelModule ownerOf(@Nullable ResourceLocation groupId) {
        if (groupId == null) {
            return DEFAULT_MODULE;
        }
        for (WeaponModPanelModule module : modules) {
            try {
                if (module.claims(groupId)) {
                    return module;
                }
            } catch (RuntimeException failure) {
                System.err.println("[XLVLib] 面板模块 " + module.getClass().getName()
                        + " 在 claims() 抛出异常，已忽略: " + failure);
            }
        }
        return DEFAULT_MODULE;
    }

    /** 该槽组是否由某个自定义模块认领（即拥有者不是内置默认模块）。 */
    public static boolean isClaimed(@Nullable ResourceLocation groupId) {
        return ownerOf(groupId) != DEFAULT_MODULE;
    }

    /**
     * 模块级安装准入：交给候选卡目标槽组的拥有者模块判断；无人认领时用默认模块（恒放行）。
     * 模块抛任何异常一律视为拒绝。
     */
    public static boolean canInstall(@Nullable WeaponModInstallContext context) {
        if (context == null) {
            return false;
        }
        WeaponModPanelModule owner = ownerOf(context.group());
        try {
            return owner.canInstall(context);
        } catch (Throwable failure) {
            return false;
        }
    }

    /** 模块本地坐标在面板坐标中的落点。 */
    private record Origin(int x, int y) {
    }

    /** 未认领槽位托盘及其所属模块的区域原点。 */
    private record PlacedTray(WeaponModPanelLayout.SlotTray tray, Origin origin) {
    }

    /**
     * 按模块序号和声明尺寸解析本页布局。所有结构错误都抛 {@link IllegalStateException}，绝不回退旧布局。
     */
    public static WeaponModPanelResolution resolve(WeaponModPanelFrame frame) {
        Objects.requireNonNull(frame, "frame");
        List<WeaponModPanelModule> registered = modules;
        List<WeaponModSlotGroup> groups = WeaponModSlots.groups();
        if (groups.isEmpty() || registered.isEmpty()) {
            throw new IllegalStateException("[XLVLib] 改装页没有可用的槽位面板模块（已注册槽组="
                    + groups.size() + "，模块=" + registered.size() + "）");
        }
        int total = WeaponModSlots.totalSlots();

        // ① 认领仲裁：列表已按唯一序号升序，先声明认领者即拥有者。
        Map<ResourceLocation, WeaponModPanelModule> owners = new LinkedHashMap<>();
        for (WeaponModSlotGroup group : groups) {
            WeaponModPanelModule owner = claimOwner(group.id(), registered);
            if (owner != null) {
                owners.put(group.id(), owner);
            }
        }

        // ② 在该页实际生效的模块（至少拥有一个当前已注册槽组），按序号从上到下分配区域。
        // 纵向总高度可以超过视口：模块保持自身声明尺寸堆叠，超出部分由滚动查看，绝不压缩或抛异常。
        int regionX = frame.modInventoryX();
        int regionY = frame.moduleTop();
        int regionW = frame.panelW() - WeaponModPanelFrame.PANEL_PAD - regionX;
        int regionH = frame.contentBottom() - regionY;
        if (regionW <= 0 || regionH <= 0) {
            throw new IllegalStateException("[XLVLib] 面板过小，右侧模块区为 " + regionW + "x" + regionH);
        }
        Map<ResourceLocation, WeaponModPanelModuleBox> boxes = new LinkedHashMap<>();
        Map<ResourceLocation, WeaponModPanelLayout> applied = new LinkedHashMap<>();
        Map<ResourceLocation, Origin> origins = new LinkedHashMap<>();
        List<PlacedTray> trays = new ArrayList<>();
        int nextY = regionY;
        for (WeaponModPanelModule module : registered) {
            if (!ownsAny(module, owners)) {
                continue;
            }
            ResourceLocation id = module.id();
            String who = id + " (" + module.getClass().getName() + ")";
            WeaponModPanelSize size;
            WeaponModPanelLayout layout;
            try {
                size = module.size(frame);
                layout = module.layout(frame);
            } catch (RuntimeException failure) {
                throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 声明尺寸或布局时抛出异常", failure);
            }
            if (size == null) {
                throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 的 size() 返回 null");
            }
            if (layout == null) {
                throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 的 layout() 返回 null");
            }
            if (size.width() <= 0 || size.height() <= 0) {
                throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 声明尺寸 " + size.width() + "x"
                        + size.height() + " 非法：宽高必须为正");
            }
            // 内部校验：模块宽度/高度不得超过 180×96（与库内置默认模块一致，见 README_PANEL_API.md）；
            // 超出部分不参与布局，按上限裁到 180×96，不抛异常。
            int moduleW = Math.min(size.width(), MAX_MODULE_W);
            int moduleH = Math.min(size.height(), MAX_MODULE_H);
            int gapBefore = boxes.isEmpty() ? 0 : MODULE_GAP;
            if (moduleW > regionW) {
                throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 声明尺寸 " + size.width() + "x"
                        + size.height() + " 放不进右侧内容区 " + regionW + "x" + regionH
                        + "：宽度超过可用宽度 " + regionW + "（纵向超出可视高度时库会提供滚动，不视为错误）");
            }
            // 所有模块水平对齐玩家背包网格中轴（不再以右侧剩余区域居中）。
            int boxX = frame.inventoryCenterX() - moduleW / 2;
            int boxY = nextY + gapBefore;
            WeaponModPanelModuleBox box = new WeaponModPanelModuleBox(boxX, boxY, moduleW, moduleH);
            boxes.put(id, box);
            origins.put(id, new Origin(boxX, boxY));
            applied.put(id, layout);
            nextY = boxY + moduleH;

            // 每个被本模块拥有的组必须完整覆盖，且不能声明任何不归自己的组坐标。
            for (Map.Entry<ResourceLocation, int[]> entry : layoutDeclaredGroups(layout).entrySet()) {
                if (owners.get(entry.getKey()) != module) {
                    throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 声明了未认领槽组 "
                            + entry.getKey() + " 的坐标");
                }
            }
            for (WeaponModSlotGroup group : groups) {
                if (owners.get(group.id()) != module) {
                    continue;
                }
                if (!layout.coversGroup(group.id(), group.count())) {
                    throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 未完整覆盖认领槽组 "
                            + group.id() + "（需要 " + group.count() + " 格）");
                }
                int[] xs = layout.slotX(group.id());
                int[] ys = layout.slotY(group.id());
                for (int index = 0; index < group.count(); index++) {
                    requireInside(who, box, xs[index], ys[index], "槽组 " + group.id() + "[" + index + "]");
                }
            }
            if (layout.hasWeaponSlot()) {
                requireInside(who, box, layout.weaponX(), layout.weaponY(), "武器格");
            }
            for (WeaponModPanelLayout.SlotTray tray : layout.defaultTrays()) {
                requireTrayInside(who, box, tray);
                trays.add(new PlacedTray(tray, origins.get(id)));
            }
        }
        if (applied.isEmpty()) {
            throw new IllegalStateException("[XLVLib] 没有任何面板模块认领当前已注册槽组");
        }

        // ③ 认领槽位：模块本地坐标 + 自己区域原点 → 最终面板坐标。
        int[] slotX = new int[total];
        int[] slotY = new int[total];
        boolean[] moduleOwned = new boolean[total];
        WeaponModPanelModule[] ordinalOwners = new WeaponModPanelModule[total];
        Set<ResourceLocation> ownedGroups = new LinkedHashSet<>();
        for (WeaponModSlotGroup group : groups) {
            WeaponModPanelModule owner = owners.get(group.id());
            if (owner == null) {
                continue;
            }
            WeaponModPanelLayout layout = applied.get(owner.id());
            Origin origin = origins.get(owner.id());
            int[] xs = layout.slotX(group.id());
            int[] ys = layout.slotY(group.id());
            for (int index = 0; index < group.count(); index++) {
                int ordinal = WeaponModSlots.ordinalOf(group.id(), index);
                if (ordinal >= 0 && ordinal < total) {
                    slotX[ordinal] = origin.x() + xs[index];
                    slotY[ordinal] = origin.y() + ys[index];
                    moduleOwned[ordinal] = true;
                    ordinalOwners[ordinal] = owner;
                }
            }
            ownedGroups.add(group.id());
        }

        // ④ 武器格归库本身：固定放在左侧属性列顶部，不在任何模块盒内。模块只声明改装槽与托盘。
        for (WeaponModPanelModule module : registered) {
            WeaponModPanelLayout layout = applied.get(module.id());
            if (layout != null && layout.hasWeaponSlot()) {
                throw new IllegalStateException("[XLVLib] 面板模块 " + module.id()
                        + " 不应声明武器格；武器格由 XLVLib 统一放置与绘制");
            }
        }
        int weaponX = frame.weaponX();
        int weaponY = frame.weaponY();

        // ⑤ 未认领槽位：按槽组注册顺序填入模块托盘（加托盘所属模块的原点）。
        int trayIndex = 0;
        int within = 0;
        for (WeaponModSlotGroup group : groups) {
            if (owners.containsKey(group.id())) {
                continue;
            }
            for (int index = 0; index < group.count(); index++) {
                while (trayIndex < trays.size() && within >= trays.get(trayIndex).tray().capacity()) {
                    trayIndex++;
                    within = 0;
                }
                if (trayIndex >= trays.size()) {
                    throw new IllegalStateException("[XLVLib] 未认领槽组 " + group.id() + " 没有足够的默认托盘格");
                }
                int ordinal = WeaponModSlots.ordinalOf(group.id(), index);
                if (ordinal >= 0 && ordinal < total) {
                    PlacedTray placed = trays.get(trayIndex);
                    slotX[ordinal] = placed.origin().x() + placed.tray().slotX(within);
                    slotY[ordinal] = placed.origin().y() + placed.tray().slotY(within);
                }
                within++;
            }
        }

        int contentHeight = nextY - regionY;
        int maxScroll = Math.max(0, contentHeight - regionH);
        return new WeaponModPanelResolution(frame, weaponX, weaponY,
                frame.statsX(), frame.statsY(), frame.statsW(), frame.statsH(),
                slotX, slotY, true, moduleOwned, ordinalOwners, ownedGroups, applied, boxes,
                contentHeight, maxScroll, 0);
    }

    /** 分页解析中一个生效模块的页面分配。 */
    private record PagedModule(WeaponModPanelModule module, ResourceLocation id,
                               WeaponModPanelLayout layout, WeaponModPanelModuleBox box) {
    }

    /** 分页解析中一个默认回退托盘及其所属页面模块。 */
    private record PagedTray(WeaponModPanelLayout.SlotTray tray, Origin origin, ResourceLocation moduleId) {
    }

    /**
     * 按模块序号将生效模块自上而下装入可用高度，只有当前页放不下时才分页。每页只含当前页模块的盒子、布局与槽位；
     * 其它模块在该页既不生效也不占坐标。与 {@link #resolve(WeaponModPanelFrame)} 一样严格校验尺寸/布局/
     * 越权/托盘；任何生效模块的宽度和高度上限为 {@value #MAX_MODULE_W}×{@value #MAX_MODULE_H}
     * （README_PANEL_API.md 声明的模块尺寸上限，超出部分按上限裁剪、不抛异常）；分页模式额外要求
     * <b>每个单模块完整落在固定视口内</b>——裁剪后仍放不进视口时立即抛出带模块 id、
     * 声明尺寸、视口与框架诊断的 {@link IllegalStateException}。
     *
     * <p>旧的整体滚动 {@link #resolve(WeaponModPanelFrame)} 保留不动，仅作兼容；界面使用本方法。</p>
     */
    public static WeaponModPanelPages resolvePages(WeaponModPanelFrame frame) {
        List<Group> groups = WeaponModSlots.groups().stream().map(g -> new Group(g.id(), g.count())).toList();
        return resolvePages(frame, groups, modules, WeaponModSlots.totalSlots(), WeaponModSlots::ordinalOf);
    }
    private record Group(ResourceLocation id, int count) {}
    public static WeaponModPanelPages resolvePages(WeaponModPanelFrame frame, NativePage page,
                                                    List<? extends WeaponModPanelModule> local) {
        Map<ResourceLocation, List<Integer>> indices = new LinkedHashMap<>();
        for (var slot : page.slots()) indices.computeIfAbsent(slot.group(), k -> new ArrayList<>()).add(slot.ordinal());
        var groups = indices.entrySet().stream().map(e -> new Group(e.getKey(), e.getValue().size())).toList();
        return resolvePages(frame, groups, List.copyOf(local), page.slots().size(), (g, i) -> indices.get(g).get(i));
    }
    private static WeaponModPanelPages resolvePages(WeaponModPanelFrame frame, List<Group> groups,
            List<WeaponModPanelModule> registered, int total, java.util.function.ToIntBiFunction<ResourceLocation, Integer> ordinalOf) {
        Objects.requireNonNull(frame, "frame");
        if (groups.isEmpty() || registered.isEmpty()) {
            throw new IllegalStateException("[XLVLib] 改装页没有可用的槽位面板模块（已注册槽组="
                    + groups.size() + "，模块=" + registered.size() + "）");
        }


        // ① 认领仲裁：已按唯一序号升序，先声明认领者即拥有者。
        Map<ResourceLocation, WeaponModPanelModule> owners = new LinkedHashMap<>();
        for (Group group : groups) {
            WeaponModPanelModule owner = claimOwner(group.id(), registered);
            if (owner != null) {
                owners.put(group.id(), owner);
            }
        }

        // ② 每个生效模块独立放在单模块页顶部；任一模块自身超出固定视口立即失败。
        int regionX = frame.modInventoryX();
        int regionY = frame.moduleTop();
        int regionW = frame.panelW() - WeaponModPanelFrame.PANEL_PAD - regionX;
        int regionH = frame.contentBottom() - regionY;
        if (regionW <= 0 || regionH <= 0) {
            throw new IllegalStateException("[XLVLib] 面板过小，右侧模块区为 " + regionW + "x" + regionH);
        }
        List<PagedModule> paged = new ArrayList<>();
        List<List<PagedModule>> pageModules = new ArrayList<>();
        List<PagedModule> currentPage = null;
        List<PagedTray> trays = new ArrayList<>();
        for (WeaponModPanelModule module : registered) {
            if (!ownsAny(module, owners)) {
                continue;
            }
            ResourceLocation id = module.id();
            String who = id + " (" + module.getClass().getName() + ")";
            WeaponModPanelSize size;
            WeaponModPanelLayout layout;
            try {
                size = module.size(frame);
                layout = module.layout(frame);
            } catch (RuntimeException failure) {
                throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 声明尺寸或布局时抛出异常", failure);
            }
            if (size == null) {
                throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 的 size() 返回 null");
            }
            if (layout == null) {
                throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 的 layout() 返回 null");
            }
            if (size.width() <= 0 || size.height() <= 0) {
                throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 声明尺寸 " + size.width() + "x"
                        + size.height() + " 非法：宽高必须为正");
            }
            // 内部校验：模块宽度/高度不得超过 180×96（与库内置默认模块一致，见 README_PANEL_API.md）；
            // 超出部分不参与布局，按上限裁到 180×96，不抛异常。
            int moduleW = Math.min(size.width(), MAX_MODULE_W);
            int moduleH = Math.min(size.height(), MAX_MODULE_H);
            if (moduleW > regionW) {
                throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 声明尺寸 " + size.width() + "x"
                        + size.height() + " 放不进右侧内容区 " + regionW + "x" + regionH
                        + "：宽度超过可用宽度 " + regionW + "（单模块页要求完整容纳，不缩小、不滚动）");
            }
            if (moduleH > regionH) {
                throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 声明尺寸 " + size.width() + "x"
                        + size.height() + " 超过改装页单模块视口 " + regionW + "x" + regionH
                        + "（视口 Y " + regionY + ".." + frame.contentBottom() + "，固定面板 "
                        + frame.panelW() + "x" + frame.panelH() + "）：单模块页要求完整容纳，不缩小、不滚动；"
                        + "请增大固定面板或减小模块声明尺寸");
            }
            int boxX = frame.inventoryCenterX() - moduleW / 2;
            // 模块在页内自上而下紧密排布；当前页剩余高度不足时才另起一页。
            // 这样只有模块确实放不下时才产生分页，而不是每个模块都占一整页。
            int boxY = regionY;
            if (currentPage != null && !currentPage.isEmpty()) {
                PagedModule last = currentPage.get(currentPage.size() - 1);
                boxY = last.box().y() + last.box().height() + MODULE_GAP;
                if (boxY + moduleH > regionY + regionH) {
                    currentPage = null;
                    boxY = regionY;
                }
            }
            if (boxX < 0 || boxX + moduleW > frame.panelW()) {
                throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 的模块盒 " + boxX + ".."
                        + (boxX + moduleW) + " 超出面板左右边界 0.." + frame.panelW());
            }
            if (currentPage == null) {
                currentPage = new ArrayList<>();
                pageModules.add(currentPage);
            }
            WeaponModPanelModuleBox box = new WeaponModPanelModuleBox(boxX, boxY, moduleW, moduleH);

            for (Map.Entry<ResourceLocation, int[]> entry : layoutDeclaredGroups(layout).entrySet()) {
                if (owners.get(entry.getKey()) != module) {
                    throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 声明了未认领槽组 "
                            + entry.getKey() + " 的坐标");
                }
            }
            for (Group group : groups) {
                if (owners.get(group.id()) != module) {
                    continue;
                }
                if (!layout.coversGroup(group.id(), group.count())) {
                    throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 未完整覆盖认领槽组 "
                            + group.id() + "（需要 " + group.count() + " 格）");
                }
                int[] xs = layout.slotX(group.id());
                int[] ys = layout.slotY(group.id());
                for (int index = 0; index < group.count(); index++) {
                    requireInside(who, box, xs[index], ys[index], "槽组 " + group.id() + "[" + index + "]");
                }
            }
            if (layout.hasWeaponSlot()) {
                throw new IllegalStateException("[XLVLib] 面板模块 " + module.id()
                        + " 不应声明武器格；武器格由 XLVLib 统一放置与绘制");
            }
            for (WeaponModPanelLayout.SlotTray tray : layout.defaultTrays()) {
                requireTrayInside(who, box, tray);
                trays.add(new PagedTray(tray, new Origin(boxX, boxY), id));
            }
            PagedModule pagedModule = new PagedModule(module, id, layout, box);
            currentPage.add(pagedModule);
            paged.add(pagedModule);
        }
        if (paged.isEmpty()) {
            throw new IllegalStateException("[XLVLib] 没有任何面板模块认领当前已注册槽组");
        }

        // ③ 未认领槽位：仍按槽组注册顺序填入各生效模块的默认托盘，但只出现在托盘所属模块的那一页。
        int[] unclaimedX = new int[total];
        int[] unclaimedY = new int[total];
        ResourceLocation[] unclaimedPage = new ResourceLocation[total];
        int trayIndex = 0;
        int within = 0;
        for (Group group : groups) {
            if (owners.containsKey(group.id())) {
                continue;
            }
            for (int index = 0; index < group.count(); index++) {
                while (trayIndex < trays.size() && within >= trays.get(trayIndex).tray().capacity()) {
                    trayIndex++;
                    within = 0;
                }
                if (trayIndex >= trays.size()) {
                    throw new IllegalStateException("[XLVLib] 未认领槽组 " + group.id() + " 没有足够的默认托盘格");
                }
                int ordinal = ordinalOf.applyAsInt(group.id(), index);
                if (ordinal >= 0 && ordinal < total) {
                    PagedTray placed = trays.get(trayIndex);
                    unclaimedX[ordinal] = placed.origin().x() + placed.tray().slotX(within);
                    unclaimedY[ordinal] = placed.origin().y() + placed.tray().slotY(within);
                    unclaimedPage[ordinal] = placed.moduleId();
                }
                within++;
            }
        }

        // ④ 构造每页的解析：同页可同时激活多个模块，只填本页模块认领的槽位与本页托盘里的未认领槽位，其余保持 HIDDEN。
        int weaponX = frame.weaponX();
        int weaponY = frame.weaponY();
        List<ResourceLocation> pageIds = new ArrayList<>(pageModules.size());
        Map<ResourceLocation, WeaponModPanelResolution> pages = new LinkedHashMap<>();
        for (List<PagedModule> modulesOnPage : pageModules) {
            int[] slotX = new int[total];
            int[] slotY = new int[total];
            java.util.Arrays.fill(slotX, WeaponModPanelResolution.HIDDEN_COORD);
            java.util.Arrays.fill(slotY, WeaponModPanelResolution.HIDDEN_COORD);
            boolean[] moduleOwned = new boolean[total];
            WeaponModPanelModule[] ordinalOwners = new WeaponModPanelModule[total];
            Set<ResourceLocation> ownedGroups = new LinkedHashSet<>();
            Map<ResourceLocation, WeaponModPanelLayout> applied = new LinkedHashMap<>();
            Map<ResourceLocation, WeaponModPanelModuleBox> boxes = new LinkedHashMap<>();
            int contentHeight = 0;
            for (PagedModule pm : modulesOnPage) {
                applied.put(pm.id(), pm.layout());
                boxes.put(pm.id(), pm.box());
                contentHeight = Math.max(contentHeight, pm.box().y() + pm.box().height() - regionY);
                for (Group group : groups) {
                    if (owners.get(group.id()) != pm.module()) {
                        continue;
                    }
                    int[] xs = pm.layout().slotX(group.id());
                    int[] ys = pm.layout().slotY(group.id());
                    for (int index = 0; index < group.count(); index++) {
                        int ordinal = ordinalOf.applyAsInt(group.id(), index);
                        if (ordinal >= 0 && ordinal < total) {
                            slotX[ordinal] = pm.box().x() + xs[index];
                            slotY[ordinal] = pm.box().y() + ys[index];
                            moduleOwned[ordinal] = true;
                            ordinalOwners[ordinal] = pm.module();
                        }
                    }
                    ownedGroups.add(group.id());
                }
                for (int ordinal = 0; ordinal < total; ordinal++) {
                    if (pm.id().equals(unclaimedPage[ordinal])) {
                        slotX[ordinal] = unclaimedX[ordinal];
                        slotY[ordinal] = unclaimedY[ordinal];
                    }
                }
            }
            WeaponModPanelResolution page = new WeaponModPanelResolution(frame, weaponX, weaponY,
                    frame.statsX(), frame.statsY(), frame.statsW(), frame.statsH(),
                    slotX, slotY, true, moduleOwned, ordinalOwners, ownedGroups, applied, boxes,
                    contentHeight, 0, 0);
            ResourceLocation pageKey = modulesOnPage.get(0).id();
            pageIds.add(pageKey);
            pages.put(pageKey, page);
        }
        return new WeaponModPanelPages(frame, pageIds, pages);
    }

    private static Map<ResourceLocation, int[]> layoutDeclaredGroups(WeaponModPanelLayout layout) {
        // 仅用于发现“声明了不归自己的组”；空 map 表示没有越权声明。
        Map<ResourceLocation, int[]> declared = new LinkedHashMap<>();
        for (ResourceLocation id : layout.declaredGroups()) {
            int[] xs = layout.slotX(id);
            if (xs != null) {
                declared.put(id, xs);
            }
        }
        return declared;
    }

    private static void requireInside(String who, WeaponModPanelModuleBox box, int x, int y, String what) {
        if (x < 0 || y < 0 || x + WeaponModSlotGroup.SLOT_SIZE > box.width()
                || y + WeaponModSlotGroup.SLOT_SIZE > box.height()) {
            throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 的 " + what + " 本地坐标 (" + x + ","
                    + y + ") 超出声明区域 " + box.width() + "x" + box.height());
        }
    }

    private static void requireTrayInside(String who, WeaponModPanelModuleBox box, WeaponModPanelLayout.SlotTray tray) {
        int right = tray.x() + (tray.columns() - 1) * tray.pitchX() + WeaponModSlotGroup.SLOT_SIZE;
        int bottom = tray.y() + (tray.rows() - 1) * tray.pitchY() + WeaponModSlotGroup.SLOT_SIZE;
        if (tray.x() < 0 || tray.y() < 0 || right > box.width() || bottom > box.height()) {
            throw new IllegalStateException("[XLVLib] 面板模块 " + who + " 的默认托盘超出声明区域 "
                    + box.width() + "x" + box.height());
        }
    }

    @Nullable
    private static WeaponModPanelModule claimOwner(ResourceLocation groupId, List<WeaponModPanelModule> registered) {
        for (WeaponModPanelModule module : registered) {
            try {
                if (module.claims(groupId)) {
                    return module;
                }
            } catch (RuntimeException failure) {
                System.err.println("[XLVLib] 面板模块 " + module.getClass().getName()
                        + " 在 claims() 抛出异常，已忽略: " + failure);
            }
        }
        return null;
    }

    private static boolean ownsAny(WeaponModPanelModule module, Map<ResourceLocation, WeaponModPanelModule> owners) {
        for (WeaponModPanelModule owner : owners.values()) {
            if (owner == module) {
                return true;
            }
        }
        return false;
    }
}
