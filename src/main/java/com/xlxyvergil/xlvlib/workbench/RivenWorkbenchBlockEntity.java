package com.xlxyvergil.xlvlib.workbench;

import com.xlxyvergil.xlvlib.registry.LibContent;

import com.xlxyvergil.xlvlib.currency.KuvaStorage;
import com.xlxyvergil.xlvlib.recipe.KuvaConversionManager;
import net.minecraft.core.BlockPos;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * 裂罅工作台方块实体：9 个共享的赤毒转换材料输入格（每格独立计时，逐格并行，与原赤毒汲取器一致），
 * 以及整个工作台共享的赤毒数量（内部存储 {@link KuvaStorage}，NBT {@code xlvlib_kuva}，{@code long}、无上限、
 * 不能取成物品）。被操作的裂罅在 {@link com.xlxyvergil.xlvlib.workbench.menu.RivenWorkbenchMenu} 的玩家本地容器里，
 * 每个玩家一份，不属于方块实体。
 */
public class RivenWorkbenchBlockEntity extends BlockEntity {

    /** 转换材料输入格数量（共享，9 格并行计时）。 */
    public static final int INPUT_COUNT = 9;

    /** 赤毒数量的 NBT 键。 */
    public static final String KUVA_TAG = "xlvlib_kuva";

    private static final String INPUTS_TAG = "Inputs";
    private static final String PROGRESS_TAG = "Progress";
    private static final String TOTAL_TAG = "Total";
    private static final String ACTIVE_RECIPE_TAG = "ActiveRecipe";

    // 自动化输入：只收赤毒转换表里有配方的物品，单槽上限 64；
    // 自动化抽取：一律禁止（工作台对外零输出，不能被当仓库用）。
    private final ContainerItemHandler inputs = new ContainerItemHandler(
            INPUT_COUNT,
            new int[]{64},
            (slot, stack) -> KuvaConversionManager.find(stack) != null,
            (slot, stack) -> false,
            this::setChanged);

    /** 赤毒内部存储：纯内部对象，不对外注册任何能力，任何变更经 {@link #onKuvaChanged()} 标脏并同步。 */
    private final KuvaStorage kuva = new KuvaStorage(Long.MAX_VALUE, this::onKuvaChanged);

    /** 每格的转换进度 / 总时长 / 当前配方 id。 */
    private final int[] progress = new int[INPUT_COUNT];
    private final int[] total = new int[INPUT_COUNT];
    private final ResourceLocation[] activeRecipe = new ResourceLocation[INPUT_COUNT];

    public RivenWorkbenchBlockEntity(BlockPos pos, BlockState state) {
        super(LibContent.RIVEN_WORKBENCH_BE.get(), pos, state);
        // GUI 手动放入走菜单 mayPlace，这里放宽内容校验：
        // 转换表现在是原版配方，客户端只在进入世界后才拿到数据，方块实体的
        // 内容校验不依赖它，否则客户端同步槽位时会直接抛异常。
        this.inputs.setContentTest((slot, stack) -> true);
    }

    public ContainerItemHandler inventory() {
        return this.inputs;
    }

    // 赤毒

    /** 赤毒（int 视图，GUI / 旧调用点用）；超过 {@link Integer#MAX_VALUE} 时钳到上限。 */
    public int kuvaCount() {
        return (int) Math.min(Integer.MAX_VALUE, this.kuva.getKuva());
    }

    /** 赤毒（long，完整精度）：菜单同步与外部读取用。 */
    public long kuvaLong() {
        return this.kuva.getKuva();
    }

    public void addKuva(int amount) {
        if (amount == 0) {
            return;
        }
        this.kuva.insert(amount, false);
    }

    /** 扣赤毒：不足返回 false 且不扣；成功时最多扣到 0。 */
    public boolean consumeKuva(int amount) {
        if (amount <= 0) {
            return true;
        }
        if (this.kuva.getKuva() < amount) {
            return false;
        }
        this.kuva.setKuva(this.kuva.getKuva() - amount);
        return true;
    }

    /** 退还赤毒：无上限，返回实际退还数。 */
    public int refundKuva(int amount) {
        int refunded = Math.max(0, amount);
        if (refunded > 0) {
            this.kuva.insert(refunded, false);
        }
        return refunded;
    }

    /** 赤毒变更：标脏 + 同步给周围客户端（转换产出与内部扣费共用同一个回调）。 */
    private void onKuvaChanged() {
        this.setChanged();
        if (this.level != null) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
        }
    }

    // 进度

    public int progress(int index) {
        return index >= 0 && index < INPUT_COUNT ? this.progress[index] : 0;
    }

    public int total(int index) {
        return index >= 0 && index < INPUT_COUNT ? this.total[index] : 0;
    }

    /**
     * 是否有任意一格正在转换（有配方在走进度）。
     *
     * <p>服务端由 {@link #tick()} 依据进度判定；客户端读的是同步过来的
     * {@code Progress} / {@code ActiveRecipe} 两个标签（默认的 {@code getUpdateTag} 就会带上），
     * 因此客户端也能拿到同一个结论用于渲染。</p>
     */
    public boolean isConverting() {
        for (int i = 0; i < INPUT_COUNT; i++) {
            if (this.progress[i] > 0 || this.activeRecipe[i] != null) {
                return true;
            }
        }
        return false;
    }

    // 1.21.1 的渲染包围盒改由渲染器（SpinningCoreRenderer#getRenderBoundingBox）提供。

    public static void serverTick(Level level, BlockPos pos, BlockState state, RivenWorkbenchBlockEntity workbench) {
        workbench.tick();
    }

    /** 9 格逐格并行转换：每格独立计时，产物直接加到 {@link #kuva}。 */
    private void tick() {
        if (this.level == null || this.level.isClientSide) {
            return;
        }
        boolean changed = false;
        for (int i = 0; i < INPUT_COUNT; i++) {
            ItemStack input = this.inputs.getStackInSlot(i);
            KuvaConversionManager.Conversion recipe = KuvaConversionManager.find(input);
            // 空槽 / 无配方：清空该格进度。
            if (recipe == null) {
                if (this.progress[i] != 0 || this.total[i] != 0 || this.activeRecipe[i] != null) {
                    this.progress[i] = 0;
                    this.total[i] = 0;
                    this.activeRecipe[i] = null;
                    changed = true;
                }
                continue;
            }
            // 配方变了（换物品或数据包重载）：重新开始计时。
            if (this.activeRecipe[i] == null || !this.activeRecipe[i].equals(recipe.id())) {
                this.activeRecipe[i] = recipe.id();
                this.progress[i] = 0;
                changed = true;
            }
            this.total[i] = recipe.time();
            if (this.progress[i] < this.total[i]) {
                this.progress[i]++;
                changed = true;
                continue;
            }
            // 到点：一次吃 1 个材料，赤毒走内部存储插入（容量限制与变更通知都在存储里）。
            ItemStack remaining = input.copy();
            remaining.shrink(1);
            this.inputs.setStackInSlot(i, remaining);
            this.kuva.insert(recipe.kuva(), false);
            this.progress[i] = 0;
            this.total[i] = 0;
            this.activeRecipe[i] = null;
            changed = true;
        }
        if (changed) {
            setChanged();
        }
        // 转换开始 / 结束各同步一次方块状态：渲染器读它决定自转提速、核心发红光、头顶开光柱，
        // animateTick 读它决定粒子与音效。方块状态由原版同步，比每 tick 发方块实体包便宜得多。
        boolean converting = isConverting();
        BlockState state = this.getBlockState();
        if (this.level != null && state.getValue(RivenWorkbenchBlock.ACTIVE) != converting) {
            this.level.setBlock(this.worldPosition, state.setValue(RivenWorkbenchBlock.ACTIVE, converting), 3);
        }
    }

    // 存档

    @Override
    protected void loadAdditional(CompoundTag tag, net.minecraft.core.HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        this.inputs.load(tag.getCompound(INPUTS_TAG), provider);
        // 不做旧存档迁移：老存档没有 xlvlib_kuva 时按 0 处理，读不到输入格按空。
        this.kuva.setKuvaSilently(tag.getLong(KUVA_TAG));
        CompoundTag progressTag = tag.getCompound(PROGRESS_TAG);
        CompoundTag totalTag = tag.getCompound(TOTAL_TAG);
        ListTag recipeTag = tag.getList(ACTIVE_RECIPE_TAG, 8);
        for (int i = 0; i < INPUT_COUNT; i++) {
            this.progress[i] = Math.max(0, progressTag.getInt("p" + i));
            this.total[i] = Math.max(0, totalTag.getInt("t" + i));
            ResourceLocation id = null;
            if (i < recipeTag.size()) {
                String raw = recipeTag.getString(i);
                if (!raw.isEmpty()) {
                    id = ResourceLocation.tryParse(raw);
                }
            }
            this.activeRecipe[i] = id;
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, net.minecraft.core.HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        tag.put(INPUTS_TAG, this.inputs.save(provider));
        tag.putLong(KUVA_TAG, this.kuva.getKuva());
        CompoundTag progressTag = new CompoundTag();
        CompoundTag totalTag = new CompoundTag();
        ListTag recipeTag = new ListTag();
        for (int i = 0; i < INPUT_COUNT; i++) {
            progressTag.putInt("p" + i, this.progress[i]);
            totalTag.putInt("t" + i, this.total[i]);
            recipeTag.add(StringTag.valueOf(this.activeRecipe[i] == null ? "" : this.activeRecipe[i].toString()));
        }
        tag.put(PROGRESS_TAG, progressTag);
        tag.put(TOTAL_TAG, totalTag);
        tag.put(ACTIVE_RECIPE_TAG, recipeTag);
    }

    // 能力（仅物品处理器）
    //
    // 1.21.1 的 NeoForge 取消了「方块实体自己覆写 getCapability」的写法：能力改为在
    // RegisterCapabilitiesEvent 里集中声明（由扩展模组在 {@code RegisterCapabilitiesEvent} 中集中声明），
    // 那里取的就是下面这个方法返回的实例。方块实体因此不再持有 LazyOptional，
    // 也不再需要 reviveCaps / invalidateCaps 覆写。

    /** 供 {@code RegisterCapabilitiesEvent} 取用的物品处理器（自动化输入，零输出）。 */
    public IItemHandler getItemHandler() {
        return this.inputs;
    }

    // 其它

    public Component getDisplayName() {
        return Component.translatable("container.xlvlib.riven_workbench");
    }

    // 特效生命周期：方块拆除 / 区块卸载时清场，避免孤儿粒子。
    // client-only 类只在物理客户端分支触达（JVM 惰性解析），专用服务器不加载。

    @Override
    public void setRemoved() {
        super.setRemoved();
        stopClientFx();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        stopClientFx();
    }

    private void stopClientFx() {
        if (this.level != null && this.level.isClientSide
                && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            com.xlxyvergil.xlvlib.client.fx.LibFxTickers.stop(this.worldPosition);
        }
    }
}