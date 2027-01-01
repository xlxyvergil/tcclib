package com.xlxyvergil.xlvlib.weapon;

import com.google.gson.JsonObject;
import com.xlxyvergil.xlvlib.riven.RivenTypeDefinition;
import com.xlxyvergil.xlvlib.weapon.api.WeaponKind;
import com.xlxyvergil.xlvlib.weapon.api.WeaponRestriction;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Fail-closed interpretation of the built-in weapon type IDs in a weapon definition. */
public final class WeaponTypeRestriction {
    private static final Set<String> GUN_TYPES = Set.of("pistol", "rifle", "shotgun", "sniper", "smg", "mg", "rpg");
    private static final Set<String> BUILTINS = Set.of("any", "gun", "pistol", "rifle", "shotgun", "sniper", "smg", "mg", "rpg", "melee", "bow");
    private static final ResourceLocation PARSE_ID = ResourceLocation.tryParse("xlvlib:restriction");

    private WeaponTypeRestriction() { }

    /** Null raw data or malformed/unknown restrictions never become unrestricted. */
    public static RivenTypeDefinition parse(JsonObject raw) {
        if (raw == null) return null;
        try {
            JsonObject restrictionOnly = new JsonObject();
            if (raw.has("weapon_types")) restrictionOnly.add("weapon_types", raw.get("weapon_types"));
            RivenTypeDefinition spec = RivenTypeDefinition.parse(PARSE_ID, restrictionOnly);
            for (ResourceLocation id : spec.weaponKinds()) {
                if (!WeaponTypes.known(id)) return null;
            }
            return spec;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    public static WeaponRestriction restriction(RivenTypeDefinition spec) {
        if (spec == null) return kind -> false;
        if (spec.unrestricted()) return WeaponRestriction.any();
        List<ResourceLocation> kinds = spec.weaponKinds();
        if (kinds == null || kinds.isEmpty()) return kind -> false;
        boolean allBuiltin = true;
        boolean hasAny = false;
        boolean hasGun = false;
        boolean hasMelee = false;
        boolean hasBow = false;
        List<String> gunTypes = new ArrayList<>();
        for (ResourceLocation id : kinds) {
            if (id == null || !id.getNamespace().equals("xlvlib") || !BUILTINS.contains(id.getPath())) {
                allBuiltin = false;
                continue;
            }
            String path = id.getPath();
            if (path.equals("any")) hasAny = true;
            else if (path.equals("gun")) hasGun = true;
            else if (path.equals("melee")) hasMelee = true;
            else if (path.equals("bow")) hasBow = true;
            else if (GUN_TYPES.contains(path)) gunTypes.add(path);
            else allBuiltin = false;
        }
        // 数据驱动的自定义武器类型需要实际物品栈才能判定，保留宽松画像，由安装校验最终判定。
        if (!allBuiltin) return kind -> kind != null;
        if (hasAny) return WeaponRestriction.any();
        if (hasGun && !hasMelee && !hasBow && gunTypes.isEmpty()) return WeaponRestriction.gunOnly();
        if (!hasGun && !hasMelee && !hasBow && !gunTypes.isEmpty() && gunTypes.size() == kinds.size()) {
            return WeaponRestriction.gunTypes(new LinkedHashSet<>(gunTypes));
        }
        if (hasMelee && !hasGun && !hasBow && gunTypes.isEmpty() && kinds.size() == 1) {
            return WeaponRestriction.meleeOnly();
        }
        if (hasBow && !hasGun && !hasMelee && gunTypes.isEmpty() && kinds.size() == 1) {
            return WeaponRestriction.bowOnly();
        }
        return kind -> kind != null;
    }

    public static boolean matchesWeapon(RivenTypeDefinition spec, net.minecraft.world.item.ItemStack stack, WeaponKind kind) {
        if (spec == null || kind == null) return false;
        if (spec.unrestricted()) return true;
        for (ResourceLocation id : spec.weaponKinds()) {
            if (!WeaponTypes.known(id)) return false;
        }
        for (ResourceLocation id : spec.weaponKinds()) {
            if (WeaponTypes.matches(id, stack, kind)) return true;
        }
        return false;
    }

    public static boolean matches(RivenTypeDefinition spec, WeaponKind kind) {
        if (spec == null || kind == null) return false;
        if (spec.unrestricted()) return true;
        for (ResourceLocation id : spec.weaponKinds()) {
            if (!id.getNamespace().equals("xlvlib") || !BUILTINS.contains(id.getPath())) continue;
            String type = id.getPath();
            if (type.equals("any") || type.equals("gun") && kind.isGun()
                    || type.equals("melee") && kind.isMelee() || type.equals("bow") && kind.isBow()
                    || GUN_TYPES.contains(type) && kind.isGun() && type.equals(kind.gunType())) return true;
        }
        return false;
    }

    /** Actual gun modes must be a nonempty subset of the declared allowed modes. */
    public static boolean acceptsModes(RivenTypeDefinition spec, boolean gun, Set<String> actual) {
        if (spec == null) return false;
        if (spec.fireModes().isEmpty()) return true;
        return gun && actual != null && !actual.isEmpty() && spec.fireModes().containsAll(actual);
    }
}
