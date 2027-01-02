package com.xlxyvergil.xlvlib.client.modding;

import com.xlxyvergil.xlvlib.modding.net.ModdingResultS2CPacket;
import com.xlxyvergil.xlvlib.client.workbench.NativePanels;
import com.xlxyvergil.xlvlib.client.workbench.TeshinShopScreen;
import com.xlxyvergil.xlvlib.modding.net.TeshinWire;
import com.xlxyvergil.xlvlib.workbench.menu.TeshinShopMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

/**
 * {@code xlvlib:modding} 的客户端结果处理（仅物理客户端加载，由 {@link ModdingResultS2CPacket} 在 NeoForge 客户端
 * 载荷处理器中经物理端守卫后调用）。
 *
 * <p>催化（{@code ACTION_CATALYZE}）：把结果交给 {@link ModdingPanelModule#onCatalyzeResult}，
 * 只有与当前 pending 的 requestId/containerId 完全匹配才消费；旧 requestId、已关闭界面或根本未打开泰辛
 * 界面时静默忽略，不崩溃。菜单/背包同步始终以服务端为准——客户端只清 pending 并提示动作栏消息，绝不预测写 NBT。</p>
 *
 * <p>{@code ACTION_SET_POLARITY}：分派到 {@link ModdingPanelModule#onSetPolarityResult}，
 * 只接受与当前 pending 极性请求的 requestId + containerId 完全匹配的终态；旧 requestId、已取消/已关闭界面时
 * 的响应静默忽略（pending 仍在时仍会给出动作栏反馈）。结果只影响弹层与提示，不写 NBT、不预测扣料：
 * OK 提示并关弹层、NO_CHANGE 关且不扣、NO_FORMA 红字且不扣（弹层保留）、SLOT_OCCUPIED（旧服务端兼容）关并提示；
 * 其他失败提示且不扣。实际极性/Forma 变化完全等服务端同步。</p>
 */
public final class ModdingClientHandler {

    private ModdingClientHandler() {
    }

    /** 处理服务端回传的终态结果；未知 action/status 一律安全忽略（按失败处理，不做任何状态变更）。 */
    public static void handle(@Nullable ModdingResultS2CPacket packet) {
        if (packet == null) {
            return;
        }
        ModdingResultS2CPacket.Status status = packet.statusEnum();
        if (status == null) {
            return; // 未知状态数值：忽略，不越界、不崩
        }
        var mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.player.containerMenu instanceof TeshinShopMenu menu)
                || !packet.context().equals(menu.pending()) || !packet.context().pageId().equals(menu.context().pageId())) return;
        if (menu.activeTab() == TeshinShopMenu.TAB_MOD) result(ModdingPanelModule.INSTANCE, packet, status);
        else for (var module : NativePanels.modules(packet.context().pageId()))
            if (module instanceof ModdingPanelModule panel) result(panel, packet, status);
    }
    public static void sync(TeshinWire.Ack ack) {
        var mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.containerMenu instanceof TeshinShopMenu menu && menu.receive(ack)
                && mc.screen instanceof TeshinShopScreen screen) screen.pageChanged(menu);
    }
    private static void result(ModdingPanelModule module, ModdingResultS2CPacket packet, ModdingResultS2CPacket.Status status) {
        switch (packet.action()) {
            case ModdingResultS2CPacket.ACTION_CATALYZE ->
                    module.onCatalyzeResult(packet.requestId(), packet.containerId(), status);
            case ModdingResultS2CPacket.ACTION_SET_POLARITY ->
                    module.onSetPolarityResult(packet.requestId(), packet.containerId(), status);
            default -> {
            }
        }
    }

    /** 在当前玩家动作栏显示一条消息（不影响聊天栏历史）；无玩家/空消息安全忽略。 */
    public static void showActionBar(@Nullable Component message) {
        if (message == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.displayClientMessage(message, true);
        }
    }
}
