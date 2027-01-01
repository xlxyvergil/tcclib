package com.xlxyvergil.xlvlib.workbench.menu;

import com.mojang.logging.LogUtils;
import com.xlxyvergil.xlvlib.riven.RivenData;
import com.xlxyvergil.xlvlib.riven.RivenItem;
import com.xlxyvergil.xlvlib.util.ItemNbtHelper;
import com.xlxyvergil.xlvlib.weapon.WeaponModCompatibility;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.xlvlib.weapon.WeaponModSlots;
import com.xlxyvergil.xlvlib.weapon.WeaponMods;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModInstallContext;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModInstallRules;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModInstallSuccessHooks;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModPanelModules;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModProfile;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModSlotChangeContext;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModSlotChangeHooks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 泰辛工作台「改装」页的状态机（服务端权威；客户端仅镜像）。
 *
 * <p><b>安装事务（0.4.0 安全重做）：</b>玩家对菜单的一次真实点击是一个原子事务。
 * {@code TeshinShopMenu.clicked(...)} 在原版 {@code AbstractContainerMenu.clicked/doClick} 之前调用
 * {@link #beginClick(Player, AbstractContainerMenu)} 捕获完整前置状态（已安装视图、光标、玩家背包），
 * 在原版点击（PICKUP / SWAP / THROW / QUICK_CRAFT / QUICK_MOVE 等）全部返回之后才调用 {@link #endClick(boolean)} 提交。
 * <ul>
 *   <li><b>唯一安装事件来源：</b>点击事务进行期间，服务端权威 {@code TeshinShopMenu} 已安装槽的 {@code Slot.set(ItemStack)}
 *       （原版 {@code setByPlayer} 最终虚派发到这里）把 ordinal 记入本次事务；提交时该槽在点击前快照与点击后状态之间
 *       确有内容变化且非空，才视为一次安装/替换。{@code mayPlace/canInstall} 试探、加载既有视图、外部刷新、NBT 差异本身
 *       都不产生安装事件。</li>
 *   <li><b>提交：</b>所有新安装槽先同步触发 {@link WeaponModInstallSuccessHooks#fire}（可原地写入安装者快照 NBT）；
 *       全部成功后再经 {@link #writeVerified} 写入武器 NBT 并回读逐槽校验。成功才更新已同步基线。</li>
 *   <li><b>回滚：</b>任何钩子返回 false/抛异常、写回被拒或回读不一致，都在点击事务边界之后把已安装容器、光标、
 *       玩家背包精确恢复为点击前快照，并恢复武器旧 NBT；不在 {@code Slot.set} 回调中改物品、不领取/退还/复制任何物品。
 *       光标与背包由原版点击流程自行放置（例如替换时旧卡进入光标/快捷栏），回滚只是把整笔点击还原。</li>
 *   <li><b>正常 NBT 同步：</b>非点击期间的容器内容变化（包括同一 ItemStack 引用被原地改 NBT 后重新 {@code setItem}）
 *       不触发安装钩子，只做普通写回并回读校验；写回失败则恢复为上次已同步视图，不退还物品。</li>
 * </ul>
 *
 * <p>布局快照与打开期间 /reload：会话构造时固定 {@code containerSlots} 与 {@link ModSlotLayoutSnapshot}；
 * 一旦当前注册表偏离快照即永久 {@link #isStale() stale}：清空旧视图但不退还（仍在武器 NBT），
 * 不写 NBT、不触发钩子，{@link #isInteractionAllowed()} 拒绝取走/放入。</p>
 */
public final class TeshinModSession {

    private static final Logger LOGGER = LogUtils.getLogger();
    /** 玩家主背包 + 快捷栏（Inventory 0..35）的格数；不含盔甲/副手。 */
    private static final int PLAYER_STORAGE_SLOTS = 36;

    private final SimpleContainer weaponContainer;
    private final SimpleContainer modsContainer;
    private final boolean clientSide;
    /** 打开时固定的改装容器格数（= 快照槽位数）；之后绝不随全局注册表变化。 */
    private final int containerSlots;
    /** 打开时槽组布局快照（ordinal → group id + index）。 */
    private final ModSlotLayoutSnapshot layout;

    @Nullable
    private ItemStack boundWeapon;

    /** 当前工作台所属玩家（客户端镜像也有本地玩家）。 */
    @Nullable
    private final Player viewer;

    private boolean applying;
    /** 上一次已加载/已成功写回的容器视图内容副本（NBT 同步基线）。 */
    @Nullable
    private ItemStack[] lastSyncedView;
    /** 打开期间检测到数据包槽组布局变化：永久只读、不写 NBT、不退还视图物品（仍在武器 NBT）。 */
    private boolean stale;

    // ── 点击事务状态 ──
    /** 嵌套 clicked 深度；只有最外层负责快照与提交。 */
    private int clickDepth;
    /** 当前最外层点击事务是否处于活动状态（stale/客户端为 false）。 */
    private boolean clickActive;
    /** 回滚期间抑制容器 listener。 */
    private boolean clickSuppress;
    @Nullable
    private AbstractContainerMenu clickMenu;
    @Nullable
    private Player clickPlayer;
    @Nullable
    private ItemStack[] clickBeforeInstalled;
    private ItemStack clickBeforeCarried = ItemStack.EMPTY;
    @Nullable
    private ItemStack[] clickBeforeInventory;
    /** 本次点击事务期间真正经过服务端已安装槽 Slot.set 的 ordinal。 */
    private boolean[] clickAuthoritative = new boolean[0];

    public TeshinModSession(SimpleContainer weaponContainer, SimpleContainer modsContainer, boolean clientSide) {
        this(weaponContainer, modsContainer, clientSide, null);
    }

    public TeshinModSession(SimpleContainer weaponContainer, SimpleContainer modsContainer, boolean clientSide,
                            @Nullable Player viewer) {
        this.weaponContainer = weaponContainer;
        this.modsContainer = modsContainer;
        this.clientSide = clientSide;
        this.viewer = viewer;
        this.containerSlots = modsContainer.getContainerSize();
        this.layout = ModSlotLayoutSnapshot.capture();
    }

    /** 打开期间槽组布局是否已变化并导致本会话失效（诊断/测试用）。 */
    public boolean isStale() {
        return this.stale;
    }

    /** 是否允许通过本次会话的改装槽位交互：stale 或当前注册表已偏离快照时一律拒绝。 */
    public boolean isInteractionAllowed() {
        return !this.stale && this.layout.isCurrent();
    }

    /** 检测布局变化；一旦偏离快照则永久 stale 并清空旧视图（不退还、不写 NBT）。 */
    private void refreshStaleState() {
        if (!this.stale && (!this.layout.isCurrent() || WeaponMods.slotCount() != this.containerSlots)) {
            this.stale = true;
            this.clearModsView();
        }
    }

    // ------------------------------------------------------------------ 点击事务边界

    /**
     * 由 {@code TeshinShopMenu.clicked(...)} 在原版点击逻辑之前调用。仅最外层返回 true。
     * 这里捕获点击前快照；不修改任何物品。
     */
    public boolean beginClick(Player clicker, AbstractContainerMenu menu) {
        if (this.clientSide) {
            return false;
        }
        if (this.clickDepth++ > 0) {
            return false;
        }
        this.clickActive = false;
        this.clickSuppress = false;
        this.refreshStaleState();
        if (this.stale || clicker == null || menu == null) {
            return true;
        }
        this.clickActive = true;
        this.clickPlayer = clicker;
        this.clickMenu = menu;
        this.clickBeforeInstalled = this.snapshotViewCopies();
        ItemStack carried = menu.getCarried();
        this.clickBeforeCarried = copyOrEmpty(carried);
        Inventory inventory = clicker.getInventory();
        int invSize = inventory.getContainerSize();
        this.clickBeforeInventory = new ItemStack[invSize];
        for (int i = 0; i < invSize; i++) {
            this.clickBeforeInventory[i] = copyOrEmpty(inventory.getItem(i));
        }
        if (this.clickAuthoritative.length != this.containerSlots) {
            this.clickAuthoritative = new boolean[this.containerSlots];
        } else {
            Arrays.fill(this.clickAuthoritative, false);
        }
        return true;
    }

    /**
     * 由 {@code TeshinShopMenu.clicked(...)} 在原版点击逻辑正常返回之后调用：提交（或必要时回滚）整笔点击事务。
     */
    public void endClick(boolean outer) {
        if (this.clientSide) {
            return;
        }
        if (this.clickDepth > 0) {
            this.clickDepth--;
        }
        if (!outer) {
            return;
        }
        try {
            if (this.clickActive) {
                this.commitClick();
            }
        } finally {
            this.resetClickState();
        }
    }

    /** 原版点击逻辑抛出异常时由菜单调用：恢复点击前快照后把异常原样抛出。 */
    public void abortClick(boolean outer) {
        if (this.clientSide) {
            return;
        }
        if (this.clickDepth > 0) {
            this.clickDepth--;
        }
        if (!outer) {
            return;
        }
        try {
            if (this.clickActive) {
                this.restoreClickSnapshot();
            }
        } finally {
            this.resetClickState();
        }
    }

    private void resetClickState() {
        this.clickActive = false;
        this.clickSuppress = false;
        this.clickMenu = null;
        this.clickPlayer = null;
        this.clickBeforeInstalled = null;
        this.clickBeforeCarried = ItemStack.EMPTY;
        this.clickBeforeInventory = null;
        if (this.clickAuthoritative.length > 0) {
            Arrays.fill(this.clickAuthoritative, false);
        }
    }

    /** 服务端已安装槽 {@code Slot.set(ItemStack)} 实际执行后调用（原版 setByPlayer/移除最终都到这里）；仅点击事务内记名。 */
    public void onAuthoritativeSlotSet(int ordinal) {
        if (!this.clientSide && this.clickActive && !this.clickSuppress
                && ordinal >= 0 && ordinal < this.containerSlots) {
            this.clickAuthoritative[ordinal] = true;
        }
    }

    /** 点击回到菜单后的提交：识别真实安装 → 同步钩子 → 校验写回；任一失败在事务边界整体回滚。 */
    private void commitClick() {
        try {
            this.refreshStaleState();
            if (this.stale) {
                // 布局已变：refreshStaleState 已清空旧视图（不退还、不写 NBT）；本次点击对改装槽的交互均被 mayPlace/mayPickup 拒绝。
                return;
            }
            ItemStack[] before = this.clickBeforeInstalled;
            if (before == null) {
                return;
            }
            ItemStack weapon = this.boundWeapon;
            if (weapon == null || this.weaponContainer.getItem(0) != weapon) {
                // 没有绑定武器时已安装槽不可能接受安装（canInstall 要求可改装武器）；不写 NBT、不触发钩子。
                return;
            }
            if (!this.notifySlotChanges(before)) {
                this.restoreClickSnapshot();
                return;
            }
            List<Integer> installs = new ArrayList<>();
            boolean needsPersist = false;
            for (int i = 0; i < this.containerSlots; i++) {
                ItemStack now = this.modsContainer.getItem(i);
                ItemStack prev = i < before.length ? before[i] : ItemStack.EMPTY;
                ItemStack baseline = this.lastSyncedView != null && i < this.lastSyncedView.length
                        ? this.lastSyncedView[i] : ItemStack.EMPTY;
                boolean changedByClick = !sameContent(prev, now);
                if (changedByClick && i < this.clickAuthoritative.length && this.clickAuthoritative[i]
                        && !now.isEmpty()) {
                    installs.add(i);
                }
                if (!sameContent(baseline, now)) {
                    needsPersist = true;
                }
            }
            if (installs.isEmpty() && !needsPersist) {
                return;
            }
            if (!installs.isEmpty()) {
                Player installer = this.clickPlayer != null ? this.clickPlayer : this.viewer;
                for (int ordinal : installs) {
                    ItemStack installed = this.modsContainer.getItem(ordinal);
                    if (installed.isEmpty() || !WeaponModInstallSuccessHooks.fire(installer, ordinal, installed)) {
                        this.restoreClickSnapshot();
                        return;
                    }
                }
            }
            if (!this.writeVerified(weapon)) {
                this.restoreClickSnapshot();
                return;
            }
            this.resyncBaseline();
        } catch (RuntimeException failure) {
            LOGGER.error("xlvlib: 改装安装提交异常，已回滚本次点击", failure);
            this.restoreClickSnapshot();
        }
    }

    /** 恢复到点击前快照（容器、光标、玩家背包）；不伪造物品、不调用钩子、不改同步基线。 */
    private void restoreClickSnapshot() {
        ItemStack[] before = this.clickBeforeInstalled;
        ItemStack[] beforeInventory = this.clickBeforeInventory;
        ItemStack beforeCarried = this.clickBeforeCarried;
        boolean prevApplying = this.applying;
        boolean prevSuppress = this.clickSuppress;
        this.applying = true;
        this.clickSuppress = true;
        try {
            if (before != null) {
                for (int i = 0; i < this.containerSlots; i++) {
                    this.modsContainer.setItem(i, i < before.length ? copyOrEmpty(before[i]) : ItemStack.EMPTY);
                }
            }
            if (beforeInventory != null && this.clickPlayer != null) {
                Inventory inventory = this.clickPlayer.getInventory();
                for (int i = 0; i < beforeInventory.length && i < inventory.getContainerSize(); i++) {
                    inventory.setItem(i, copyOrEmpty(beforeInventory[i]));
                }
            }
        } finally {
            this.applying = prevApplying;
            this.clickSuppress = prevSuppress;
        }
        if (this.clickMenu != null) {
            this.clickMenu.setCarried(copyOrEmpty(beforeCarried));
        }
    }

    /**
     * 对本次点击中被取下/替换的已安装槽（点击前非空、经过权威 Slot.set 且内容改变）同步派发槽位变动事件。
     * 监听器可在事件内调用 {@link #uninstallInstalled(int, Player)} 联动卸载其它槽位；返回 false 时整笔点击回滚。
     */
    private boolean notifySlotChanges(ItemStack[] before) {
        Player actor = this.clickPlayer != null ? this.clickPlayer : this.viewer;
        for (int ordinal = 0; ordinal < this.containerSlots; ordinal++) {
            ItemStack previous = ordinal < before.length ? before[ordinal] : ItemStack.EMPTY;
            if (previous.isEmpty() || ordinal >= this.clickAuthoritative.length || !this.clickAuthoritative[ordinal]) {
                continue;
            }
            ItemStack current = this.modsContainer.getItem(ordinal);
            if (sameContent(previous, current)) {
                continue;
            }
            WeaponModSlotChangeContext context = new WeaponModSlotChangeContext(
                    actor, ordinal, copyOrEmpty(previous), copyOrEmpty(current), this);
            if (!WeaponModSlotChangeHooks.fire(context)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 卸载指定已安装槽，把原物返还到玩家主背包/快捷栏（0..35）的第一个空格。
     * 点击事务内调用时只修改会话视图，由本次点击统一写回并校验；事务外调用走普通写回校验（失败恢复视图，不返还物品）。
     *
     * @return true 表示该槽现在为空且原物已返还（槽位本来为空也返回 true）；ordinal 无效、玩家为空、无空格或写回失败返回 false
     */
    public boolean uninstallInstalled(int ordinal, @Nullable Player player) {
        if (this.clientSide || player == null || ordinal < 0 || ordinal >= this.containerSlots) {
            return false;
        }
        ItemStack stack = this.modsContainer.getItem(ordinal);
        if (stack.isEmpty()) {
            return true;
        }
        Inventory inventory = player.getInventory();
        int storageSlots = Math.min(PLAYER_STORAGE_SLOTS, inventory.getContainerSize());
        int freeSlot = -1;
        for (int i = 0; i < storageSlots; i++) {
            if (inventory.getItem(i).isEmpty()) {
                freeSlot = i;
                break;
            }
        }
        if (freeSlot < 0) {
            return false;
        }
        ItemStack removed = this.removeInstalled(ordinal);
        if (removed == null) {
            return false;
        }
        inventory.setItem(freeSlot, removed);
        return true;
    }

    /**
     * 卸载指定已安装槽并把原物还给玩家：优先放进主背包/快捷栏（0..35，可并入已有同类堆或空格），
     * 背包放不下时掉落在玩家身边（绝不静默销毁）。点击事务内调用时只修改会话视图，由本次点击统一写回并校验；
     * 事务外调用走普通写回校验（失败恢复视图，不返还物品）。
     *
     * @return true 表示该槽现在为空且原物已归还（槽位本来为空也返回 true）；ordinal 无效、玩家为空或写回失败返回 false
     */
    public boolean uninstallInstalledOrDrop(int ordinal, @Nullable Player player) {
        if (this.clientSide || player == null || ordinal < 0 || ordinal >= this.containerSlots) {
            return false;
        }
        if (this.modsContainer.getItem(ordinal).isEmpty()) {
            return true;
        }
        ItemStack removed = this.removeInstalled(ordinal);
        if (removed == null) {
            return false;
        }
        if (!player.getInventory().add(removed)) {
            player.drop(removed, false);
        }
        return true;
    }

    /**
     * 从会话视图移除指定已安装槽并返回其副本；事务外写回校验失败时视图保持原样并返回 null。
     */
    @Nullable
    private ItemStack removeInstalled(int ordinal) {
        ItemStack stack = this.modsContainer.getItem(ordinal);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack removed = stack.copy();
        if (this.clickActive) {
            boolean prevApplying = this.applying;
            boolean prevSuppress = this.clickSuppress;
            this.applying = true;
            this.clickSuppress = true;
            try {
                this.modsContainer.setItem(ordinal, ItemStack.EMPTY);
            } finally {
                this.applying = prevApplying;
                this.clickSuppress = prevSuppress;
            }
        } else {
            // 事务外：listener 会立即写回并校验；失败时视图恢复为旧内容，不能再返还物品。
            this.modsContainer.setItem(ordinal, ItemStack.EMPTY);
            if (!this.modsContainer.getItem(ordinal).isEmpty()) {
                return null;
            }
        }
        return removed;
    }

    /** 点击前玩家主背包 + 快捷栏（0..35）的空格数；不在点击事务中返回 0。 */
    public int emptyStorageSlotsBeforeClick() {
        if (this.clickBeforeInventory == null) {
            return 0;
        }
        int storageSlots = Math.min(PLAYER_STORAGE_SLOTS, this.clickBeforeInventory.length);
        int empty = 0;
        for (int i = 0; i < storageSlots; i++) {
            ItemStack stack = this.clickBeforeInventory[i];
            if (stack == null || stack.isEmpty()) {
                empty++;
            }
        }
        return empty;
    }

    // ------------------------------------------------------------------ 容器监听

    /** 武器格 listener：绑定/替换/取走武器时迁移状态。 */
    public void onWeaponContainerChanged() {
        if (this.clientSide || this.applying) {
            return;
        }
        this.refreshStaleState();
        if (this.stale) {
            // 只读失效态：不写 NBT、不加载旧视图；仍跟踪武器引用以便关界面时原样归还
            ItemStack cur = this.weaponContainer.getItem(0);
            this.clearModsView();
            this.lastSyncedView = null;
            this.boundWeapon = cur.isEmpty() ? null : cur;
            return;
        }
        ItemStack cur = this.weaponContainer.getItem(0);
        boolean validWeapon = !cur.isEmpty() && WeaponModCompatibility.isModifiable(cur);

        if (!validWeapon) {
            if (this.boundWeapon != null) {
                this.writeVerified(this.boundWeapon);
                this.boundWeapon = null;
            }
            this.clearModsView();
            this.lastSyncedView = null;
            return;
        }
        if (this.boundWeapon != null && cur == this.boundWeapon) {
            return;
        }
        if (this.boundWeapon != null) {
            this.writeVerified(this.boundWeapon);
            this.boundWeapon = null;
        }
        this.clearModsView();
        this.lastSyncedView = null;
        this.boundWeapon = cur;
        if (!WeaponMods.isWritable(cur)) {
            return;
        }
        WeaponMods.ReadView readView = WeaponMods.read(cur);
        if (!readView.writable()) {
            // 含当前无法解析/不兼容的受管原始条目（未知变体定义、profile.slotGroups 变更等）：只读，不加载、不写回
            return;
        }
        ItemStack[] loaded = readView.slots();
        boolean prev = this.applying;
        this.applying = true;
        try {
            for (int i = 0; i < loaded.length && i < this.containerSlots; i++) {
                if (!loaded[i].isEmpty()) {
                    this.modsContainer.setItem(i, loaded[i]);
                }
            }
        } finally {
            this.applying = prev;
        }
        // 清洗落盘（去重/去非法/去未知条目）；全空则移除键；幂等。未受管原始条目由 WeaponMods.write 原样保留。
        this.writeVerified(cur);
        this.resyncBaseline();
    }

    /**
     * 改装位 listener：点击事务内只做延迟提交；事务外是普通 NBT 同步（不触发安装钩子、不退还物品）。
     */
    public void onModsContainerChanged() {
        if (this.clientSide || this.applying || this.clickSuppress) {
            return;
        }
        this.refreshStaleState();
        if (this.stale) {
            return;
        }
        if (this.clickActive) {
            return; // 由点击事务边界统一提交/回滚
        }
        ItemStack weapon = this.boundWeapon;
        if (weapon == null || this.weaponContainer.getItem(0) != weapon) {
            this.resyncBaseline();
            return;
        }
        if (!this.hasUnpersistedViewChange()) {
            return;
        }
        if (this.writeVerified(weapon)) {
            this.resyncBaseline();
        } else {
            // 非点击来源的内容变化写回失败：视图恢复为上次已同步内容，NBT 保持旧值；不退还、不复制物品。
            this.restoreViewFromBaseline();
        }
    }

    private boolean hasUnpersistedViewChange() {
        for (int i = 0; i < this.containerSlots; i++) {
            ItemStack now = this.modsContainer.getItem(i);
            ItemStack baseline = this.lastSyncedView != null && i < this.lastSyncedView.length
                    ? this.lastSyncedView[i] : ItemStack.EMPTY;
            if (!sameContent(baseline, now)) {
                return true;
            }
        }
        return false;
    }

    /** 事务外写回失败：按基线副本恢复容器（applying 抑制 listener），不触碰玩家物品。 */
    private void restoreViewFromBaseline() {
        boolean prev = this.applying;
        this.applying = true;
        try {
            for (int i = 0; i < this.containerSlots; i++) {
                ItemStack baseline = this.lastSyncedView != null && i < this.lastSyncedView.length
                        ? this.lastSyncedView[i] : ItemStack.EMPTY;
                this.modsContainer.setItem(i, copyOrEmpty(baseline));
            }
        } finally {
            this.applying = prev;
        }
    }

    private void resyncBaseline() {
        this.lastSyncedView = this.snapshotViewCopies();
    }

    // ------------------------------------------------------------------ 安装准入（只读试探，不产生事件）

    /**
     * 安装准入（{@code Slot.mayPlace} → 这里；服务端每次真实执行）。
     * 布局已变化（含已 stale）一律拒绝；目标槽组/组内 index 取自打开时快照；其余条件与原口径一致。
     */
    public boolean canInstall(int ordinal, ItemStack stack) {
        this.refreshStaleState();
        if (this.stale || !this.layout.isCurrent()) {
            return false;
        }
        if (WeaponMods.slotCount() != this.containerSlots) {
            return false;
        }
        if (ordinal < 0 || ordinal >= this.containerSlots) {
            return false;
        }
        ResourceLocation groupId = this.layout.groupAt(ordinal);
        int groupIndex = this.layout.indexAt(ordinal);
        if (groupId == null || groupIndex < 0) {
            return false;
        }
        WeaponModSlotGroup group = WeaponModSlots.get(groupId);
        if (group == null || groupIndex >= group.count()) {
            return false;
        }
        ItemStack weapon = this.weaponContainer.getItem(0);
        if (weapon.isEmpty() || !WeaponModCompatibility.isModifiable(weapon)) {
            return false;
        }
        if (!WeaponMods.isWritable(weapon) || !WeaponMods.read(weapon).writable()) {
            return false;
        }
        if (stack == null || stack.isEmpty() || stack.getCount() != 1) {
            return false;
        }
        if (!(stack.getItem() instanceof WeaponModItem item)) {
            return false;
        }
        if (!item.canBeInstalledBy(stack, this.viewer)) {
            return false;
        }
        WeaponModProfile profile = item.profileOf(stack);
        if (profile == null) {
            return false;
        }
        if (!item.supportsSlot(profile, groupId, groupIndex)) {
            return false;
        }
        if (stack.getItem() instanceof RivenItem && RivenData.from(stack) == null) {
            return false;
        }
        if (!WeaponModCompatibility.canInstallOn(weapon, stack)) {
            return false;
        }
        for (int j = 0; j < this.containerSlots; j++) {
            if (j == ordinal) {
                continue;
            }
            ItemStack other = this.modsContainer.getItem(j);
            if (com.xlxyvergil.xlvlib.weapon.api.WeaponModHosts.conflicts(other, stack)) {
                return false;
            }
        }
        List<ItemStack> currentSlots = new ArrayList<>(this.containerSlots);
        for (int j = 0; j < this.containerSlots; j++) {
            currentSlots.add(this.modsContainer.getItem(j));
        }
        WeaponModInstallContext context = new WeaponModInstallContext(
                weapon, ordinal, groupId, groupIndex,
                stack, currentSlots, this.viewer);
        if (!WeaponModPanelModules.canInstall(context)) {
            return false;
        }
        return WeaponModInstallRules.canInstall(context);
    }

    /** 保留直接结束会话的调用入口；菜单关闭时使用 finishInto 统一清空。 */
    public void finish(Player player) {
        List<ItemStack> returns = new ArrayList<>();
        this.finishInto(returns);
        for (ItemStack stack : returns) {
            if (!player.isAlive() || player instanceof net.minecraft.server.level.ServerPlayer server && server.hasDisconnected()) {
                player.drop(stack, false);
            } else {
                player.getInventory().placeItemBackInInventory(stack);
            }
        }
    }

    /** 写回并解除绑定，只移交武器或无武器时的孤立改装件。 */
    void finishInto(List<ItemStack> returns) {
        if (this.clientSide) {
            return;
        }
        this.refreshStaleState();
        boolean canWrite = !this.stale && this.layout.isCurrent() && WeaponMods.slotCount() == this.containerSlots;
        boolean prev = this.applying;
        this.applying = true;
        try {
            List<ItemStack> orphans = new ArrayList<>();
            if (this.boundWeapon != null) {
                if (canWrite) {
                    // 保留原始未受管条目；如武器只读（含未解析受管条目）内部拒绝，不丢数据
                    this.writeVerified(this.boundWeapon);
                }
                // stale：不写 NBT；旧视图物品仍在武器 NBT 中，仅清空视图不退还，避免复制
            } else {
                for (int i = 0; i < this.containerSlots; i++) {
                    ItemStack s = this.modsContainer.getItem(i);
                    if (!s.isEmpty()) {
                        orphans.add(s);
                    }
                }
            }
            this.clearModsViewRaw();
            this.lastSyncedView = null;
            this.boundWeapon = null;
            ItemStack weapon = this.weaponContainer.getItem(0);
            if (!weapon.isEmpty()) {
                this.weaponContainer.setItem(0, ItemStack.EMPTY);
                returns.add(weapon);
            } else {
                returns.addAll(orphans);
            }
        } finally {
            this.applying = prev;
        }
    }

    // ------------------------------------------------------------------ 内部

    /** 固定容器格数（诊断/测试用）。 */
    int containerSlots() {
        return this.containerSlots;
    }

    /** 打开时布局快照（诊断/测试用）。 */
    ModSlotLayoutSnapshot layoutSnapshot() {
        return this.layout;
    }

    /**
     * 唯一写入口：stale 或布局变化时绝不写；先备份武器自定义 NBT，写后回读逐槽核对，任何不一致都恢复旧 NBT 并返回 false。
     */
    private boolean writeVerified(ItemStack weapon) {
        if (this.stale || !this.layout.isCurrent() || WeaponMods.slotCount() != this.containerSlots) {
            return false;
        }
        if (weapon == null || weapon.isEmpty()) {
            return false;
        }
        ItemStack[] arr = new ItemStack[this.containerSlots];
        for (int i = 0; i < this.containerSlots; i++) {
            arr[i] = this.modsContainer.getItem(i);
        }
        CompoundTag backup = ItemNbtHelper.getTag(weapon);
        boolean written = WeaponMods.writeChecked(weapon, arr);
        if (!written) {
            ItemNbtHelper.setTag(weapon, backup);
            return false;
        }
        WeaponMods.ReadView readBack = WeaponMods.read(weapon);
        boolean consistent = readBack.writable();
        ItemStack[] persisted = readBack.slots();
        if (consistent) {
            for (int i = 0; i < this.containerSlots; i++) {
                if (!sameContent(arr[i], persisted[i])) {
                    consistent = false;
                    break;
                }
            }
        }
        if (!consistent) {
            ItemNbtHelper.setTag(weapon, backup);
            return false;
        }
        return true;
    }

    /** 只清容器（applying 内），不退还、不写 NBT。 */
    private void clearModsView() {
        boolean prev = this.applying;
        this.applying = true;
        try {
            this.clearModsViewRaw();
        } finally {
            this.applying = prev;
        }
    }

    private void clearModsViewRaw() {
        for (int i = 0; i < this.containerSlots; i++) {
            if (!this.modsContainer.getItem(i).isEmpty()) {
                this.modsContainer.setItem(i, ItemStack.EMPTY);
            }
        }
    }

    private ItemStack[] snapshotViewCopies() {
        ItemStack[] copy = new ItemStack[this.containerSlots];
        for (int i = 0; i < this.containerSlots; i++) {
            copy[i] = copyOrEmpty(this.modsContainer.getItem(i));
        }
        return copy;
    }

    private static ItemStack copyOrEmpty(@Nullable ItemStack stack) {
        return stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
    }

    /** 内容相等：空/非空、数量、物品与全部 NBT/组件（用于检出同引用原地 NBT 修改，不用于推断安装事件）。 */
    private static boolean sameContent(@Nullable ItemStack a, @Nullable ItemStack b) {
        boolean aEmpty = a == null || a.isEmpty();
        boolean bEmpty = b == null || b.isEmpty();
        if (aEmpty || bEmpty) {
            return aEmpty && bEmpty;
        }
        return a.getCount() == b.getCount() && ItemStack.matches(a, b);
    }

    /** 当前绑定武器引用（仅供测试/自查）。 */
    @Nullable
    ItemStack boundWeapon() {
        return this.boundWeapon;
    }

    /** 当前视图快照（仅供测试/自查；按固定容器格数）。 */
    ItemStack[] viewSnapshot() {
        ItemStack[] arr = new ItemStack[this.containerSlots];
        for (int i = 0; i < this.containerSlots; i++) {
            arr[i] = this.modsContainer.getItem(i);
        }
        return arr;
    }

    /** 重入护栏当前值（仅供测试/自查）。 */
    boolean isApplying() {
        return this.applying;
    }
}
