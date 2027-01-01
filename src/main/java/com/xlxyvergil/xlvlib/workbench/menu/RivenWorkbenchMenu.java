package com.xlxyvergil.xlvlib.workbench.menu;

import com.xlxyvergil.xlvlib.registry.LibContent;

import com.xlxyvergil.xlvlib.workbench.ContainerItemHandler;
import com.xlxyvergil.xlvlib.workbench.RivenWorkbenchBlockEntity;
import com.xlxyvergil.xlvlib.recipe.KuvaConversionManager;
import com.xlxyvergil.xlvlib.riven.RivenCostUtil;
import com.xlxyvergil.xlvlib.riven.RivenContent;
import com.xlxyvergil.xlvlib.riven.RivenData;
import com.xlxyvergil.xlvlib.riven.RivenItem;
import com.xlxyvergil.xlvlib.riven.RivenGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 裂罅工作台界面。
 * 槽位布局：0 为裂罅输入（菜单本地 {@link SimpleContainer}，每人一份，互相不可见），1..9 为转换材料输入
 * （共享，方块实体 inputs 索引 0..8），10..36 为玩家背包，37..45 为快捷栏。
 * 赤毒是方块实体上的一个整数（无上限、不可取出），费用从这里扣；客户端通过 {@link ContainerData}
 * （长度 1 + 9 + 9）读取缓存值，不直接读方块实体。
 */
public class RivenWorkbenchMenu extends AbstractContainerMenu {

    /** 输入格：菜单本地容器，仅持有被操作的裂罅。 */
    public static final int INPUT_SLOT = 0;
    /** 转换材料输入格在菜单槽位里的起始索引（1..9）。 */
    public static final int CONVERSION_START = 1;
    /** 1 输入 + 9 转换格。 */
    public static final int CONTAINER_SLOTS = 10;
    public static final int PLAYER_START = CONTAINER_SLOTS;
    public static final int HOTBAR_START = PLAYER_START + 27;

    public static final int BUTTON_REVEAL = 0;
    public static final int BUTTON_REROLL = 1;
    public static final int BUTTON_LOCK_BASE = 2;

    /**
     * 同步数据：0 = 赤毒 bit 0..15，1..9 = 各格进度，10..18 = 各格总时长，
     * 19..21 = 赤毒 bit 16..63（后三段追加在末尾，已有通道下标一律不动）。
     *
     * <p>赤毒是 {@code long}，而数据槽（{@code ClientboundContainerSetDataPacket}）以 16 位 short 传输，
     * 一个通道只装 16 位；{@code long} 必须 4 段才拼得回完整 64 位。旧实现只拆了两段（32 位），
     * 赤毒超过 {@code 2^32-1} 后客户端会回绕：4,294,967,296 显示成 0、4,294,967,396 显示成 100，
     * 洗练按钮的余额判断随之误判（服务端扣得动、客户端却认为没钱）。</p>
     */
    private static final int DATA_KUVA_LOW = 0;
    private static final int DATA_PROGRESS = 1;
    private static final int DATA_TOTAL = DATA_PROGRESS + RivenWorkbenchBlockEntity.INPUT_COUNT;
    private static final int DATA_KUVA_HIGH = DATA_TOTAL + RivenWorkbenchBlockEntity.INPUT_COUNT;
    /** 赤毒 bit 32..47。 */
    private static final int DATA_KUVA_HIGHER = DATA_KUVA_HIGH + 1;
    /** 赤毒 bit 48..63。 */
    private static final int DATA_KUVA_TOP = DATA_KUVA_HIGHER + 1;
    private static final int DATA_COUNT = DATA_KUVA_TOP + 1;

    private final BlockPos pos;
    private final ContainerLevelAccess access;
    private final RivenWorkbenchBlockEntity blockEntity;
    private final SimpleContainer inputContainer = new SimpleContainer(1);
    private final boolean clientSide;

    /** 客户端缓存（ContainerData 只在服务端 get、两侧 set）。 */
    private final int[] clientData = new int[DATA_COUNT];

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            if (RivenWorkbenchMenu.this.clientSide) {
                return index >= 0 && index < RivenWorkbenchMenu.this.clientData.length
                        ? RivenWorkbenchMenu.this.clientData[index]
                        : 0;
            }
            RivenWorkbenchBlockEntity workbench = RivenWorkbenchMenu.this.blockEntity;
            if (workbench == null) {
                return 0;
            }
            if (index == DATA_KUVA_LOW) {
                return (int) (workbench.kuvaLong() & 0xFFFFL);
            }
            if (index == DATA_KUVA_HIGH) {
                return (int) (workbench.kuvaLong() >>> 16 & 0xFFFFL);
            }
            if (index == DATA_KUVA_HIGHER) {
                return (int) (workbench.kuvaLong() >>> 32 & 0xFFFFL);
            }
            if (index == DATA_KUVA_TOP) {
                return (int) (workbench.kuvaLong() >>> 48 & 0xFFFFL);
            }
            if (index >= DATA_PROGRESS && index < DATA_PROGRESS + RivenWorkbenchBlockEntity.INPUT_COUNT) {
                return workbench.progress(index - DATA_PROGRESS);
            }
            if (index >= DATA_TOTAL && index < DATA_COUNT) {
                return workbench.total(index - DATA_TOTAL);
            }
            return 0;
        }

        @Override
        public void set(int index, int value) {
            if (index >= 0 && index < RivenWorkbenchMenu.this.clientData.length) {
                RivenWorkbenchMenu.this.clientData[index] = value;
            }
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    public RivenWorkbenchMenu(int id, Inventory inventory, FriendlyByteBuf buf) {
        this(id, inventory, buf.readBlockPos());
    }

    public RivenWorkbenchMenu(int id, Inventory inventory, BlockPos pos) {
        super(LibContent.RIVEN_WORKBENCH_MENU.get(), id);
        this.pos = pos;
        this.clientSide = inventory.player.level().isClientSide;
        this.access = ContainerLevelAccess.create(inventory.player.level(), pos);
        BlockEntity be = inventory.player.level().getBlockEntity(pos);
        this.blockEntity = be instanceof RivenWorkbenchBlockEntity workbench ? workbench : null;
        ContainerItemHandler inputs = this.blockEntity != null
                ? this.blockEntity.inventory()
                : new ContainerItemHandler(RivenWorkbenchBlockEntity.INPUT_COUNT,
                        new int[]{64}, (slot, stack) -> true, (slot, stack) -> true);

        // 槽 0：玩家本地容器，仅允许裂罅 / 未揭秘裂罅；与按钮（85..112）共同构成 63..112 的水平居中块。
        this.addSlot(new Slot(this.inputContainer, INPUT_SLOT, 64, 84) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.getItem() instanceof RivenItem || RivenContent.isUnidentified(stack);
            }

            @Override
            public int getMaxStackSize(ItemStack stack) {
                return Math.min(64, stack.getMaxStackSize());
            }
        });
        // 槽 1..9：共享转换材料，x = 8 + i*18，y = 6（无标题带时的首行）。
        for (int i = 0; i < RivenWorkbenchBlockEntity.INPUT_COUNT; i++) {
            this.addSlot(new HandlerSlot(inputs, i, 8 + i * 18, 6) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    // 客户端没有配方数据包，交给服务端校验，避免客户端直接拒绝点击。
                    return RivenWorkbenchMenu.this.clientSide || KuvaConversionManager.find(stack) != null;
                }
            });
        }
        // 玩家背包 3×9（y = 113/131/149）与快捷栏（y = 167）。
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, 9 + row * 9 + col, 8 + col * 18, 113 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, 8 + col * 18, 167));
        }
        this.addDataSlots(this.data);
    }

    public RivenWorkbenchBlockEntity blockEntity() {
        return this.blockEntity;
    }

    public BlockPos pos() {
        return this.pos;
    }

    public RivenData rivenData() {
        return RivenData.from(this.inputContainer.getItem(INPUT_SLOT));
    }

    /**
     * 赤毒（long）：客户端把四段 16 位通道拼回完整 64 位。
     *
     * <p>每段都要 {@code & 0xFFFFL}：数据槽以有符号 short 落地，0x8000..0xFFFF 会以负数到达。
     * 赤毒恒非负（{@code KuvaStorage} 夹在 {@code 0..Long.MAX_VALUE}），最高段最多 0x7FFF，
     * 左移 48 位不会污染符号位。</p>
     */
    public long kuvaLong() {
        long low = this.data.get(DATA_KUVA_LOW) & 0xFFFFL;
        long high = this.data.get(DATA_KUVA_HIGH) & 0xFFFFL;
        long higher = this.data.get(DATA_KUVA_HIGHER) & 0xFFFFL;
        long top = this.data.get(DATA_KUVA_TOP) & 0xFFFFL;
        return (top << 48) | (higher << 32) | (high << 16) | low;
    }

    /** 赤毒（int）：GUI 与旧调用点用，超过 {@link Integer#MAX_VALUE} 时钳到上限。 */
    public int kuvaCount() {
        return (int) Math.min(Integer.MAX_VALUE, kuvaLong());
    }

    /** 第 {@code index} 格转换进度；客户端读同步缓存。 */
    public int progress(int index) {
        return this.data.get(DATA_PROGRESS + index);
    }

    /** 第 {@code index} 格转换总时长；客户端读同步缓存。 */
    public int total(int index) {
        return this.data.get(DATA_TOTAL + index);
    }

    /** 已循环次数（只读）；输入格没有已揭示裂罅时为 0。 */
    public int rolls() {
        RivenData data = rivenData();
        return data == null ? 0 : data.rolls();
    }

    /** 已锁定词条数（只读）；输入格没有已揭示裂罅时为 0。 */
    public int lockCount() {
        RivenData data = rivenData();
        return data == null ? 0 : data.lockCount();
    }

    /** 当前词条数（只读）；输入格没有已揭示裂罅时为 0。 */
    public int affixCount() {
        RivenData data = rivenData();
        return data == null ? 0 : data.affixes().size();
    }

    public int rerollCost() {
        RivenData data = rivenData();
        return data == null ? 0 : RivenCostUtil.cost(data.rolls(), data.lockCount());
    }

    /**
     * 揭示：校验输入与背包空间后生成，产物进背包，不消耗赤毒。
     */
    public boolean reveal(ServerPlayer player) {
        if (this.blockEntity == null) {
            return false;
        }
        ItemStack input = this.inputContainer.getItem(INPUT_SLOT);
        if (!RivenContent.isUnidentified(input)) {
            return false;
        }
        if (!hasInventoryRoom(player)) {
            return false;
        }
        ItemStack result = RivenGenerator.generate(player.level().random);
        if (result.isEmpty()) {
            return false;
        }
        if (!player.getInventory().add(result)) {
            return false;
        }
        ItemStack remaining = input.copy();
        remaining.shrink(1);
        this.inputContainer.setItem(INPUT_SLOT, remaining);
        return true;
    }

    /**
     * 循环：先校验赤毒，成功后按实际消耗扣费，再把栈重新 set 回去。
     */
    public boolean reroll(ServerPlayer player) {
        if (this.blockEntity == null || this.blockEntity.getLevel() == null) {
            return false;
        }
        ItemStack input = this.inputContainer.getItem(INPUT_SLOT);
        RivenData data = RivenData.from(input);
        if (data == null) {
            return false;
        }
        if (data.lockCount() > RivenCostUtil.maxLocks()) {
            return false;
        }
        // 创造模式消耗为 0。
        int cost = player.isCreative() ? 0 : RivenCostUtil.cost(data.rolls(), data.lockCount());
        if (this.blockEntity.kuvaLong() < (long) cost) {
            return false;
        }
        ItemStack result = input.copy();
        if (!RivenGenerator.reroll(result, this.blockEntity.getLevel().random)) {
            return false;
        }
        if (!this.blockEntity.consumeKuva(cost)) {
            return false;
        }
        this.inputContainer.setItem(INPUT_SLOT, result);
        return true;
    }

    /** 玩家背包是否至少有一格空位。 */
    private static boolean hasInventoryRoom(Player player) {
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (inventory.getItem(i).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** 切换本地输入格裂罅的第 {@code index} 条词条锁定状态。 */
    public void toggleLock(int index) {
        ItemStack input = this.inputContainer.getItem(INPUT_SLOT);
        if (com.xlxyvergil.xlvlib.riven.RivenDisplaySnapshot.isDisplay(input)) return;
        RivenData data = RivenData.from(input);
        if (data == null || index < 0 || index >= data.affixes().size()) {
            return;
        }
        int mask = data.lockMask();
        boolean locked = (mask & (1 << index)) != 0;
        if (!locked && data.lockCount() >= RivenCostUtil.maxLocks()) {
            return;
        }
        if (locked) {
            mask &= ~(1 << index);
        } else {
            mask |= (1 << index);
        }
        if (Integer.bitCount(mask) > data.affixes().size() - 1) {
            return;
        }
        new RivenData(data.type(), data.poolId(), data.layout(), data.affixes(), data.rolls(), mask).write(input);
        this.inputContainer.setItem(INPUT_SLOT, input);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(player instanceof ServerPlayer serverPlayer) || player.containerMenu != this || !stillValid(player)) {
            return false;
        }
        if (id == BUTTON_REVEAL) {
            return this.reveal(serverPlayer);
        }
        if (id == BUTTON_REROLL) {
            return this.reroll(serverPlayer);
        }
        if (id >= BUTTON_LOCK_BASE && id < BUTTON_LOCK_BASE + 4) {
            int index = id - BUTTON_LOCK_BASE;
            RivenData data = rivenData();
            if (data == null || index >= data.affixes().size()) {
                return false;
            }
            this.toggleLock(index);
            return true;
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < CONTAINER_SLOTS) {
            // 容器（裂罅输入 + 9 格转换材料）移入玩家背包（主背包 + 快捷栏）。
            if (!this.moveItemStackTo(stack, PLAYER_START, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (stack.getItem() instanceof RivenItem || RivenContent.isUnidentified(stack)) {
            // 玩家背包里的裂罅移入本地输入格。
            if (!this.moveItemStackTo(stack, INPUT_SLOT, INPUT_SLOT + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else if (this.clientSide || KuvaConversionManager.find(stack) != null) {
            // 有配方的材料移入共享转换格。
            if (!this.moveItemStackTo(stack, CONVERSION_START, CONTAINER_SLOTS, false)) {
                return ItemStack.EMPTY;
            }
        } else if (index < HOTBAR_START) {
            // 主背包移入快捷栏。
            if (!this.moveItemStackTo(stack, HOTBAR_START, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            // 快捷栏移入主背包。
            if (!this.moveItemStackTo(stack, PLAYER_START, HOTBAR_START, true)) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    /** 关闭界面：本地输入格里的物品归还给该玩家，背包满则丢在脚下。 */
    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide) {
            ItemStack stack = this.inputContainer.getItem(INPUT_SLOT);
            if (!stack.isEmpty()) {
                this.inputContainer.setItem(INPUT_SLOT, ItemStack.EMPTY);
                if (!player.getInventory().add(stack)) {
                    player.drop(stack, false);
                }
            }
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(this.access, player, LibContent.RIVEN_WORKBENCH.get());
    }
}
