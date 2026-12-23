package com.xlxyvergil.tcclib.modding.net;

import com.xlxyvergil.tcclib.weapon.WeaponModCompatibility;
import com.xlxyvergil.tcclib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.tcclib.weapon.WeaponModSlots;
import com.xlxyvergil.tcclib.weapon.WeaponMods;
import com.xlxyvergil.tcclib.workbench.menu.TeshinShopMenu;
import com.xlxyvergil.tcclib.modding.ModdingPolarity;
import com.xlxyvergil.tcclib.modding.ModdingMaterials;
import com.xlxyvergil.tcclib.modding.ModdingSlots;
import com.xlxyvergil.tcclib.modding.ModdingStateNbt;
import com.xlxyvergil.tcclib.modding.ModdingTransaction;
import com.xlxyvergil.tcclib.modding.WeaponModdingState;
import com.xlxyvergil.tcclib.modding.net.ModdingResultS2CPacket.Status;
import com.xlxyvergil.tcclib.registry.LibContent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * {@code tcc:modding} 的权威服务端事务（PLAN 6 / 7.3）。只在服务端主线程（包 handle 的
 * {@code enqueueWork}）执行，客户端发来的包只表达意图，不携带任何武器/等级/成本/材料数/NBT。
 *
 * <p>通用不变量：</p>
 * <ul>
 *   <li>每次请求都重新校验：发送者非空、当前打开的菜单是 {@link TeshinShopMenu}、{@code containerId} 相等、
 *       {@code stillValid(player)}；武器只取 {@code menu.weaponStack()}。</li>
 *   <li>先完成所有可能失败的检查，再在同一个 tick 内扣 1 份材料并只替换根键 {@code tcc_modding_state}；
 *       任一步失败都不扣材料、不改 NBT。失败也按原 requestId/action/containerId 回传终态 {@link Status}。</li>
 *   <li>材料只统计/扣除玩家主背包 + 快捷栏（{@code Inventory.items} 的 36 格，含 hotbar），
 *       不数盔甲、副手、光标携带物或菜单栏位；生存与创造都照常扣 1，每次只扣 1，优先第一个匹配栈。</li>
 *   <li>成功后 {@code menu.broadcastChanges()} + {@code player.getInventory().setChanged()}，靠原版容器同步
 *       把新 NBT 与背包扣料发给客户端，不依赖客户端预测写盘。</li>
 * </ul>
 */
public final class ModdingServerHandler {

    /** 主背包 + 快捷栏的格数（{@code Inventory.items} 固定 36 格：0..8 快捷栏、9..35 主背包）。 */
    public static final int MAIN_INVENTORY_SLOTS = ModdingMaterials.MAIN_INVENTORY_SLOTS;

    private ModdingServerHandler() {
    }

    // ------------------------------------------------------------------ 催化

    /**
     * 处理 {@link CatalyzeC2SPacket}：把菜单武器永久催化（容量 30 → 60），消耗 1 个奥罗金催化剂。
     * 每把武器只能生效一次；已催化/无材料/上下文非法/状态损坏/只读时拒绝且不扣料。
     */
    public static void handleCatalyze(@Nullable ServerPlayer player, int requestId, int containerId) {
        if (player == null) {
            return;
        }
        Status status = catalyze(player, containerId);
        ModdingNet.sendResult(player, requestId, ModdingResultS2CPacket.ACTION_CATALYZE, containerId, status);
    }

    private static Status catalyze(ServerPlayer player, int containerId) {
        // ① 上下文：发送者已由包处理器确认非空；当前菜单/containerId/仍然有效
        if (player.isRemoved() || containerId < 0 || !(player.containerMenu instanceof TeshinShopMenu menu)
                || menu.containerId != containerId || !menu.stillValid(player)) {
            return Status.INVALID_CONTEXT;
        }
        // ② 菜单武器：非空、可改装、改装数据可写、TCC 状态合法
        ItemStack weapon = menu.weaponStack();
        if (weapon == null || weapon.isEmpty() || !WeaponModCompatibility.isModifiable(weapon)) {
            return Status.INVALID_STATE;
        }
        if (!WeaponMods.isWritable(weapon)) {
            return Status.READ_ONLY_MODS;
        }
        WeaponModdingState state = ModdingStateNbt.read(weapon);
        if (!state.isValid()) {
            return Status.INVALID_STATE;
        }
        // ③ 已催化：先于材料检查/扣除，重复请求天然幂等
        if (state.isCatalyzed()) {
            return Status.ALREADY_CATALYZED;
        }
        // ④ 主背包 36 格中至少 1 个奥罗金催化剂，否则不扣
        Item catalyst = LibContent.OROKIN_CATALYST.get();
        if (ModdingMaterials.count(player.getInventory().items, catalyst) <= 0L) {
            return Status.NO_CATALYST;
        }
        WeaponModdingState next = state.withCatalyzed();
        if (!next.isValid() || !next.isCatalyzed()) {
            return Status.INVALID_STATE;
        }
        // ⑤ 先扣 1（首个匹配栈），随后写独立 Compound：catalyzed=1b + version，保留已有 polarities
        if (!ModdingMaterials.consumeOne(player.getInventory().items, catalyst)) {
            return Status.NO_CATALYST;
        }
        // 写入返回 false 或抛出异常（含空 NBT 异常）时由 ModdingTransaction 保证退回已扣材料，且不声称成功
        if (!ModdingTransaction.writeOrRefund(() -> ModdingStateNbt.write(weapon, next),
                () -> refundOne(player, catalyst))) {
            return Status.INVALID_STATE;
        }
        // ⑥ 原版容器同步：武器新 NBT 与背包扣料一起下发
        sync(player, menu);
        return Status.OK;
    }

    // ------------------------------------------------------------------ 设置/更换极性

    /**
     * 处理 {@link SetPolarityC2SPacket}：仅当目标槽为空时，把该槽设置为指定有效极性（1..6，永不允许 none），
     * 消耗 1 个 Forma。已占用/同值/无材料/非法组或下标/状态损坏/只读时拒绝且不扣料。
     */
    public static void handleSetPolarity(@Nullable ServerPlayer player, int requestId, int containerId,
                                         @Nullable ResourceLocation group, int index, int polarityId) {
        if (player == null) {
            return;
        }
        Status status = setPolarity(player, containerId, group, index, polarityId);
        ModdingNet.sendResult(player, requestId, ModdingResultS2CPacket.ACTION_SET_POLARITY, containerId, status);
    }

    private static Status setPolarity(ServerPlayer player, int containerId,
                                      @Nullable ResourceLocation group, int index, int polarityId) {
        // ① 上下文
        if (player.isRemoved() || containerId < 0 || !(player.containerMenu instanceof TeshinShopMenu menu)
                || menu.containerId != containerId || !menu.stillValid(player)) {
            return Status.INVALID_CONTEXT;
        }
        // ② 菜单武器非空、可改装、改装数据可写、TCC 状态合法
        ItemStack weapon = menu.weaponStack();
        if (weapon == null || weapon.isEmpty() || !WeaponModCompatibility.isModifiable(weapon)) {
            return Status.INVALID_STATE;
        }
        if (!WeaponMods.isWritable(weapon)) {
            return Status.READ_ONLY_MODS;
        }
        WeaponModdingState state = ModdingStateNbt.read(weapon);
        if (!state.isValid()) {
            return Status.INVALID_STATE;
        }
        // ③ 目标合法性（解码侧已校验一次，这里按权威注册表再验一次）
        ModdingPolarity target = ModdingPolarity.selectableByNetworkId(polarityId);
        if (target == null) {
            return Status.INVALID_SLOT;
        }
        if (group == null) {
            return Status.INVALID_SLOT;
        }
        int groupIndex = ModdingSlots.groupIndex(group);
        if (groupIndex < 0 || !ModdingSlots.isCountedGroup(group)) {
            // 只有普通槽与特殊功能槽拥有极性；赋能槽及第三方未知组不接受 TCC 极性写入
            return Status.INVALID_SLOT;
        }
        WeaponModSlotGroup slotGroup = WeaponModSlots.get(group);
        if (slotGroup == null) {
            return Status.INVALID_SLOT;
        }
        int registeredCount = slotGroup.count();
        if (registeredCount <= 0 || index < 0 || index >= registeredCount || index >= state.count(groupIndex)) {
            return Status.INVALID_SLOT;
        }
        int ordinal = ModdingSlots.ordinalOf(group, index);
        int totalSlots = WeaponMods.slotCount();
        if (ordinal < 0 || ordinal >= totalSlots) {
            return Status.INVALID_SLOT;
        }
        // ④ 权威占用检查：NBT 读出的目标槽与菜单已安装视图都必须为空（并发的放入也会被拒）
        WeaponMods.ReadView readView = WeaponMods.read(weapon);
        if (!readView.writable()) {
            return Status.READ_ONLY_MODS;
        }
        ItemStack[] installed = readView.slots();
        if (ordinal >= installed.length) {
            return Status.INVALID_SLOT;
        }
        ItemStack fromNbt = installed[ordinal];
        if (fromNbt != null && !fromNbt.isEmpty()) {
            return Status.SLOT_OCCUPIED;
        }
        ItemStack fromMenu = menu.installedMod(ordinal);
        if (fromMenu != null && !fromMenu.isEmpty()) {
            return Status.SLOT_OCCUPIED;
        }
        // ⑤ 与当前极性相同：不扣料（none 只能表示空，永远不是写入目标）
        ModdingPolarity current = state.polarity(groupIndex, index);
        if (current == target) {
            return Status.NO_CHANGE;
        }
        // ⑥ 主背包 36 格中至少 1 个 Forma，否则不扣
        Item forma = LibContent.FORMA.get();
        if (ModdingMaterials.count(player.getInventory().items, forma) <= 0L) {
            return Status.NO_FORMA;
        }
        WeaponModdingState next = state.withPolarity(groupIndex, index, target);
        if (next.polarity(groupIndex, index) != target) {
            return Status.INVALID_STATE;
        }
        // ⑦ 先扣 1 Forma，再写该 group[index] 极性（version/catalyzed 及其余槽保留，不改 tcclib_mods）
        if (!ModdingMaterials.consumeOne(player.getInventory().items, forma)) {
            return Status.NO_FORMA;
        }
        // 写入返回 false 或抛出异常时保证退回已扣 Forma，且不声称成功
        if (!ModdingTransaction.writeOrRefund(() -> ModdingStateNbt.write(weapon, next),
                () -> refundOne(player, forma))) {
            return Status.INVALID_STATE;
        }
        // ⑧ 同步
        sync(player, menu);
        return Status.OK;
    }

    // ------------------------------------------------------------------ 同步 / 材料 helpers

    private static void sync(ServerPlayer player, TeshinShopMenu menu) {
        menu.broadcastChanges();
        player.getInventory().setChanged();
    }

    /** 事务写盘意外失败时的回退：把刚扣掉的 1 份材料还回背包（放不下则掉落，绝不静默销毁）。 */
    private static void refundOne(ServerPlayer player, Item item) {
        ItemStack refund = new ItemStack(item);
        if (!player.getInventory().add(refund)) {
            player.drop(refund, false);
        }
    }
}
