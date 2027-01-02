package com.xlxyvergil.xlvlib.weapon;

import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModDefinitionParser;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 改装件定义的薄门面：登记并持有 XLVLib 的通用物品变体数据源（目录 {@value #DIRECTORY}）。
 *
 * <p>{@link #init()} 由 {@code Xlvlib} 构造器立即调用（早于数据包加载与登录同步）。
 * {@code WeaponModItem.definitionOf} 直接用 {@link ItemVariantDatapackSource#get}，
 * 源未登记时返回 {@code null} 也不会出错。</p>
 */
public final class WeaponModDefinitions {

    public static final String DIRECTORY = "weapon_mods";

    private static volatile ItemVariantDatapackSource source;

    private WeaponModDefinitions() {
    }

    /** 登记 XLVLib 的通用变体源（幂等）。 */
    public static void init() {
        if (source == null) {
            synchronized (WeaponModDefinitions.class) {
                if (source == null) {
                    source = ItemVariantDatapackSource.register(
                            new ItemVariantDatapackSource(DIRECTORY, WeaponModDefinitionParser::parse));
                }
            }
        }
    }

    /** XLVLib 的变体源实例（懒初始化）。 */
    public static ItemVariantDatapackSource source() {
        if (source == null) {
            init();
        }
        return source;
    }

    @Nullable
    public static ItemVariantDefinition get(@Nullable ResourceLocation id) {
        return source().find(id);
    }

    public static List<ItemVariantDefinition> bySeries(String series) {
        return source().series(series);
    }
}
