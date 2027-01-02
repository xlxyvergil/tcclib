package com.xlxyvergil.xlvlib.workbench.menu;

import com.xlxyvergil.xlvlib.registry.LibContent;
import com.xlxyvergil.xlvlib.recipe.ShopCatalogManager;

import com.xlxyvergil.xlvlib.workbench.WorkbenchCoreBlockEntity;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlots;
import com.xlxyvergil.xlvlib.registry.LibContent;
import com.xlxyvergil.xlvlib.modding.net.*;
import com.xlxyvergil.xlvlib.modding.ModdingPolarity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import com.xlxyvergil.xlvlib.fusion.FusionUpgradeUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 泰辛商店菜单。
 *
 * <p>购买页是纯客户端的列表/购物车界面，服务端不保存任何库存状态；
 * 玩家背包槽位只是挂在这里，让 {@link net.minecraft.server.level.ServerPlayer#tick()} 的
 * {@code broadcastChanges()} 能把购买后的背包变化同步给客户端（界面里要显示「持有 N」）。</p>
 *
 * <p>「出售」页不同：出售区的物品<b>真的离开玩家背包</b>，进到本菜单服务端持有的
 * {@link #saleList}（每人一份，随菜单销毁）。这样关界面、被别的模组搬动、中途死亡都不会
 * 产生幽灵条目或复制；界面关闭时由 {@link #removed(Player)} 归还。</p>
 *
 * <p>出售区故意<b>不</b>做成定长容器：定长容器必然有格数，那就是玩家感知到的容量上限。
 * 这里用动态列表 + 自定义 S2C 包（{@code ShopSaleListS2CPacket}）整份同步，
 * 客户端只持有只读副本用于渲染。</p>
 *
 * <p>「强化」页多一个真实容器槽（菜单第 {@link #UPGRADE_SLOT} 号）：一件可升级改装件
 * 临时放在那里，服务端事务（{@code ShopUpgradeHandler}）读它、改它的 NBT，关界面时与出售区一起归还。
 * 它和出售区相反——是普通槽位，玩家可以用原版左键自由拾取 / 放下。</p>
 *
 * <p>换到的内融核心不进背包，而是累加进工作台方块实体自己的池里。
 * 池的读取走一个数据槽（{@link #poolCount()}），客户端只认同步缓存、不碰方块实体。</p>
 */
public class TeshinShopMenu extends AbstractContainerMenu {

    /** tab 下标：0 购买页，1 出售页，2 强化页，3 改装页。界面与布局共用这套常量。 */
    public static final int TAB_BUY = 0;
    public static final int TAB_SELL = 1;
    public static final int TAB_UPGRADE = 2;
    public static final int TAB_MOD = 3;

    /**
     * 玩家背包 41 格（主背包 0..35 + 快捷栏 36..40）现在是菜单的第 0..40 号槽。
     *
     * <p>出售区不再占用菜单槽位：它是 {@link #saleList} 这个动态列表，没有格数就没有上限。</p>
     */
    public static final int PLAYER_START = 0;
    public static final int PLAYER_SLOTS = 41;
    public static final int PLAYER_END = PLAYER_START + PLAYER_SLOTS;

    /**
     * 升级栏位（强化页唯一的真实槽）的菜单下标：紧接玩家背包 41 格之后。
     *
     * <p>它是普通容器槽而不是「选中」语义：物品真的被暂存在这里，关界面时由
     * {@link #removed(Player)} 归还。客户端重排槽位时必须把这个下标写回去（见
     * {@link #applyTabLayout}），否则点击包会按新列表位置去找槽、指到别的格子。</p>
     */
    public static final int UPGRADE_SLOT = PLAYER_END;

    /**
     * 改装页的槽位（紧接升级栏位之后）：
     * 武器格 {@link #MOD_WEAPON_SLOT}（菜单下标 42）+ 10 个已安装改装位 {@code 43..52}：
     * 普通槽 8 个（43..50，本地下标 0..7）+ 特殊槽 1 个（51，本地下标 8）+ 赋能槽 1 个（52，本地下标 9）。
     *
     * <p>全部是普通 {@link Slot} 子类，只覆写 {@code mayPlace/mayPickup/getMaxStackSize}，
     * 绝不覆写 {@code set/onTake/setChanged/setByPlayer} 做同步副作用；所有落盘只在
     * {@link TeshinModSession} 的容器 listener 与 {@code finish} 里发生。53 个槽位全部走原版容器同步。</p>
     */
    public static final int MOD_WEAPON_SLOT = UPGRADE_SLOT + 1;
    public static final int MOD_SLOT_BASE = MOD_WEAPON_SLOT + 1;
    /**
     * 改装位总数（动态）：由已注册槽组（{@link WeaponModSlots}）决定，随扩展注册增长。
     * 菜单槽位布局：玩家 0..40、升级 41、武器 42、改装位 43 .. 43+总数-1。
     */
    public static int modSlotCount() {
        return WeaponModSlots.totalSlots();
    }

    /** stillValid 的距离平方：4 格的平方。1.20.1 的 Player 没有 canInteractWithBlock。 */
    /** stillValid 的距离平方：4 格的平方。 */
    private static final double MAX_DISTANCE_SQR = 16.0D;

    /**
     * 数据槽 0..3 = 池的 4 段 16 位（bit 0..63）。
     *
     * <p>数据槽（{@code ClientboundContainerSetDataPacket}）以 16 位 short 传输，一个通道只装 16 位；
     * 池是 {@code long}，必须 4 段才拼得回完整 64 位。旧实现只开一个通道，超过 65535 的部分
     * 客户端永远看不到：显示停在 65535，{@code TeshinShopScreen#canUpgrade} 还会按这个残缺值
     * 判断「池够不够本次消耗」，消耗一旦超过它就永远点不动。</p>
     *
     * <p>每段都可能以负数到达（16 位有符号），{@link #poolCount()} 用 {@code & 0xFFFFL} 还原；
     * 池恒在 {@code 0..Long.MAX_VALUE}，最高段最多 0x7FFF，左移 48 位不会污染符号位。</p>
     */
    private static final int DATA_POOL_LOW = 0;
    private static final int DATA_POOL_HIGH = 1;
    private static final int DATA_POOL_HIGHER = 2;
    private static final int DATA_POOL_TOP = 3;
    private static final int DATA_COUNT = 4;

    private final BlockPos pos;
    private final TeshinClock clock;
    private final List<NativeSession> nativeSessions = new ArrayList<>();
    private final int weaponEnd = MOD_SLOT_BASE + modSlotCount();
    private final String shape;
    private boolean closed, announced;
    private ItemStack weaponBaseline = ItemStack.EMPTY;

    public int activeTab() { return TeshinPages.tab(clock.page()); }
    /** 是否处于购买界面（原购买页或任意注册的商店标签）。 */
    public boolean buyTabActive() {
        int tab = activeTab();
        return tab == TAB_BUY || TeshinPages.shopId(tab) != null;
    }
    /** 当前购买页对应的商店；非购买页返回 null。 */
    @Nullable
    public ResourceLocation activeShop() {
        int tab = activeTab();
        return tab == TAB_BUY ? ShopCatalogManager.DEFAULT_SHOP : TeshinPages.shopId(tab);
    }
    public boolean nativeActive() { return TeshinPages.isNativeTab(activeTab()); }
    public boolean ready() { return !closed && clock.ready(); }
    public TeshinActionContext pending() { return clock.pending(); }
    public TeshinActionContext request() { return clientSide && !closed ? clock.begin() : null; }
    public TeshinActionContext context() { return clock.snapshot(); }
    private NativeSession active() {
        for (var s : nativeSessions) if (s.page.id().equals(clock.page())) return s;
        return null;
    }
    public int hostIndex() { var s = active(); return s == null ? MOD_WEAPON_SLOT : s.base; }
    public ItemStack panelStack() { var s = active(); return s == null ? weaponStack() : s.stack(); }
    /** Aggregated bonuses for the active native page; read-only and never throws to the screen. */
    public List<NativeHostAdapter.Stat> panelStats() {
        var s = active();
        if (s == null) return List.of();
        try { return s.page.adapter().stats(s.stack()); } catch (RuntimeException ignored) { return List.of(); }
    }
    /** Capacity-doubling material for the active native page; weapons and non-native pages use the Lib catalyst. */
    public Item panelCatalyzeMaterial() {
        var s = active();
        return s == null ? LibContent.OROKIN_CATALYST.get() : s.page.adapter().catalyzeMaterial();
    }
    public boolean receive(TeshinWire.Ack ack) {
        if (!clientSide || closed || ack.current().containerId() != containerId) return false;
        if (!shape.equals(ack.shape())) { playerInventory.player.closeContainer(); return false; }
        return clock.sync(ack.current(), ack.reply());
    }
    public boolean claim(ServerPlayer player, TeshinActionContext c) {
        if (clientSide || player.containerMenu != this || !stillValid(player)) return false;
        observeWeapon();
        return clock.claim(c);
    }
    public void select(ResourceLocation target) {
        if (TeshinPages.tab(target) < 0 || target.equals(clock.page())) return;
        resetQuickCraft();
        clock.advance(target);
    }
    public void committed() {
        weaponBaseline = weaponStack().copy();
        clock.advance(clock.page());
        playerInventory.setChanged();
    }
    public void exchange(TeshinActionContext.Exchange x) {
        var s = active();
        if (s != null && x.stateId() == getStateId() && s.exchange(x)) committed();
    }
    public ModdingResultS2CPacket.Status paid(Item material, ResourceLocation group, int index, ModdingPolarity polarity) {
        return active().paid(material, group, index, polarity, stack -> playerInventory.player.drop(stack, false));
    }
    public void ack(ServerPlayer player, TeshinActionContext reply) {
        if (player.containerMenu != this || player != playerInventory.player || closed) return;
        if (!stillValid(player)) { player.closeContainer(); return; }
        super.sendAllDataToRemote();
        ModdingNet.sync(player, new TeshinWire.Ack(clock.snapshot(), reply, shape));
    }
    private void observeWeapon() {
        if (ItemStack.matches(weaponBaseline, weaponStack())) return;
        weaponBaseline = weaponStack().copy();
        clock.advance(clock.page());
        if (playerInventory.player instanceof ServerPlayer server)
            ModdingNet.sync(server, new TeshinWire.Ack(clock.snapshot(), null, shape));
    }
    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (!closed && playerInventory.player instanceof ServerPlayer server && server.containerMenu == this) {
            if (!announced) {
                announced = true;
                ModdingNet.sync(server, new TeshinWire.Ack(clock.snapshot(), null, shape));
            }
            observeWeapon();
        }
    }
    @Override public void initializeContents(int state, List<ItemStack> items, ItemStack carried) {
        if (items.size() != slots.size()) { playerInventory.player.closeContainer(); return; }
        super.initializeContents(state, items, carried);
    }

    /** 玩家背包引用：重排槽位时要用它重建 {@link Slot}（见 {@link #applyTabLayout}）。 */
    private final Inventory playerInventory;

    /** 服务端写池用；客户端只读同步缓存，不读它。 */
    private final WorkbenchCoreBlockEntity blockEntity;
    private final boolean clientSide;

    /**
     * 出售区：服务端持有的动态列表，无容量上限。
     *
     * <p>物品从玩家背包移入这里后就离开了背包，界面关闭时由 {@link #removed(Player)} 归还。
     * 放这里而不是方块实体，是因为出售区是「这个玩家正在操作的东西」，
     * 不该被同一个方块的第二个玩家看见；而且菜单销毁时归还物品的责任也落在这份列表上。</p>
     */
    private final List<ItemStack> saleList = new ArrayList<>();

    /**
     * 强化页的升级栏位容器（1 格）。
     *
     * <p>与出售区相反，这里<b>是</b>一个真实容器槽：物品从玩家背包搬进这一格之后仍然「存在」，
     * 由原版槽位同步负责显示，服务端事务（{@code ShopUpgradeHandler}）只读这一格。
     * 用独立的 {@link SimpleContainer} 而不是塞进方块实体，是因为它是「这个玩家正在操作的东西」，
     * 关界面时必须跟着 {@link #removed(Player)} 归还给玩家。</p>
     */
    private final SimpleContainer upgradeContainer = new SimpleContainer(1);

    /**
     * 改装页的武器格容器（1 格，单堆叠）：服务端权威，客户端是原版槽位同步的镜像。
     * 改用独立的 {@link SimpleContainer} 而不是方块实体：它是「这个玩家正在改装的东西」，
     * 关界面时由 {@link TeshinModSession#finish(Player)} 归还。
     */
    private final SimpleContainer weaponContainer = new SimpleContainer(1) {
        @Override
        public int getMaxStackSize() {
            return 1;
        }
    };

    /**
     * 已安装改装位容器（10 格＝普通 8 + 特殊 1 + 赋能 1，每格单堆叠）：内容是武器 {@code xlvlib_mods} 的权威视图实例。
     * 只在服务端容器 listener / 会话载入 / {@code finish} 里被会话写入。
     */
    private final SimpleContainer installedModsContainer = new SimpleContainer(modSlotCount()) {
        @Override
        public int getMaxStackSize() {
            return 1;
        }
    };

    /** 改装页状态机：唯一写入口原地改绑定武器根 tag 的 {@code xlvlib_mods}。 */
    private final TeshinModSession modSession;

    /** 客户端缓存（ContainerData 只在服务端 get、两侧 set）。 */
    private final int[] clientData = new int[DATA_COUNT];

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            if (TeshinShopMenu.this.clientSide) {
                return index >= 0 && index < TeshinShopMenu.this.clientData.length
                        ? TeshinShopMenu.this.clientData[index]
                        : 0;
            }
            WorkbenchCoreBlockEntity core = TeshinShopMenu.this.blockEntity;
            if (core == null) {
                return 0;
            }
            // 池恒非负（addPool 只接受正数、consumePool 不让它变负），四段各取 16 位。
            long pool = Math.max(0L, core.getPool());
            if (index == DATA_POOL_LOW) {
                return (int) (pool & 0xFFFFL);
            }
            if (index == DATA_POOL_HIGH) {
                return (int) (pool >>> 16 & 0xFFFFL);
            }
            if (index == DATA_POOL_HIGHER) {
                return (int) (pool >>> 32 & 0xFFFFL);
            }
            if (index == DATA_POOL_TOP) {
                return (int) (pool >>> 48 & 0xFFFFL);
            }
            return 0;
        }

        @Override
        public void set(int index, int value) {
            if (index >= 0 && index < TeshinShopMenu.this.clientData.length) {
                TeshinShopMenu.this.clientData[index] = value;
            }
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    public TeshinShopMenu(int containerId, Inventory playerInventory, FriendlyByteBuf extraData) {
        this(containerId, playerInventory, extraData.readBlockPos());
    }

    public TeshinShopMenu(int containerId, Inventory playerInventory, BlockPos pos) {
        super(LibContent.TESHIN_SHOP.get(), containerId);
        this.pos = pos;
        this.playerInventory = playerInventory;
        this.clientSide = playerInventory.player.level().isClientSide;
        this.clock = new TeshinClock(containerId, clientSide);
        this.modSession = new TeshinModSession(this.weaponContainer, this.installedModsContainer, this.clientSide,
                playerInventory.player);
        // 方块实体在客户端也由 EntityBlock 创建，但那份的 pool 永远是本地 0，
        // 所以真正读池的地方一律先判断 clientSide，绝不直接信它。
        BlockEntity be = playerInventory.player.level().getBlockEntity(pos);
        this.blockEntity = be instanceof WorkbenchCoreBlockEntity core ? core : null;
        // 出售区没有 Slot：物品只能经服务端事务进出（见 ShopSellHandler），
        // 所以玩家背包占菜单槽 0..40（对应 Inventory 0..40），之后再挂第 41 号升级栏位。
        // 默认都放在屏外：购买页不需要它们可见，切到出售页 / 强化页时由 applyTabLayout 摆出来。
        for (int i = 0; i < playerInventory.getContainerSize(); i++) {
            this.addSlot(new Slot(playerInventory, i, -10000, -10000));
        }
        // 升级栏位：菜单第 41 号槽，默认也在屏外，切到强化页时由 applyTabLayout 摆出来。
        // mayPlace 只放「可升级的改装件」：容器取出功能已移除，容器不再进这个栏位，只能出售回池。
        // 改装件不可堆叠（stackTo 1），所以这里不需要再额外限制堆叠数。
        this.addSlot(this.createUpgradeSlot(-10000, -10000));
        // 改装页槽位（42 武器 + 43..52 十格改装位）：默认都在屏外，切到改装页时由客户端 applyTabLayout 摆出来。
        this.addSlot(this.createModWeaponSlot(-10000, -10000));
        for (int i = 0; i < modSlotCount(); i++) {
            this.addSlot(this.createInstalledModSlot(i, -10000, -10000));
        }
        var signature = new StringBuilder().append(weaponEnd);
        for (var page : TeshinPages.nativePages()) {
            var session = new NativeSession(page, slots.size(), this::getCarried, this::setCarried, playerInventory.items,
                    () -> playerInventory.player.containerMenu == this && stillValid(playerInventory.player));
            nativeSessions.add(session);
            signature.append('|').append(page.id()).append('#').append(page.button());
            for (var spec : page.slots()) signature.append(';').append(spec.group()).append('#')
                    .append(spec.index()).append(spec.polarizable() ? '+' : '-');
            for (int i = 0; i <= page.slots().size(); i++) addSlot(session.slot(i, -10000, -10000));
        }
        shape = signature.toString();
        // 所有状态迁移只由容器 listener（服务端）与 finish 驱动；Slot 子类零同步副作用。
        this.weaponContainer.addListener(container -> this.modSession.onWeaponContainerChanged());
        this.installedModsContainer.addListener(container -> this.modSession.onModsContainerChanged());
        this.addDataSlots(this.data);
    }

    /**
     * 造一个升级栏位的 {@link Slot}。
     *
     * <p>1.21.1 的 {@code Slot.x}/{@code Slot.y} 与 1.20.1 一样仍是 final，重排只能重建对象，
     * 所以构造逻辑收在这里，构造器和 {@link #applyTabLayout} 共用一份，避免两处 mayPlace
     * 各写一遍后慢慢漂移。</p>
     */
    private Slot createUpgradeSlot(int x, int y) {
        Slot slot = new Slot(this.upgradeContainer, 0, x, y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                // 只收可升级改装件：容器取出功能已移除，容器不再进强化栏位（只能出售回池）。
                return FusionUpgradeUtil.isDecomposable(stack);
            }
        };
        slot.index = UPGRADE_SLOT;
        return slot;
    }

    /**
     * 造改装页的武器格 {@link Slot}（普通 Slot 子类，零同步副作用）。
     * 只允许放入可改装武器（{@code WeaponModCompatibility.isModifiable}）；重排时必须写回
     * {@code slot.index = MOD_WEAPON_SLOT}（Slot 构造器默认 index=0）。
     */
    private Slot createModWeaponSlot(int x, int y) {
        Slot slot = new Slot(this.weaponContainer, 0, x, y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return com.xlxyvergil.xlvlib.weapon.WeaponModCompatibility.isModifiable(stack);
            }

            @Override
            public boolean mayPickup(Player player) {
                return true;
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        };
        slot.index = MOD_WEAPON_SLOT;
        return slot;
    }

    /**
     * 造第 {@code i} 个已安装改装位 {@link Slot}（普通 Slot 子类，零同步副作用）。
     * 准入全部交给 {@link TeshinModSession#canInstall(int, ItemStack)}；重排时必须写回
     * {@code slot.index = MOD_SLOT_BASE + i}。
     */
    private Slot createInstalledModSlot(int i, int x, int y) {
        Slot slot = new Slot(this.installedModsContainer, i, x, y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return TeshinShopMenu.this.modSession.canInstall(i, stack);
            }

            @Override
            public void set(ItemStack stack) {
                // 原版 PICKUP/SWAP/QUICK_CRAFT/THROW 经 setByPlayer 最终虚派发到这里。
                // 这里只执行原版写入并给本次点击事务记名；不改物品、不写 NBT、不钩子、不回滚（事务边界在 clicked）。
                super.set(stack);
                TeshinShopMenu.this.modSession.onAuthoritativeSlotSet(i);
            }

            @Override
            public boolean mayPickup(Player player) {
                // 打开期间 reload 改变槽组布局后禁止从旧视图取走卡牌（避免复制/错配）；其他槽位与商店功能不受影响
                return TeshinShopMenu.this.modSession.isInteractionAllowed();
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        };
        slot.index = MOD_SLOT_BASE + i;
        return slot;
    }

    public BlockPos getPos() {
        return this.pos;
    }

    /** 服务端持有工作台方块实体；没找到（或客户端）时为 null。 */
    public WorkbenchCoreBlockEntity blockEntity() {
        return this.blockEntity;
    }

    /** 出售区：仅供服务端事务读写；客户端不要调用（客户端持有的是同步副本）。 */
    public List<ItemStack> saleList() {
        return this.saleList;
    }

    /**
     * 升级栏位的容器（1 格）。
     *
     * <p>两侧都直接调：服务端事务从这里取物品，客户端读的是同名容器里被原版槽位同步更新过的那份，
     * 所以界面不需要再单独缓存「栏位里是什么」。</p>
     */
    public SimpleContainer upgradeContainer() {
        return this.upgradeContainer;
    }

    /** 升级栏位里的物品；没有就是空栈（越界不存在这种情况，槽位恒定在 {@link #UPGRADE_SLOT}）。 */
    public ItemStack upgradeStack() {
        return this.upgradeContainer.getItem(0);
    }

    // ── 改装页访问器 ──

    /** 改装页的武器格容器（1 格）。两侧都直接读；服务端事务从这里取绑定武器。 */
    public SimpleContainer modWeaponContainer() {
        return this.weaponContainer;
    }

    /** 武器格里的武器；没有就是空栈。 */
    public ItemStack weaponStack() {
        return this.weaponContainer.getItem(0);
    }

    /** 已安装改装位容器（10 格）：服务端是权威视图实例，客户端是原版槽位同步的镜像。 */
    public SimpleContainer installedModsContainer() {
        return this.installedModsContainer;
    }

    /** 第 {@code i} 个已安装改装位（0..7 普通、8 特殊、9 赋能）里的改装件栈；越界返回空栈。 */
    public ItemStack installedMod(int i) {
        if (i < 0 || i >= modSlotCount()) {
            return ItemStack.EMPTY;
        }
        return this.installedModsContainer.getItem(i);
    }

    /** 改装页状态机（服务端权威；客户端只保留空转镜像）。 */
    public TeshinModSession modSession() {
        return this.modSession;
    }

    /**
     * 改装页布局（面板相对坐标，由客户端按当前面板尺寸算出后下发）。
     *
     * @param weaponX      武器格 X
     * @param weaponY      武器格 Y
     * @param gridX        普通槽组网格左上角 X（槽组偏移的原点）
     * @param gridY        普通槽组网格左上角 Y
     * @param showModSlots 是否显示已注册的全部改装位（改装页且武器格非空）
     */
    public record ModLayout(int weaponX, int weaponY, int gridX, int gridY, boolean showModSlots) {

        /** 非改装页：武器格与全部改装位都在屏外。 */
        public static final ModLayout HIDDEN = new ModLayout(-10000, -10000, -10000, -10000, false);

        /** 第 {@code ordinal} 个改装位（全局序号）的 X（面板相对）：按所属槽组注册的偏移绘制。 */
        public int slotX(int ordinal) {
            WeaponModSlotGroup group = this.showModSlots ? WeaponModSlots.groupOfOrdinal(ordinal) : null;
            return group == null ? -10000 : this.gridX + group.xOf(WeaponModSlots.indexInGroup(ordinal));
        }

        /** 第 {@code ordinal} 个改装位的 Y（面板相对）。 */
        public int slotY(int ordinal) {
            WeaponModSlotGroup group = this.showModSlots ? WeaponModSlots.groupOfOrdinal(ordinal) : null;
            return group == null ? -10000 : this.gridY + group.yOf(WeaponModSlots.indexInGroup(ordinal));
        }
    }

    /**
     * 池内内融核心数量（客户端读同步缓存，服务端读方块实体）。
     *
     * <p>四段各 16 位拼回 64 位。每段都要 {@code & 0xFFFFL}：数据槽以有符号 short 落地，
     * 0x8000..0xFFFF 会以负数到达；最高段最多 0x7FFF，左移 48 位不会污染符号位。</p>
     */
    public long poolCount() {
        long low = this.data.get(DATA_POOL_LOW) & 0xFFFFL;
        long high = this.data.get(DATA_POOL_HIGH) & 0xFFFFL;
        long higher = this.data.get(DATA_POOL_HIGHER) & 0xFFFFL;
        long top = this.data.get(DATA_POOL_TOP) & 0xFFFFL;
        return (top << 48) | (higher << 32) | (high << 16) | low;
    }

    /**
     * 客户端坐标布局：tab 0 = 购买页（背包槽全部移出屏幕），tab 1 = 出售页、tab 2 = 强化页、
     * tab 3 = 改装页（背包槽可见；强化页另外把升级栏位摆到 {@code upgradeX/upgradeY}，
     * 改装页把武器格摆到 {@code modLayout.weaponX/weaponY}，有武器时再把 10 个改装位摆到各自坐标）。
     *
     * <p>1.21.1 的 {@code Slot.x}/{@code Slot.y} 与 1.20.1 一样仍是 <b>final</b> 字段
     * （编译期赋值会报「无法为 final 变量 x 分配值」），所以「重排」的做法是按新坐标重建这批
     * 玩家背包槽并替换进 {@code slots} 列表：新槽指向同一个 {@code Inventory} 的同一格，
     * 服务端那份菜单完全不动（同步与点击都按槽位下标走），因此换掉客户端这几个 Slot 对象
     * 不会造成任何内容错位。</p>
     *
     * <p>升级栏位同样重建，<b>必须</b>把 {@code slot.index} 写回 {@link #UPGRADE_SLOT}：
     * {@code Slot} 构造函数不设 index，漏写的话它会停在 0，点击包会把一次放物品当成点背包第一格。</p>
     *
     * <p>只应在客户端调用：服务端持有同名槽位，坐标在那里没有意义。</p>
     */
    public void applyTabLayout(int tab, int playerGridX, int playerGridY, int hotbarX, int hotbarY,
                               int upgradeX, int upgradeY, ModLayout modLayout) {
        this.applyTabLayout(tab, playerGridX, playerGridY, hotbarX, hotbarY,
                upgradeX, upgradeY, modLayout, null, null);
    }

    /**
     * 带可选自定义槽位坐标的 {@code applyTabLayout} 重载（仅供客户端扩展层改绘制坐标）。
     *
     * <p>{@code modSlotX/modSlotY} 按全局 ordinal 索引；两者均非空且长度覆盖某 ordinal 时，
     * 改装位 {@code i} 用 {@code modSlotX[i] / modSlotY[i]} 作为面板相对坐标，否则回退到
     * {@link ModLayout#slotX(int)} / {@link ModLayout#slotY(int)} 的槽组注册布局。
     * 只在客户端重建 {@link Slot} 对象时生效：服务端槽位下标、菜单数据槽与点击协议完全不变。</p>
     *
     * @param modSlotX 可为 null；长度不足的 ordinal 走默认布局
     * @param modSlotY 可为 null；长度不足的 ordinal 走默认布局
     */
    public void applyTabLayout(int tab, int playerGridX, int playerGridY, int hotbarX, int hotbarY,
                               int upgradeX, int upgradeY, ModLayout modLayout,
                               @Nullable int[] modSlotX, @Nullable int[] modSlotY) {
        // 出售页、强化页与改装页都要看见背包；购买页把它们全部留在屏外
        boolean showInventory = tab == TAB_SELL || tab == TAB_UPGRADE || tab == TAB_MOD
                || TeshinPages.isNativeTab(tab);
        for (int inv = 0; inv < PLAYER_SLOTS; inv++) {
            int x = -10000;
            int y = -10000;
            if (showInventory) {
                if (inv >= 9 && inv < 36) {
                    // 主背包 3 行 × 9
                    int rel = inv - 9;
                    x = playerGridX + (rel % 9) * 18;
                    y = playerGridY + (rel / 9) * 18;
                } else if (inv < 9) {
                    // 快捷栏
                    x = hotbarX + inv * 18;
                    y = hotbarY;
                }
                // Inventory 36..40（护甲 / 副手）永远留在屏外：商店不卖也不收这些
            }
            int menuIndex = PLAYER_START + inv;
            Slot slot = new Slot(this.playerInventory, inv, x, y);
            slot.index = menuIndex;
            this.slots.set(menuIndex, slot);
        }

        // 升级栏位只在强化页摆出来，其它页照样在屏外（仍可同步，只是点不到）
        boolean showUpgrade = tab == TAB_UPGRADE;
        Slot upgrade = this.createUpgradeSlot(showUpgrade ? upgradeX : -10000,
                showUpgrade ? upgradeY : -10000);
        this.slots.set(UPGRADE_SLOT, upgrade);

        // 改装页武器格：只在改装页摆出来；其它页在屏外（仍可同步，只是点不到）
        boolean modTab = tab == TAB_MOD;
        ModLayout layout = modLayout == null ? ModLayout.HIDDEN : modLayout;
        int weaponX = modTab ? layout.weaponX() : -10000;
        int weaponY = modTab ? layout.weaponY() : -10000;
        this.slots.set(MOD_WEAPON_SLOT, this.createModWeaponSlot(weaponX, weaponY));

        for (var session : nativeSessions) {
            boolean visible = tab == session.page.button();
            slots.set(session.base, session.slot(0, visible ? layout.weaponX() : -10000,
                    visible ? layout.weaponY() : -10000));
            for (int i = 0; i < session.page.slots().size(); i++) {
                boolean draw = visible && layout.showModSlots() && modSlotX != null && modSlotY != null
                        && i < modSlotX.length && i < modSlotY.length;
                slots.set(session.base + i + 1, session.slot(i + 1,
                        draw ? modSlotX[i] : -10000, draw ? modSlotY[i] : -10000));
            }
        }
        // 10 个改装位（普通 8 + 特殊 1 + 赋能 1）：改装页且武器格非空时才摆出来；重建的每个 Slot 都写回菜单下标
        boolean showModSlots = modTab && layout.showModSlots();
        for (int i = 0; i < modSlotCount(); i++) {
            int x = showModSlots ? layout.slotX(i) : -10000;
            int y = showModSlots ? layout.slotY(i) : -10000;
            if (showModSlots && modSlotX != null && modSlotY != null
                    && i < modSlotX.length && i < modSlotY.length) {
                x = modSlotX[i];
                y = modSlotY[i];
            }
            this.slots.set(MOD_SLOT_BASE + i, this.createInstalledModSlot(i, x, y));
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        // 保持原实现：商店不做 shift 快捷转移（购买页与出售页都只靠鼠标点击）
        return ItemStack.EMPTY;
    }

    /**
     * 真实点击的事务边界：原版 {@code doClick} 完整结束（光标/槽位/背包全部落定）之后，才让会话提交安装或整体回滚。
     * 绝不在 {@code Slot.set} 回调中途改光标/退还物品。
     */
    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (closed || player != playerInventory.player || !clientSide && (player.containerMenu != this || !stillValid(player))
                || nativeActive() || !visibleSlot(slotId) || clickType == ClickType.SWAP && (button < 0 || button > 8)) return;
        // 已安装改装槽禁止原版 Q 丢弃：THROW 在 super.clicked 里立即生成掉落实体，事务回滚无法撤回，
        // 取消/回滚时会复制物品。两端在入口一并拒绝（不改槽位、不生成实体）；光标非空时的 THROW 与原版一致。
        ItemStack carried = this.getCarried();
        if (clickType == ClickType.THROW && (carried == null || carried.isEmpty())
                && slotId >= MOD_SLOT_BASE
                && slotId < MOD_SLOT_BASE + this.installedModsContainer.getContainerSize()) {
            return;
        }
        if (this.clientSide) {
            super.clicked(slotId, button, clickType, player);
            return;
        }
        boolean outer = this.modSession.beginClick(player, this);
        try {
            super.clicked(slotId, button, clickType, player);
        } catch (RuntimeException | Error failure) {
            this.modSession.abortClick(outer);
            throw failure;
        }
        this.modSession.endClick(outer);
        observeWeapon();
    }
    private boolean visibleSlot(int id) {
        if (id < 0) return id == -999 || id == -1;
        if (id < 36) return !buyTabActive();
        if (id == UPGRADE_SLOT) return activeTab() == TAB_UPGRADE;
        return id >= MOD_WEAPON_SLOT && id < weaponEnd && activeTab() == TAB_MOD;
    }
    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return !nativeActive() && visibleSlot(slot.index) && super.canTakeItemForPickAll(stack, slot);
    }
    @Override public boolean canDragTo(Slot slot) {
        return !nativeActive() && visibleSlot(slot.index) && super.canDragTo(slot);
    }

    // Vanilla's button handler checks containerId before dispatch. Never accept a client-supplied position.
    @Override public boolean clickMenuButton(Player player, int button) {
        return player instanceof net.minecraft.server.level.ServerPlayer server && player == playerInventory.player
                && player.containerMenu == this && stillValid(player) && blockEntity != null
                && pos.equals(blockEntity.getBlockPos()) && TeshinPages.open(server, blockEntity, button);
    }

    /** 服务端按原版规则归还：死亡或断线时掉落，避免写入已保存的离线背包。 */
    @Override
    public void removed(Player player) {
        if (closed) return;
        closed = true;
        if (!player.level().isClientSide) {
            // 先写回武器并解绑；已安装件只是视图，不能再单独归还。
            List<ItemStack> returns = new ArrayList<>();
            this.modSession.finishInto(returns);
            for (var session : nativeSessions) session.finishInto(returns);
            returns.addAll(this.saleList);
            this.saleList.clear();
            this.clearContainer(player, new SimpleContainer(returns.toArray(ItemStack[]::new)));
            this.clearContainer(player, this.upgradeContainer);
        }
        super.removed(player);
    }

    @Override
    public boolean stillValid(Player player) {
        if (closed || player != playerInventory.player || clock.exhausted()) return false;
        if (player instanceof ServerPlayer server) {
            if (!TeshinPages.valid(server, blockEntity) || !pos.equals(blockEntity.getBlockPos())) return false;
            for (var session : nativeSessions) if (!session.current()) return false;
            return true;
        }
        return player.distanceToSqr(Vec3.atCenterOf(this.pos)) <= MAX_DISTANCE_SQR
                && player.level().getBlockState(this.pos).is(LibContent.TESHIN_WORKBENCH.get());
    }
}
