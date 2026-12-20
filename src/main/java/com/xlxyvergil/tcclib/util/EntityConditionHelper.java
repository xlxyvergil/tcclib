package com.xlxyvergil.tcclib.util;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 实体条件（实体键 / NBT 过滤）的统一判定入口。
 */
public final class EntityConditionHelper {

    /**
     * 1.20.1 的四个「特殊」生物类型在 1.21.1 里对应的原版实体类型标签。
     *
     * <p>1.21.1 删掉了 {@code MobType} 枚举与 {@code LivingEntity#getMobType()}，原版改用它自己的
     * {@code #minecraft:undead} / {@code #minecraft:arthropod} / {@code #minecraft:illager} /
     * {@code #minecraft:aquatic} 四个实体类型标签做同类判定（亡灵杀手等附魔用的也是标签）。
     * 这里按标签复刻，语义与旧 {@code MobType} 一致。</p>
     */
    private static final List<TagKey<EntityType<?>>> VANILLA_MOB_TYPE_TAGS = List.of(
        EntityTypeTags.UNDEAD, EntityTypeTags.ARTHROPOD, EntityTypeTags.ILLAGER, EntityTypeTags.AQUATIC);

    private EntityConditionHelper() {
    }

    /**
     * 判断实体是否匹配指定实体键：* 匹配任意实体；#undead 等按原版实体类型标签判定（对应 1.20.1 的 MobType）；
     * #namespace:tag 匹配实体类型 tag；其它值精确匹配实体类型 ID。
     */
    public static boolean matchesEntityKey(String entityKey, Entity entity) {
        if (entityKey == null || entityKey.isEmpty() || entity == null) return false;
        if ("*".equals(entityKey)) return true;
        if (entityKey.startsWith("#")) {
            String tagStr = entityKey.substring(1);
            // 原版生物类型名（undead / arthropod / illager / water / undefined）：用原版标签硬编码判定，
            // 与原版亡灵杀手等附魔语义一致。
            TagKey<EntityType<?>> mobTypeTag = parseVanillaMobTypeTag(tagStr);
            if (mobTypeTag != null) {
                return entity.getType().is(mobTypeTag);
            }
            // undefined 在 1.20.1 表示「不属于上述四种」的生命体；1.21.1 没有对应标签，按排除法复刻。
            if (isUndefinedMobType(tagStr)) {
                if (!(entity instanceof LivingEntity)) {
                    return false;
                }
                for (TagKey<EntityType<?>> tag : VANILLA_MOB_TYPE_TAGS) {
                    if (entity.getType().is(tag)) {
                        return false;
                    }
                }
                return true;
            }
            // 非原版生物类型名称按实体类型 tag 处理（如 #minecraft:skeletons、#namespace:entity_type）。
            ResourceLocation tagId = ResourceLocation.tryParse(tagStr);
            if (tagId == null) return false;
            TagKey<EntityType<?>> tag = TagKey.create(Registries.ENTITY_TYPE, tagId);
            return entity.getType().is(tag);
        }
        String entityTypeKey = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
        return entityTypeKey.equals(entityKey);
    }

    /**
     * 解析原版生物类型名（大小写不敏感，支持 {@code undead} / {@code minecraft:undead} 两种写法）
     * 对应的实体类型标签；{@code undefined} 与非原版名称返回 null，交由调用方继续处理。
     */
    @Nullable
    private static TagKey<EntityType<?>> parseVanillaMobTypeTag(String name) {
        if (name == null) return null;
        switch (name.toLowerCase()) {
            case "undead":
            case "minecraft:undead":
                return EntityTypeTags.UNDEAD;
            case "arthropod":
            case "minecraft:arthropod":
                return EntityTypeTags.ARTHROPOD;
            case "illager":
            case "minecraft:illager":
                return EntityTypeTags.ILLAGER;
            case "water":
            case "minecraft:water":
                return EntityTypeTags.AQUATIC;
            default:
                return null;
        }
    }

    /** {@code undefined} 在 1.20.1 表示「不属于 undead/arthropod/illager/water 的生命体」。 */
    private static boolean isUndefinedMobType(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase();
        return "undefined".equals(lower) || "minecraft:undefined".equals(lower);
    }

    /**
     * 把 NBT 过滤串转成便于阅读的展示文本。
     * <p>P1b：展示文案（true/false 简写形式）属工具提示改造范围，当前仍由内容模组侧本地化键提供。</p>
     */
    public static String formatNbtFilterForDisplay(@Nullable String nbtFilter) {
        if (nbtFilter == null || nbtFilter.isEmpty()) {
            return "";
        }
        String[] conditions = nbtFilter.split(",");
        StringBuilder sb = new StringBuilder();
        for (String condition : conditions) {
            String[] kv = condition.split("=", 2);
            if (kv.length != 2) {
                continue;
            }
            String key = kv[0].trim();
            String expectedValue = kv[1].trim();
            String token;
            if ("true".equals(expectedValue)) {
                token = simplifyKey(key);
            } else if ("false".equals(expectedValue)) {
                token = "!" + simplifyKey(key);
            } else {
                token = stripQuotes(expectedValue);
            }
            if (token.isEmpty()) {
                continue;
            }
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(token);
        }
        return sb.toString();
    }

    public static boolean matchesNbtFilter(LivingEntity entity, @Nullable String nbtFilter) {
        if (nbtFilter == null || nbtFilter.isEmpty()) return true;
        CompoundTag data = entity.getPersistentData();
        String[] conditions = nbtFilter.split(",");
        for (String condition : conditions) {
            String[] kv = condition.split("=", 2);
            if (kv.length != 2) continue;
            String key = kv[0].trim();
            String expectedValue = kv[1].trim();
            if (!data.contains(key)) return false;
            if ("true".equals(expectedValue)) {
                if (!data.getBoolean(key)) return false;
            } else if ("false".equals(expectedValue)) {
                if (data.getBoolean(key)) return false;
            } else {
                if (!expectedValue.equals(data.getString(key))) return false;
            }
        }
        return true;
    }

    public static boolean matchesNbtFilters(LivingEntity entity, @Nullable List<String> nbtFilters) {
        if (nbtFilters == null || nbtFilters.isEmpty()) {
            return true;
        }
        return matchesNbtFilter(entity, String.join(",", nbtFilters));
    }

    public static String getMatchKey(String entityId, @Nullable String nbtFilter) {
        if (nbtFilter == null || nbtFilter.isEmpty()) return entityId;
        return entityId + "[" + nbtFilter + "]";
    }

    public static String getMatchKey(String entityId, @Nullable List<String> nbtFilters) {
        if (nbtFilters == null || nbtFilters.isEmpty()) {
            return entityId;
        }
        return entityId + "[" + String.join(",", nbtFilters) + "]";
    }

    public static String getBaseEntityId(String key) {
        int bracketIdx = key.indexOf('[');
        return bracketIdx > 0 ? key.substring(0, bracketIdx) : key;
    }

    public static String extractNbtFilter(String key) {
        int bracketIdx = key.indexOf('[');
        return bracketIdx > 0 ? key.substring(bracketIdx + 1, key.length() - 1) : "";
    }

    private static String simplifyKey(String key) {
        int idx = key.lastIndexOf('.');
        String v = idx >= 0 ? key.substring(idx + 1) : key;
        return v.trim();
    }

    private static String stripQuotes(String value) {
        String v = value.trim();
        if (v.length() >= 2 && ((v.startsWith("\"") && v.endsWith("\"")) || (v.startsWith("'") && v.endsWith("'")))) {
            return v.substring(1, v.length() - 1);
        }
        return v;
    }
}
