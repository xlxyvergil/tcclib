package com.xlxyvergil.tcclib.workbench.menu;

import com.xlxyvergil.tcclib.riven.RivenData;
import com.xlxyvergil.tcclib.riven.RivenItem;
import com.xlxyvergil.tcclib.weapon.WeaponModCompatibility;
import com.xlxyvergil.tcclib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.tcclib.weapon.WeaponModSlots;
import com.xlxyvergil.tcclib.weapon.WeaponMods;
import com.xlxyvergil.tcclib.weapon.api.WeaponModInstallContext;
import com.xlxyvergil.tcclib.weapon.api.WeaponModInstallRules;
import com.xlxyvergil.tcclib.weapon.api.WeaponModItem;
import com.xlxyvergil.tcclib.weapon.api.WeaponModPanelModules;
import com.xlxyvergil.tcclib.weapon.api.WeaponModProfile;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 泰辛工作台「改装」页的状态机（服务端权威；客户端仅镜像）。
 *
 * <p>动态槽位：{@code modsContainer} 的格数 = {@link WeaponModSlots#totalSlots()}（按已注册槽组展开的
 * 全局序号）。会话不写死任何槽组，统一容器 + listener + applying + 原地写回 + finish 不变量：</p>
 * <ul>
 *   <li><b>唯一写入口</b> {@link #write(ItemStack, SimpleContainer)}：原地改绑定武器根 tag 的
 *       {@code tcclib_mods}（{@link WeaponMods#write}），绝不 {@code copy()} 替换武器栈。</li>
 *   <li><b>唯一读入口</b>：只在「新武器绑定」时调用 {@link WeaponMods#read(ItemStack)}（结构清洗）。</li>
 *   <li><b>重入护栏</b> {@link #applying}：会话自身发起的容器写在 {@code applying=true} 下进行。</li>
 * </ul>
 *
 * <p>不变量：I1 武器在格时改装位容器是已安装件的权威视图、NBT 是即时同步副本；
 * I2 boundWeapon 非空时恒等于武器格栈；I3 无绑定时视图必空；
 * I4 已安装件只在武器 NBT 里，取出时 listener 立即从 NBT 删除；
 * I5 武器离开武器格/关界面时 NBT 一定最新；I6 客户端不参与落盘；I7 未知/损坏版本只读。</p>
 */
public final class TeshinModSession {

    private final SimpleContainer weaponContainer;
    private final SimpleContainer modsContainer;
    private final boolean clientSide;

    @Nullable
    private ItemStack boundWeapon;

    /** 当前工作台所属玩家（客户端镜像也有本地玩家）；用于可绑定改装件的安装归属校验。 */
    @Nullable
    private final Player viewer;

    private boolean applying;

    public TeshinModSession(SimpleContainer weaponContainer, SimpleContainer modsContainer, boolean clientSide) {
        this(weaponContainer, modsContainer, clientSide, null);
    }

    public TeshinModSession(SimpleContainer weaponContainer, SimpleContainer modsContainer, boolean clientSide,
                            @Nullable Player viewer) {
        this.weaponContainer = weaponContainer;
        this.modsContainer = modsContainer;
        this.clientSide = clientSide;
        this.viewer = viewer;
    }

    private static int slotCount() {
        return WeaponMods.slotCount();
    }

    /** 武器格 listener：绑定/替换/取走武器时迁移状态。 */
    public void onWeaponContainerChanged() {
        if (this.clientSide || this.applying) {
            return;
        }
        ItemStack cur = this.weaponContainer.getItem(0);
        boolean validWeapon = !cur.isEmpty() && WeaponModCompatibility.isModifiable(cur);

        if (!validWeapon) {
            if (this.boundWeapon != null) {
                this.write(this.boundWeapon, this.modsContainer);
                this.boundWeapon = null;
            }
            this.clearModsView();
            return;
        }
        if (this.boundWeapon != null && cur == this.boundWeapon) {
            return;
        }
        if (this.boundWeapon != null) {
            this.write(this.boundWeapon, this.modsContainer);
            this.boundWeapon = null;
        }
        this.clearModsView();
        this.boundWeapon = cur;
        if (!WeaponMods.isWritable(cur)) {
            return;
        }
        ItemStack[] loaded = WeaponMods.read(cur).slots();
        boolean prev = this.applying;
        this.applying = true;
        try {
            for (int i = 0; i < loaded.length && i < slotCount(); i++) {
                if (!loaded[i].isEmpty()) {
                    this.modsContainer.setItem(i, loaded[i]);
                }
            }
        } finally {
            this.applying = prev;
        }
        // 清洗落盘（去重/去非法/去未知条目）；全空则移除键；幂等
        this.write(cur, this.modsContainer);
    }

    /** 改装位 listener：任何变化立即把当前视图原地写入绑定武器。 */
    public void onModsContainerChanged() {
        if (this.clientSide || this.applying) {
            return;
        }
        if (this.boundWeapon == null) {
            return;
        }
        if (this.weaponContainer.getItem(0) != this.boundWeapon) {
            return;
        }
        this.write(this.boundWeapon, this.modsContainer);
    }

    /**
     * 安装准入（{@code Slot.mayPlace} → 这里；服务端每次真实执行）。
     * 武器必须可改装且可写；改装件必须数量 1、为 {@link WeaponModItem}、画像合法、裂罅需有词条数据、
     * 该变体允许进入目标槽组（{@code supportsSlot(profile, group, index)}）、通过武器类型准入，
     * 且除目标位自身外没有再装同一本体（跨全部槽组互斥）。
     */
    public boolean canInstall(int ordinal, ItemStack stack) {
        int count = slotCount();
        if (ordinal < 0 || ordinal >= count) {
            return false;
        }
        WeaponModSlotGroup group = WeaponModSlots.groupOfOrdinal(ordinal);
        if (group == null) {
            return false;
        }
        ItemStack weapon = this.weaponContainer.getItem(0);
        if (weapon.isEmpty() || !WeaponModCompatibility.isModifiable(weapon)) {
            return false;
        }
        if (!WeaponMods.isWritable(weapon)) {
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
        if (!item.supportsSlot(profile, group.id(), WeaponModSlots.indexInGroup(ordinal))) {
            return false;
        }
        if (stack.getItem() instanceof RivenItem && RivenData.from(stack) == null) {
            return false;
        }
        if (!WeaponModCompatibility.canInstallOn(weapon, stack)) {
            return false;
        }
        for (int j = 0; j < count; j++) {
            if (j == ordinal) {
                continue;
            }
            ItemStack other = this.modsContainer.getItem(j);
            if (!other.isEmpty() && other.getItem() == stack.getItem()) {
                return false;
            }
        }
        // 原有准入全部通过后，再交给通用附加校验器（库内默认无校验器 → 恒放行，旧行为不变）
        List<ItemStack> currentSlots = new ArrayList<>(count);
        for (int j = 0; j < count; j++) {
            currentSlots.add(this.modsContainer.getItem(j));
        }
        WeaponModInstallContext context = new WeaponModInstallContext(
                weapon, ordinal, group.id(), WeaponModSlots.indexInGroup(ordinal),
                stack, currentSlots, this.viewer);
        // 先问认领目标槽组的槽位面板模块（无人认领时是内置默认模块，恒放行；模块异常视为拒绝），
        // 再走通用安装校验器链（默认无校验器 → 恒放行）。
        if (!WeaponModPanelModules.canInstall(context)) {
            return false;
        }
        return WeaponModInstallRules.canInstall(context);
    }

    /** 关界面/走远/死亡（{@code TeshinShopMenu.removed} 在 server 调用）：防御写 → 清视图 → 解绑 → 归还。 */
    public void finish(Player player) {
        if (this.clientSide) {
            return;
        }
        int count = slotCount();
        boolean prev = this.applying;
        this.applying = true;
        try {
            List<ItemStack> orphans = new ArrayList<>();
            if (this.boundWeapon != null) {
                this.write(this.boundWeapon, this.modsContainer);
            } else {
                for (int i = 0; i < count; i++) {
                    ItemStack s = this.modsContainer.getItem(i);
                    if (!s.isEmpty()) {
                        orphans.add(s);
                    }
                }
            }
            for (int i = 0; i < count; i++) {
                if (!this.modsContainer.getItem(i).isEmpty()) {
                    this.modsContainer.setItem(i, ItemStack.EMPTY);
                }
            }
            this.boundWeapon = null;
            ItemStack weapon = this.weaponContainer.getItem(0);
            if (!weapon.isEmpty()) {
                this.weaponContainer.setItem(0, ItemStack.EMPTY);
                returnToPlayer(player, weapon);
                return;
            }
            for (ItemStack orphan : orphans) {
                returnToPlayer(player, orphan);
            }
        } finally {
            this.applying = prev;
        }
    }

    // ------------------------------------------------------------------ 内部

    /** 唯一写入口：只收集当前全部已注册格并委托 {@link WeaponMods#write} 原地改武器 NBT。 */
    private void write(ItemStack weapon, SimpleContainer view) {
        int count = slotCount();
        ItemStack[] arr = new ItemStack[count];
        for (int i = 0; i < count; i++) {
            arr[i] = view.getItem(i);
        }
        WeaponMods.write(weapon, arr);
    }

    /** 只清容器（applying 内），不退还、不写 NBT。 */
    private void clearModsView() {
        int count = slotCount();
        boolean prev = this.applying;
        this.applying = true;
        try {
            for (int i = 0; i < count; i++) {
                if (!this.modsContainer.getItem(i).isEmpty()) {
                    this.modsContainer.setItem(i, ItemStack.EMPTY);
                }
            }
        } finally {
            this.applying = prev;
        }
    }

    private static void returnToPlayer(Player player, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    /** 当前绑定武器引用（仅供测试/自查）。 */
    @Nullable
    ItemStack boundWeapon() {
        return this.boundWeapon;
    }

    /** 当前视图快照（仅供测试/自查；副本）。 */
    ItemStack[] viewSnapshot() {
        int count = slotCount();
        ItemStack[] arr = new ItemStack[count];
        for (int i = 0; i < count; i++) {
            arr[i] = this.modsContainer.getItem(i);
        }
        return arr;
    }

    /** 重入护栏当前值（仅供测试/自查）。 */
    boolean isApplying() {
        return this.applying;
    }
}
