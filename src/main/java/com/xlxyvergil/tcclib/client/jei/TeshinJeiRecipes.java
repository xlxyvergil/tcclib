package com.xlxyvergil.tcclib.client.jei;

import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.weapon.api.WeaponModItem;
import com.xlxyvergil.tcclib.recipe.ShopCatalogManager;
import com.xlxyvergil.tcclib.riven.RivenData;
import com.xlxyvergil.tcclib.riven.RivenHosts;
import com.xlxyvergil.tcclib.riven.RivenType;
import com.xlxyvergil.tcclib.fusion.FusionVesselItem;
import com.xlxyvergil.tcclib.registry.LibContent;
import com.xlxyvergil.tcclib.fusion.FusionData;
import com.xlxyvergil.tcclib.fusion.FusionUpgradeUtil;
import com.xlxyvergil.tcclib.variant.plain.ItemVariantStacks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * 泰辛工作台三个页签与裂罅揭示的 JEI 条目生成器（纯工具类；除每页行数缓存外无状态）。
 *
 * <p>这些列表里，购买页读数据包商品表（{@link ShopCatalogManager}，客户端自己那份来自配方同步），
 * 可出售 / 可强化按变体栈现算判定，裂罅揭示按 {@link RivenType#values()} 与变体定义拼出。
 * 购买页随数据包变化，其余三页仍与服务端口径一致。</p>
 *
 * <p><b>为什么判定不走 {@link FusionUpgradeUtil#isDecomposable}：</b>
 * 那个方法第一关是 {@code stack.is(tcc:weapon_mods)} 物品标签，而 JEI 在**客户端**跑，
 * 实测客户端物品的标签绑定是空的（{@code item.getTags()} 返回空表），
 * 标签判定会全盘 false，JEI 里就只剩一个容器示例。
 * 但枚举来源 {@link #allVariants()} 本身只遍历 {@link LibContent#ordered()}，
 * 而这 58 个宿主正好就是 {@code tcc:weapon_mods} 标签的内容 —— 标签在这一步是冗余的。
 * 所以这里用「{@code WeaponModItem} + 封顶等级 &gt; 0」直接判，与服务端口径等价。</p>
 *
 * <p><b>无变体数据时返回空表而不是抛异常：</b>变体定义尚未到达客户端时
 * {@link ItemVariantStacks#build(Item, String)} 返回空表（不是 null），这里直接顺着空表走。</p>
 *
 * <p><b>一页多槽：</b>旧版每个物品占一页（购买 37 页、可出售 88 页、可强化 87 页），
 * 翻页本身就是折磨。现在按 JEI 允许的最大配方高度反算行数（见 {@link #rows()}），
 * 一页铺 8 列 × N 行的网格，数据放不下时才切页。行数跟着用户的 JEI 配置走，
 * 所以高分辨率 / 调小高度的客户端都能正确利用可用空间。</p>
 */
public final class TeshinJeiRecipes {

    /** 内融容器示例里预置的核心数：容器「有核心才值钱」，放 1 个刚好表达「装了核心就能卖」。 */
    private static final int DEMO_VESSEL_CORES = 1;

    /** 网格列数：固定 8 列，一页宽度 = 8 + 8 × 18 + 8 = 160。 */
    public static final int COLUMNS = 8;

    /** 槽位间距（18 = 16 像素图标 + 2 像素间隔），类别里的网格必须与它一致。 */
    private static final int ROW_STEP = 18;

    /**
     * 行数以外的纵向预算：类别标题 + 上下边距 + 一行余量。
     *
     * <p>比「标题 + 边距」的实际占用多留一行（+18）：实测按满高算时，最后一行的图标会贴着
     * 面板底边，视觉上像被切掉一截；留一行余量后每页少一行、页面更矮也更好看。
     * 175（config/jei/client/jei-client.ini 的最小值）→ 6 行；350（默认）→ 16 行。</p>
     */
    private static final int HEIGHT_PADDING = 58;

    /**
     * JEI 面板自身占掉的纵向空间（逻辑像素）：顶部标题、左侧标签列、底部按钮与边距。
     *
     * <p>值按实测反推：GUI 缩放后屏幕高 256 时，JEI 实际只批给配方内容 202
     * （{@code RecipeGuiSizing.calculateInitialSize(350, ..., 256)} 的结果），差值 54。
     * 用它把「配置高度」夹到屏幕实际可用高度，避免配 350 时按 16 行算、面板却只露出 8 行。</p>
     */
    private static final int RESERVED_FOR_JEI_FRAME = 54;

    /** 夹紧后的高度下限：至少留 2 行，否则类别退化成一个空框。 */
    private static final int MIN_USABLE_HEIGHT = HEIGHT_PADDING + 2 * ROW_STEP;

    /** 购买页最多几行：37 条商品 5 行就够，撑到满高只会让空槽占满屏幕。 */
    private static final int PURCHASE_MAX_ROWS = 5;

    /**
     * 可出售 / 可强化各自实际需要几行（8 列）。
     *
     * <p>类别高度按「实际行数」而不是「JEI 允许的最大行数」算：默认配置能放 17 行，
     * 而 89 个物品只排 12 行，按 17 行画会在底部留一大片空白（实测很难看）。
     * 配置被调小、装不下时由 {@code Math.min(rows(), 这里)} 自动退回分页。</p>
     *
     * <p><b>数据量变化时这两个值要同步</b>：可出售 = 变体数 + 1（容器示例），可强化 = 变体数 − 1（星辉档）。</p>
     */
    public static final int SELLABLE_MAX_ROWS = 8;
    public static final int UPGRADEABLE_MAX_ROWS = 8;

    private static final Logger LOGGER = LoggerFactory.getLogger("tcc-jei");

    /** 行数缓存：{@code -1} = 还没算过。分页与定高必须用同一份结果，所以只算一次。 */
    private static volatile int cachedRows = -1;

    private TeshinJeiRecipes() {
    }

    /**
     * 一页最多能放几行。
     *
     * <p>高度预算来自 {@link #maxRecipeGuiHeight()}：按 JEI 允许的最小高度 175 与屏幕实际可用取小。
     * 只在客户端（{@code registerRecipes} 与类别的 {@code getHeight()}）调用；
     * 服务端不加载 JEI，这些方法也不会被执行到。</p>
     */
    public static int rows() {
        int cached = cachedRows;
        if (cached > 0) {
            return cached;
        }
        // -HEIGHT_PADDING 留给标题与边距，/ROW_STEP 得行数；至少 2 行，否则类别退化成一个空框。
        int rows = Math.max(2, (maxRecipeGuiHeight() - HEIGHT_PADDING) / ROW_STEP);
        cachedRows = rows;
        return rows;
    }

    /** 可出售 / 可强化的一页槽位数：8 列 × {@link #rows()} 行。 */
    public static int pageSize() {
        return COLUMNS * rows();
    }

    /**
     * 按「JEI 允许的最小高度」与「屏幕实际可用」取小，得到配方面板可用的纵向像素。
     *
     * <p><b>不再读 JEI 配置</b>：{@code maxRecipeGuiHeight} 只存在于 {@code mezz.jei.common.Internal}
     * 这类非公开实现包里，每个 JEI 版本都可能改名（15.59→15.75 的
     * {@code getOptionalJeiClientConfigs} → {@code getOptionalClientConfigs}；19.21→19.76 的
     * {@code getMaxRecipeGuiHeight()} → {@code maxRecipeGuiHeight().get()}）。与其跟着版本改，
     * 不如直接按 JEI 允许的最小值 {@value #ASSUMED_JEI_HEIGHT} 排 —— 玩家把 JEI 调大时我们少放几行，
     * 调小时由屏幕夹紧兜底，任何情况下都不会超出 JEI 给的区域。</p>
     */
    private static int maxRecipeGuiHeight() {
        return Math.max(MIN_USABLE_HEIGHT,
                Math.min(ASSUMED_JEI_HEIGHT, usableScreenHeight() - RESERVED_FOR_JEI_FRAME));
    }

    /**
     * 假设 JEI 配方面板的可用高度（逻辑像素），取 JEI 配置允许的最小值 175。
     *
     * <p><b>为什么不再读 JEI 的配置</b>：读它要 bind {@code mezz.jei.common.Internal}
     * 这类非公开实现包，每个 JEI 版本都可能改名（15.59→15.75 的
     * {@code getOptionalJeiClientConfigs} → {@code getOptionalClientConfigs}、19.21→19.76 的
     * {@code getMaxRecipeGuiHeight()} → {@code maxRecipeGuiHeight().get()}）。按最小值排就永远踩在
     * JEI 给的空间之内：玩家把 JEI 调大时我们只用 175（少放几行，不超界）；调小时
     * 由 {@link #usableScreenHeight()} 兜底夹紧。</p>
     */
    private static final int ASSUMED_JEI_HEIGHT = 175;

    /**
     * GUI 缩放后的屏幕高度（逻辑像素）。窗口越小/缩放越大，这个值越小 —— JEI 面板实际能用的高度跟着它走。
     *
     * <p>取不到窗口时（极端早期调用）返回 {@code Integer.MAX_VALUE}，相当于「不夹紧」，
     * 退化成只按配置算，和旧行为一致。</p>
     */
    private static int usableScreenHeight() {
        try {
            var window = net.minecraft.client.Minecraft.getInstance().getWindow();
            if (window == null) {
                return Integer.MAX_VALUE;
            }
            return window.getGuiScaledHeight();
        } catch (LinkageError | RuntimeException e) {
            return Integer.MAX_VALUE;
        }
    }

    /** 购买页的行数：不超过 {@value #PURCHASE_MAX_ROWS} 行，也不超过客户端允许的行数。 */
    public static int purchaseRows() {
        return Math.min(PURCHASE_MAX_ROWS, rows());
    }

    /** 购买页的一页槽位数：8 列 × {@link #purchaseRows()} 行。 */
    public static int purchasePageSize() {
        return COLUMNS * purchaseRows();
    }

    /**
     * 商店购买：数据包里的全部商品，顺序与购买页一致（{@link ShopCatalogManager#entries()}）。
     * 默认 JEI 配置下一页装得下，即 1 条配方；数据变多时自动切页。
     *
     * <p>商品栈一律取 {@link ShopCatalogManager.Entry#stack()}（带变体 NBT），绝不能 {@code new ItemStack(host)}：
     * 改装件是「宿主 + NBT 变体」，裸栈在 JEI 里是紫黑格，也搜不到。</p>
     *
     * <p>货币不再是全店统一的一个物品，所以逐条收集该商品的货币栈，只用于 tooltip 显示货币名。</p>
     */
    public static List<ShopPurchasePageRecipe> purchases() {
        List<ShopCatalogManager.Entry> entries = ShopCatalogManager.entries();
        // 商品、单价、货币平行收集，切页时按下标对齐，避免三列错位。
        List<ItemStack> results = new ArrayList<>(entries.size());
        List<Integer> costs = new ArrayList<>(entries.size());
        List<ItemStack> currencies = new ArrayList<>(entries.size());
        // 去重键：商品栈 + 单价。目录互不重复，保留去重是为了数据包增删时不出重复条目。
        List<ItemStack> seenResults = new ArrayList<>();
        List<Integer> seenCounts = new ArrayList<>();
        for (ShopCatalogManager.Entry entry : entries) {
            ItemStack result = entry.stack();
            if (result.isEmpty()) {
                // 变体定义缺失时 stack() 会退化成宿主本体，理论上不会为空；真为空就跳过这条。
                continue;
            }
            if (alreadySeen(seenResults, seenCounts, result, entry.price())) {
                continue;
            }
            results.add(result);
            costs.add(entry.price());
            currencies.add(new ItemStack(entry.currency()));
        }
        int pageSize = purchasePageSize();
        List<List<ItemStack>> pages = paginate(results, pageSize);
        List<ShopPurchasePageRecipe> recipes = new ArrayList<>(pages.size());
        for (int page = 0; page < pages.size(); page++) {
            int from = page * pageSize;
            // 最后一页可能不满，to 直接由该页实际长度算，避免越界。
            int to = from + pages.get(page).size();
            recipes.add(new ShopPurchasePageRecipe(pages.get(page), costs.subList(from, to),
                    currencies.subList(from, to)));
        }
        return List.copyOf(recipes);
    }

    /**
     * 可出售：全部变体里能换到内融核心的，再加**一个**带 {@value #DEMO_VESSEL_CORES} 个核心的内融容器示例。
     *
     * <p>内融容器的售价等于内部核心数，空容器卖不掉，所以不能列空容器；
     * 但容器也是「能卖的东西」，不列出来玩家就不知道容器本身也能出手 —— 用一个装了核心的
     * 示例栈表达这一点即可，伤害条会显示出核心数。</p>
     *
     * <p><b>只列 Lv.0 基础栈，不按等级穷举：</b>每个变体只出现一次；JEI 悬停时由
     * {@link #sellValue(ItemStack)} 按该栈自身的等级现算实际售价，所以这里列出的基础栈
     * 显示的就是基础售价，带等级 NBT 的栈则显示对应等级的实际售价。</p>
     */
    public static List<ShopPageRecipe> sellables() {
        List<ItemStack> stacks = new ArrayList<>();
        for (ItemStack variant : allVariants()) {
            if (sellValue(variant) > 0) {
                addIfNew(stacks, variant);
            }
        }
        // 容器示例：核心数写进真实 NBT，玩家能看到耐久条；容量为 0（配置异常）时 sellValue 会是 0，
        // 这种容器其实卖不掉，加了反而误导，所以只在「装上核心后确实可卖」时才补。
        ItemStack vessel = new ItemStack(LibContent.FUSION_VESSEL.get());
        FusionVesselItem.setFusionCount(vessel, DEMO_VESSEL_CORES);
        if (sellValue(vessel) > 0) {
            addIfNew(stacks, vessel);
        }
        return pagesOf(stacks, SELLABLE_MAX_ROWS);
    }

    /**
     * 可强化：全部变体里「能升级」的（封顶等级 &gt; 0）。
     *
     * <p>星辉档（{@code kikaku_ichijin}，封顶等级 0）天然被排除 —— 与工作台一致。</p>
     */
    public static List<ShopPageRecipe> upgradeables() {
        List<ItemStack> stacks = new ArrayList<>();
        for (ItemStack variant : allVariants()) {
            if (decomposable(variant)) {
                addIfNew(stacks, variant);
            }
        }
        return pagesOf(stacks, UPGRADEABLE_MAX_ROWS);
    }

    /**
     * 裂罅揭示：{@link RivenType} 的 8 个类型合成**一页**「未揭秘的裂罅 → 8 个类型的裂罅」。
     *
     * <p>为什么按类型全部列出：揭示的真实产物是「随机类型 + 随机词条」，没法穷举成一条真配方；
     * 列出 8 个类型后玩家能在 JEI 左侧按类型检索，也看得出来「每一种裂罅都能从同一个未揭秘物开出来」。
     * 输入对每个类型都相同，所以只画一次输入槽，8 个类型一起摆在输出网格里。</p>
     *
     * <p>产物必须带变体 NBT：变体 id 形如 {@code riven_pistol}，第二个参数是变体 id 而不是系列名
     * （系列 {@code riven} 是 {@link ItemVariantStacks#build} 的入参，两者别混）。
     * 用 {@code new ItemStack(host)} 造裸栈在 JEI 里是紫黑格，也搜不到。</p>
     *
     * <p>变体数据未就绪时跳过该类型，不抛异常：客户端还没收到变体定义时
     * {@link ItemVariantStacks#of} 返回 {@link ItemStack#EMPTY}（不是 null）。这里直接跳过这一条，
     * 其它类型照常输出 —— 少一格总比整页消失好。</p>
     *
     * <p>不消耗赤毒：揭示在 {@code RivenWorkbenchMenu#reveal} 里是免费的，
     * 所以输入恒为单个未揭秘裂罅，没有货币槽。</p>
     */
    public static List<RivenRevealPageRecipe> rivenReveals() {
        if (RivenHosts.primary() == net.minecraft.world.item.Items.AIR
                || com.xlxyvergil.tcclib.riven.RivenContent.unidentifiedItem() == net.minecraft.world.item.Items.AIR) {
            // 库本身不带裂罅内容：没有扩展注册宿主/未揭秘物品时不展示揭示页
            return List.of();
        }
        List<ItemStack> outputs = new ArrayList<>();
        for (RivenType type : RivenType.values()) {
            ItemStack output = ItemVariantStacks.of(RivenHosts.primary(),
                    RivenData.variantIdFor(type));
            if (output.isEmpty()) {
                continue;
            }
            outputs.add(output);
        }
        List<RivenRevealPageRecipe> recipes = new ArrayList<>();
        for (List<ItemStack> page : paginate(outputs, pageSize())) {
            // 每页都新建输入栈：共享同一个 ItemStack 实例的话，任何一处改动会串到所有条目上。
            recipes.add(new RivenRevealPageRecipe(new ItemStack(com.xlxyvergil.tcclib.riven.RivenContent.unidentifiedItem()), page));
        }
        return List.copyOf(recipes);
    }

    // ------------------------------------------------------------------ 内部

    /** 把一组物品按每页上限切成若干页，每页包成一个 {@link ShopPageRecipe}。 */
    private static List<ShopPageRecipe> pagesOf(List<ItemStack> stacks, int maxRows) {
        // 页大小取「实际需要的行数」与「JEI 允许的行数」的较小值：
        // 装得下就是一页（高度不浪费），装不下就按后者分页。
        int pageSize = COLUMNS * Math.min(rows(), maxRows);
        List<ShopPageRecipe> recipes = new ArrayList<>();
        for (List<ItemStack> page : paginate(stacks, pageSize)) {
            recipes.add(new ShopPageRecipe(page));
        }
        // 诊断：确认「物品数 / 行数 / 页大小 / 页数」四项是否与 JEI 配置一致。
        LOGGER.info("[tcc/jei] 分页: items={}, maxRows={}, rows()={}, maxRecipeGuiHeight={}, pageSize={}, pages={}",
                stacks.size(), maxRows, rows(), maxRecipeGuiHeight(), pageSize, recipes.size());
        return List.copyOf(recipes);
    }

    /**
     * 通用分页：把列表按 {@code pageSize} 切成若干页。
     *
     * <p>每页都用 {@code new ArrayList<>(subList(...))} 复制一份，**不是**返回 subList 视图：
     * 视图会跟着源列表一起变，而源列表在生成过程中还在被修改，JEI 缓存下来的页就会出现
     * 「后来多出来的条目」。空列表返回空的分页列表（零条配方），不是包含一个空页。</p>
     */
    private static <T> List<List<T>> paginate(List<T> items, int pageSize) {
        if (items == null || items.isEmpty() || pageSize <= 0) {
            return List.of();
        }
        List<List<T>> pages = new ArrayList<>((items.size() + pageSize - 1) / pageSize);
        for (int from = 0; from < items.size(); from += pageSize) {
            pages.add(new ArrayList<>(items.subList(from, Math.min(from + pageSize, items.size()))));
        }
        return List.copyOf(pages);
    }

    /**
     * 能不能当内融核心的分解源：可升级改装件。
     *
     * <p>用「{@code WeaponModItem} + 封顶等级 &gt; 0」而不是 {@link FusionUpgradeUtil#isDecomposable}，
     * 原因见类注释：JEI 跑在客户端，标签判定拿不到数据，而枚举来源已经限定在这批宿主里。</p>
     */
    private static boolean decomposable(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (!(stack.getItem() instanceof WeaponModItem)) {
            return false;
        }
        return FusionData.from(stack).isUpgradeable();
    }

    /** 单件能换多少核心；判据与服务端 {@code sellValue} 一致（稀有度 + 等级公式）。 */
    private static int coreValue(ItemStack stack) {
        if (!decomposable(stack)) {
            return 0;
        }
        FusionData data = FusionData.from(stack);
        return Math.max(0, FusionUpgradeUtil.getDecompositionOutput(data.rarity(), data.level()));
    }

    /**
     * JEI 出售页单件展示的实际售价（内融核心）：卡牌按传入栈自身的稀有度与融合等级现算，
     * Lv.0 即基础售价；内融容器按内部核心数计价。与服务端 {@link FusionUpgradeUtil#sellValue(ItemStack)}
     * 同口径，卡牌仍走 {@link #coreValue} 以避开客户端不可靠的物品标签判定。
     */
    static int sellValue(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        if (stack.getItem() instanceof FusionVesselItem) {
            return Math.max(0, FusionVesselItem.getFusionCount(stack));
        }
        return coreValue(stack);
    }

    /**
     * 全部宿主 × 全部变体栈。
     *
     * <p>变体定义由数据包同步到客户端；未就绪时 {@link ItemVariantStacks#build} 返回空表，
     * 这里得到的就是空列表（不会 NPE）。宿主的注册名拿不到时跳过该宿主而非中断整轮
     * —— 一个物品的 id 异常不该让整页消失。</p>
     */
    private static List<ItemStack> allVariants() {
        List<ItemStack> variants = new ArrayList<>();
        for (RegistryObject<Item> host : LibContent.ordered()) {
            Item item = host.get();
            ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
            if (id == null) {
                continue;
            }
            // 第二个参数是「系列」= 变体 JSON 里的 series 原值，即宿主物品的注册名路径。
            variants.addAll(ItemVariantStacks.build(item, id.getPath()));
        }
        return variants;
    }

    /** 按「物品 + NBT 全等」判断是否已收录（变体 id、等级、词条都算 NBT）。 */
    private static void addIfNew(List<ItemStack> seen, ItemStack candidate) {
        if (candidate.isEmpty()) {
            return;
        }
        for (ItemStack existing : seen) {
            if (ItemStack.isSameItemSameTags(existing, candidate)) {
                return;
            }
        }
        seen.add(candidate);
    }

    /** 购买条目的去重：同商品 + 同单价才算重复（同商品不同价是两条独立交易）。 */
    private static boolean alreadySeen(List<ItemStack> seenResults, List<Integer> seenCounts,
                                       ItemStack result, int currencyCount) {
        for (int i = 0; i < seenResults.size(); i++) {
            if (seenCounts.get(i) == currencyCount && ItemStack.isSameItemSameTags(seenResults.get(i), result)) {
                return true;
            }
        }
        seenResults.add(result);
        seenCounts.add(currencyCount);
        return false;
    }
}
