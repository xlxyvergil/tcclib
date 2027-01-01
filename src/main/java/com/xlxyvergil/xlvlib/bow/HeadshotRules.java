package com.xlxyvergil.xlvlib.bow;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.xlvlib.Xlvlib;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * Server-side headshot / weak-point rules for the bow engine, evaluated on the reconstructed arrow
 * entry point by {@link BowImpact}. Rules are data-driven and may be extended by server data packs
 * under {@code data/<namespace>/xlvlib_headshot/<path>.json}; the library ships baseline rules for
 * vanilla mobs plus the multipart weak points of {@code twilightforest:hydra} and
 * {@code minecraft:ender_dragon}.
 *
 * <p>Evaluation order:</p>
 * <ol>
 *   <li>If the hit target is a {@link PartEntity}, only the built-in part heuristic and the
 *       configured part selectors for the parent entity type (falling back to the part's own
 *       entity type) can make it a weak point. A part that matches neither is never a weak point,
 *       even when it sits in the top third of the parent. {@code head_ranges} never apply to
 *       parts.</li>
 *   <li>Otherwise, if a rule for the target's entity type provides a non-empty
 *       {@code head_ranges} list, the hit point must fall inside one of the configured boxes in
 *       that box's coordinate space: {@code aabb} (the default) boxes are normalized [0, 1]
 *       fractions of the entity's real bounding box, while {@code local} boxes are block offsets
 *       relative to the entity's feet position, rotated around Y by the entity's yaw so +Z is the
 *       body facing direction. A miss is not a weak point (the rule overrides the fallbacks
 *       below).</li>
 *   <li>Otherwise, when the target's real collision box is smaller than 1 x 1 x 1 block (its
 *       largest dimension is below 1.0 blocks), the hardcoded small-hitbox rule applies: the whole
 *       collision box is a weak point, so every hit on the target counts as a headshot. This keeps
 *       the weak-point region on the model instead of a thin strip on top of a tiny box.</li>
 *   <li>Otherwise the generic rule applies: the upper third of the entity's collision box is a
 *       weak point ({@code hitY - box.minY >= box.height * 2/3}).</li>
 * </ol>
 *
 * <p><b>Server classification vs. client debug view.</b> The authoritative table for gameplay is
 * the local {@code rules} map: the server loads it from the built-in files plus any enabled data
 * packs and atomically replaces it on every reload. {@link #isHeadshot(Entity, Vec3)} reads only
 * that local table. A remote client cannot read the server's data packs, so the server also sends
 * a canonical snapshot of its effective table to each player on join and on {@code /reload}:
 * {@link #exportRawForSync()} builds the payload, {@link #applySyncedRules(Map)} validates and
 * stores it. That snapshot lives separately in {@code syncedRules} and is consulted only by the
 * client debug view methods ({@link #displayRanges(Entity)}, {@link #hasConfiguredRanges(Entity)},
 * {@link #isWeakPointPart(PartEntity)}, {@link #isWholeBoxWeakPoint(Entity)}): when a snapshot is present, including a valid empty
 * table, it takes precedence over the local table for drawing, while
 * {@link #clearSyncedRules()} removes it on disconnect so the debug view falls back to the local
 * table until a new snapshot arrives. The synced snapshot never influences classification.
 */
@EventBusSubscriber(modid = "xlvlib")
public final class HeadshotRules {
    /** Server data pack directory scanned for headshot rule files. */
    public static final String DIRECTORY = "xlvlib_headshot";

    private static final Set<String> ROOT_KEYS = Set.of("entity", "parts", "head_ranges");
    private static final Set<String> PART_KEYS = Set.of("names", "classes", "indices");
    private static final Set<String> RANGE_KEYS = Set.of("min", "max", "space");
    /** Maximum absolute coordinate of a local-space box corner, in blocks. */
    private static final double LOCAL_BOUND = 64.0D;

    /** Compact Gson writer for canonical sync JSON; identical output on server and client. */
    private static final Gson SYNC_GSON = new Gson();

    /** Reload listener exposing the server data pack rules; replaced atomically on every reload. */
    public static final Listener LISTENER = new Listener();

    /** Immutable local rule table keyed by entity type registry id; the only table used for classification. */
    private static volatile Map<ResourceLocation, EntityRule> rules = Map.of();

    /**
     * Immutable snapshot of the server's effective rule table received over the network, consulted
     * only by the client debug view. {@code null} means no server snapshot is present and the debug
     * view falls back to {@link #rules}; a non-null map (including an empty one) is authoritative
     * for the debug view. Never read by {@link #isHeadshot(Entity, Vec3)}.
     */
    private static volatile Map<ResourceLocation, EntityRule> syncedRules = null;

    /** Generic fallback weak-point region: the upper third of the entity's real bounding box. */
    private static final HeadRange GENERIC_UPPER_THIRD =
            new HeadRange(Space.AABB, 0.0D, 2.0D / 3.0D, 0.0D, 1.0D, 1.0D, 1.0D);

    /** Largest real collision-box dimension still treated as a sub-block hitbox, in blocks. */
    static final double SMALL_HITBOX_LIMIT = 1.0D;

    /** Immutable singleton list for the generic upper-third fallback. */
    private static final List<HeadRange> GENERIC_UPPER_THIRD_RANGES = List.of(GENERIC_UPPER_THIRD);

    /** Hardcoded small-hitbox weak point: the whole real collision box, normalized on every axis. */
    private static final HeadRange WHOLE_BOX =
            new HeadRange(Space.AABB, 0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);

    /** Immutable singleton list for the small-hitbox whole-box rule. */
    private static final List<HeadRange> WHOLE_BOX_RANGES = List.of(WHOLE_BOX);

    /** Cached reflective lookup of the public part name field per part class hierarchy. */
    private static final ClassValue<NameAccessor> NAME_ACCESSORS = new ClassValue<NameAccessor>() {
        @Override
        protected NameAccessor computeValue(Class<?> type) {
            return NameAccessor.find(type);
        }
    };

    private HeadshotRules() { }

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(LISTENER);
    }

    // ------------------------------------------------------------------ evaluation

    /**
     * Classifies an arrow hit on the server. {@code hitPoint} is the reconstructed world-space entry
     * point; the bounding box used for range normalization is always the target's real collision
     * box, never the inflated box used to clip the projectile segment. Classification always uses
     * the server's local rule table; the synced client debug snapshot is never consulted here.
     * Configured {@code head_ranges} override the fallbacks; without them a sub-block collision box
     * (largest dimension below 1.0 blocks) is a whole-box weak point, and only larger boxes fall
     * back to the upper third.
     */
    public static boolean isHeadshot(Entity target, Vec3 hitPoint) {
        if (target == null || hitPoint == null) return false;
        Map<ResourceLocation, EntityRule> snapshot = rules;
        if (target instanceof PartEntity<?> part) {
            return isPartWeakPoint(part, hitPoint, snapshot);
        }
        EntityRule rule = snapshot.get(registryId(target));
        AABB box = target.getBoundingBox();
        if (rule != null && !rule.headRanges().isEmpty()) {
            return insideAnyRange(rule.headRanges(), box, target, hitPoint);
        }
        if (isSmallHitbox(box)) return insideAnyRange(WHOLE_BOX_RANGES, box, target, hitPoint);
        return inGenericUpperThird(box, hitPoint);
    }

    // ------------------------------------------------------------------ client debug view

    /**
     * Read-only view of the boxes that decide headshots for {@code target}, used by the client
     * hitbox debug overlay. The result mirrors {@link #isHeadshot(Entity, Vec3)} without
     * evaluating a hit point and has no effect on classification. The rule table is the synced
     * server snapshot when one is present, otherwise the local rule table:
     * <ul>
     *   <li>for a {@link PartEntity} the list is always empty, because parts are classified by
     *       {@link #isWeakPointPart(PartEntity)} and never by {@code head_ranges};</li>
     *   <li>for any other entity whose rule has a non-empty {@code head_ranges} list, the
     *       configured ranges in their declared order and coordinate spaces;</li>
     *   <li>otherwise, when the real collision box is smaller than 1 x 1 x 1 block (largest
     *       dimension below 1.0 blocks), a single normalized {@code aabb} range covering the whole
     *       real bounding box: {@code [0, 0, 0]} to {@code [1, 1, 1]};</li>
     *   <li>otherwise a single generic normalized {@code aabb} range covering the upper third of
     *       the real bounding box: {@code [0, 2/3, 0]} to {@code [1, 1, 1]}.</li>
     * </ul>
     * The returned list is immutable. The debug overlay ignores the parent box of multipart
     * entities and marks weak-point parts through {@link #isWeakPointPart(PartEntity)} instead.
     */
    public static List<HeadRange> displayRanges(Entity target) {
        if (target == null || target instanceof PartEntity<?>) return List.of();
        Map<ResourceLocation, EntityRule> snapshot = debugSnapshot();
        EntityRule rule = snapshot.get(registryId(target));
        if (rule != null && !rule.headRanges().isEmpty()) return rule.headRanges();
        return fallbackRanges(target.getBoundingBox());
    }

    /**
     * Whether {@code target} is a non-part entity with an explicit, non-empty {@code head_ranges}
     * configuration. The debug overlay uses this to draw the fallback region (whole box for a
     * sub-block hitbox, otherwise the upper third) only for living entities, plus non-living
     * entities that carry configured ranges. Reads the synced server
     * snapshot when one is present, otherwise the local rule table.
     */
    public static boolean hasConfiguredRanges(Entity target) {
        if (target == null || target instanceof PartEntity<?>) return false;
        EntityRule rule = debugSnapshot().get(registryId(target));
        return rule != null && !rule.headRanges().isEmpty();
    }

    /**
     * Fallback weak-point ranges used when no {@code head_ranges} are configured: the whole box
     * for a sub-block hitbox, otherwise the generic upper third.
     */
    static List<HeadRange> fallbackRanges(AABB box) {
        return isSmallHitbox(box) ? WHOLE_BOX_RANGES : GENERIC_UPPER_THIRD_RANGES;
    }

    /**
     * Hardcoded small-hitbox rule: true when every dimension of the real collision box is below
     * 1.0 blocks, so the whole box is a single weak point.
     */
    static boolean isSmallHitbox(AABB box) {
        if (box == null) return false;
        double largest = Math.max(box.getXsize(), Math.max(box.getYsize(), box.getZsize()));
        return largest < SMALL_HITBOX_LIMIT;
    }

    /**
     * Public read-only classification of a multipart part for the client debug overlay: true when
     * the part is a weak point by the built-in part heuristic or by the current datapack part
     * selectors of the debug snapshot (the synced server snapshot when present, otherwise the
     * local rule table). Equivalent to the part branch of {@link #isHeadshot(Entity, Vec3)} and
     * independent of any hit position.
     */
    public static boolean isWeakPointPart(PartEntity<?> part) {
        if (part == null) return false;
        return isPartWeakPoint(part, Vec3.ZERO, debugSnapshot());
    }

    /**
     * Whether the vanilla F3+B entity box should be recolored yellow because the whole real
     * collision box is the weak point (the small-hitbox whole-box rule or a configured
     * {@code head_ranges} entry covering the entire normalized box). Part entities, multipart
     * parents and non-living entities without configured ranges return false; partial weak
     * regions (generic upper third, local head boxes, partial aabb ranges) stay with the client
     * overlay. Reads the debug snapshot exactly like {@link #displayRanges(Entity)}.
     */
    public static boolean isWholeBoxWeakPoint(Entity target) {
        if (target == null || target instanceof PartEntity<?> || target.isMultipartEntity()) return false;
        EntityRule rule = debugSnapshot().get(registryId(target));
        boolean configured = rule != null && !rule.headRanges().isEmpty();
        if (!configured && !(target instanceof LivingEntity)) return false;
        List<HeadRange> ranges = configured ? rule.headRanges() : fallbackRanges(target.getBoundingBox());
        return coversWholeBox(ranges);
    }

    /** True when {@code ranges} is exactly one normalized {@code aabb} range spanning the whole box. */
    static boolean coversWholeBox(List<HeadRange> ranges) {
        if (ranges == null || ranges.size() != 1) return false;
        HeadRange range = ranges.get(0);
        return range != null
                && range.space() == Space.AABB
                && range.minX() == 0.0D && range.minY() == 0.0D && range.minZ() == 0.0D
                && range.maxX() == 1.0D && range.maxY() == 1.0D && range.maxZ() == 1.0D;
    }

    /** Rule table for the client debug view: synced server snapshot when present, else local rules. */
    private static Map<ResourceLocation, EntityRule> debugSnapshot() {
        Map<ResourceLocation, EntityRule> synced = syncedRules;
        return synced != null ? synced : rules;
    }

    private static boolean isPartWeakPoint(PartEntity<?> part, Vec3 hitPoint, Map<ResourceLocation, EntityRule> snapshot) {
        String partName = extractPartName(part);
        if (containsWeakToken(partName) || containsWeakToken(part.getClass().getSimpleName())) {
            return true;
        }
        if (snapshot.isEmpty()) return false;
        Entity parent = part.getParent();
        ResourceLocation parentId = registryId(parent);
        if (parentId != null) {
            EntityRule rule = snapshot.get(parentId);
            if (rule != null && matchesPartSelectors(rule, part, partName, parent)) return true;
        }
        // Parts that are registered as their own entity type can also be addressed directly.
        ResourceLocation partId = registryId(part);
        if (partId != null && !partId.equals(parentId)) {
            EntityRule rule = snapshot.get(partId);
            if (rule != null && matchesPartSelectors(rule, part, partName, parent)) return true;
        }
        return false;
    }

    private static boolean matchesPartSelectors(EntityRule rule, PartEntity<?> part, String partName, Entity parent) {
        if (partName != null && rule.partNames().contains(partName.toLowerCase(Locale.ROOT))) return true;
        if (!rule.partClasses().isEmpty()) {
            for (Class<?> type = part.getClass(); type != null; type = type.getSuperclass()) {
                if (rule.partClasses().contains(type.getName())) return true;
            }
        }
        if (!rule.partIndices().isEmpty() && parent != null) {
            PartEntity<?>[] parts = parent.getParts();
            if (parts != null) {
                for (int index : rule.partIndices()) {
                    if (index >= 0 && index < parts.length && parts[index] == part) return true;
                }
            }
        }
        return false;
    }

    /** Built-in heuristic: the part name or the part class simple name mentions head or core. */
    private static boolean containsWeakToken(String text) {
        if (text == null || text.isEmpty()) return false;
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.contains("head") || lower.contains("core");
    }

    private static boolean insideAnyRange(List<HeadRange> ranges, AABB box, Entity target, Vec3 hitPoint) {
        double fx = Double.NaN;
        double fy = Double.NaN;
        double fz = Double.NaN;
        boolean fractionsReady = false;
        double[] local = null;
        for (HeadRange range : ranges) {
            if (range.space() == Space.LOCAL) {
                if (local == null) local = toLocal(target, hitPoint);
                if (local[0] >= range.minX() && local[0] <= range.maxX()
                        && local[1] >= range.minY() && local[1] <= range.maxY()
                        && local[2] >= range.minZ() && local[2] <= range.maxZ()) {
                    return true;
                }
                continue;
            }
            if (box == null) continue;
            if (!fractionsReady) {
                fractionsReady = true;
                fx = fraction(hitPoint.x, box.minX, box.maxX);
                fy = fraction(hitPoint.y, box.minY, box.maxY);
                fz = fraction(hitPoint.z, box.minZ, box.maxZ);
            }
            if (Double.isNaN(fx) || Double.isNaN(fy) || Double.isNaN(fz)) continue;
            if (fx >= range.minX() && fx <= range.maxX()
                    && fy >= range.minY() && fy <= range.maxY()
                    && fz >= range.minZ() && fz <= range.maxZ()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Converts a world-space hit point into the entity's local block frame: origin at
     * {@code entity.position()} (feet center), +Y up, +Z along the body facing direction (yaw 0
     * faces +Z) and +X to the body's side. The world offset is rotated around Y by the entity's
     * yaw ({@code getYRot()}).
     */
    private static double[] toLocal(Entity target, Vec3 hitPoint) {
        double dx = hitPoint.x - target.getX();
        double dy = hitPoint.y - target.getY();
        double dz = hitPoint.z - target.getZ();
        double yaw = Math.toRadians(target.getYRot());
        double cos = Math.cos(yaw);
        double sin = Math.sin(yaw);
        return new double[] {
            dx * cos + dz * sin,
            dy,
            -dx * sin + dz * cos
        };
    }

    /** Normalizes a world coordinate into [0, 1] along one axis of the entity's collision box. */
    private static double fraction(double value, double min, double max) {
        if (!Double.isFinite(value)) return Double.NaN;
        double size = max - min;
        if (!(size > 0.0D)) return value <= min ? 0.0D : 1.0D;
        double normalized = (value - min) / size;
        if (normalized < 0.0D) return 0.0D;
        return Math.min(normalized, 1.0D);
    }

    private static boolean inGenericUpperThird(AABB box, Vec3 hitPoint) {
        if (box == null) return false;
        double relativeY = hitPoint.y - box.minY;
        return relativeY >= box.getYsize() * (2.0D / 3.0D);
    }

    private static ResourceLocation registryId(Entity entity) {
        if (entity == null) return null;
        try {
            EntityType<?> type = entity.getType();
            return type == null ? null : BuiltInRegistries.ENTITY_TYPE.getKey(type);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    // ------------------------------------------------------------------ part name reflection

    private static String extractPartName(PartEntity<?> part) {
        return NAME_ACCESSORS.get(part.getClass()).read(part);
    }

    /** Package-private test hook: the reflected field that supplies the part name, or null. */
    static Field partNameField(Class<?> type) {
        return NAME_ACCESSORS.get(type).field();
    }

    /**
     * Reads the part's declared public instance String field {@code name} or {@code partName} from
     * the most derived class that declares one. Vanilla part classes run with SRG field names on
     * Forge production servers (the ender dragon part name field is {@code f_31011_} there, not
     * {@code name}), so when no named field exists the part class falls back to its single public
     * non-static String instance field (ambiguous classes with several such fields yield no name).
     * Parts without any such field have no extracted name; only their class simple name is used by
     * the heuristic then.
     */
    private record NameAccessor(Field field) {
        static NameAccessor find(Class<?> type) {
            for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
                Field candidate = null;
                for (Field declared : current.getDeclaredFields()) {
                    if (declared.getType() != String.class) continue;
                    int modifiers = declared.getModifiers();
                    if (!Modifier.isPublic(modifiers) || Modifier.isStatic(modifiers) || declared.isSynthetic()) continue;
                    if ("name".equals(declared.getName())) {
                        candidate = declared;
                        break;
                    }
                    if ("partName".equals(declared.getName())) candidate = declared;
                }
                if (candidate != null) {
                    return accessor(candidate);
                }
            }
            Field singleStringField = singleStringField(type);
            return singleStringField == null ? new NameAccessor(null) : accessor(singleStringField);
        }

        private static NameAccessor accessor(Field field) {
            try {
                field.trySetAccessible();
            } catch (RuntimeException ignored) {
                // Public access through Field#get still works when the declaring class is public.
            }
            return new NameAccessor(field);
        }

        /**
         * Production fallback for vanilla part classes whose field names are SRG-obfuscated
         * ({@code EnderDragonPart.name} runs as {@code f_31011_}): the first class in the hierarchy
         * that declares public non-static String instance fields yields its field only when there
         * is exactly one, otherwise nothing is guessed.
         */
        private static Field singleStringField(Class<?> type) {
            for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
                Field found = null;
                for (Field declared : current.getDeclaredFields()) {
                    if (declared.getType() != String.class) continue;
                    int modifiers = declared.getModifiers();
                    if (!Modifier.isPublic(modifiers) || Modifier.isStatic(modifiers) || declared.isSynthetic()) continue;
                    if (found != null) return null;
                    found = declared;
                }
                if (found != null) return found;
            }
            return null;
        }

        String read(Entity part) {
            if (field == null) return null;
            try {
                Object value = field.get(part);
                return value instanceof String text ? text : null;
            } catch (ReflectiveOperationException | RuntimeException ex) {
                return null;
            }
        }
    }

    // ------------------------------------------------------------------ datapack parsing

    /** Coordinate space of a {@link HeadRange}. */
    public enum Space {
        /** Normalized [0, 1] fractions of the entity's actual bounding box. */
        AABB,
        /** Block offsets relative to the entity's feet center, yaw-rotated so +Z is body forward. */
        LOCAL
    }

    /**
     * Immutable closed axis-aligned box (bounds inclusive). AABB ranges are normalized
     * bounding-box fractions in [0, 1]; LOCAL ranges are block coordinates relative to the
     * entity's position, with +Y up, +Z along the body facing direction and +X to the side.
     */
    public record HeadRange(Space space, double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        /** Backward-compatible constructor for a normalized ({@link Space#AABB}) range. */
        public HeadRange(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
            this(Space.AABB, minX, minY, minZ, maxX, maxY, maxZ);
        }
    }

    /** Merged selectors and ranges for one entity type; every list keeps deterministic order. */
    public record EntityRule(List<String> partNames, List<String> partClasses, List<Integer> partIndices,
                             List<HeadRange> headRanges) {
        public EntityRule {
            partNames = List.copyOf(partNames);
            partClasses = List.copyOf(partClasses);
            partIndices = List.copyOf(partIndices);
            headRanges = List.copyOf(headRanges);
        }
    }

    record ParsedRule(ResourceLocation entity, EntityRule rule) { }

    /**
     * Validates one rule file strictly. Any unknown key, wrong type or out-of-range value rejects
     * the whole file through {@link IllegalArgumentException} carrying the reason.
     */
    static ParsedRule parse(JsonElement rootElement) {
        if (rootElement == null || !rootElement.isJsonObject()) {
            throw new IllegalArgumentException("rule root must be a JSON object");
        }
        JsonObject root = rootElement.getAsJsonObject();
        requireOnlyKeys(root, ROOT_KEYS, "rule");
        if (!root.has("entity")) throw new IllegalArgumentException("missing required field 'entity'");
        String entityText = requireString(root.get("entity"), "entity");
        ResourceLocation entity;
        try {
            entity = ResourceLocation.tryParse(entityText);
        } catch (RuntimeException ex) {
            entity = null;
        }
        if (entity == null) throw new IllegalArgumentException("'entity' is not a valid resource location: " + entityText);

        List<String> names = List.of();
        List<String> classes = List.of();
        List<Integer> indices = List.of();
        if (root.has("parts")) {
            JsonElement partsElement = root.get("parts");
            if (partsElement == null || !partsElement.isJsonObject()) {
                throw new IllegalArgumentException("'parts' must be an object");
            }
            JsonObject parts = partsElement.getAsJsonObject();
            requireOnlyKeys(parts, PART_KEYS, "parts");
            if (parts.has("names")) {
                List<String> lowered = new ArrayList<>();
                for (String name : parseStringArray(parts.get("names"), "parts.names")) {
                    String normalized = name.toLowerCase(Locale.ROOT);
                    if (!lowered.contains(normalized)) lowered.add(normalized);
                }
                names = List.copyOf(lowered);
            }
            if (parts.has("classes")) classes = dedupe(parseStringArray(parts.get("classes"), "parts.classes"));
            if (parts.has("indices")) indices = dedupe(parseIndices(parts.get("indices"), "parts.indices"));
        }

        List<HeadRange> ranges = List.of();
        if (root.has("head_ranges")) {
            JsonElement rangesElement = root.get("head_ranges");
            if (rangesElement == null || !rangesElement.isJsonArray()) {
                throw new IllegalArgumentException("'head_ranges' must be an array");
            }
            List<HeadRange> parsed = new ArrayList<>();
            for (JsonElement element : rangesElement.getAsJsonArray()) {
                parsed.add(parseRange(element));
            }
            ranges = dedupe(parsed);
        }
        return new ParsedRule(entity, new EntityRule(names, classes, indices, ranges));
    }

    private static HeadRange parseRange(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            throw new IllegalArgumentException("each head_ranges entry must be an object");
        }
        JsonObject range = element.getAsJsonObject();
        requireOnlyKeys(range, RANGE_KEYS, "head_ranges entry");
        if (!range.has("min") || !range.has("max")) {
            throw new IllegalArgumentException("head_ranges entry requires both 'min' and 'max'");
        }
        Space space = range.has("space") ? parseSpace(range.get("space")) : Space.AABB;
        double[] min = parseVector(range.get("min"), "head_ranges[].min", space);
        double[] max = parseVector(range.get("max"), "head_ranges[].max", space);
        for (int axis = 0; axis < 3; axis++) {
            if (min[axis] > max[axis]) {
                throw new IllegalArgumentException("head_ranges min must be <= max on every axis");
            }
        }
        return new HeadRange(space, min[0], min[1], min[2], max[0], max[1], max[2]);
    }

    private static Space parseSpace(JsonElement element) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("'space' must be a string: \"aabb\" or \"local\"");
        }
        String text = element.getAsString();
        if ("aabb".equals(text)) return Space.AABB;
        if ("local".equals(text)) return Space.LOCAL;
        throw new IllegalArgumentException("'space' must be \"aabb\" or \"local\"");
    }

    private static double[] parseVector(JsonElement element, String label, Space space) {
        if (element == null || !element.isJsonArray()) {
            throw new IllegalArgumentException(label + " must be an array of 3 numbers");
        }
        JsonArray array = element.getAsJsonArray();
        if (array.size() != 3) throw new IllegalArgumentException(label + " must contain exactly 3 numbers");
        double[] vector = new double[3];
        for (int axis = 0; axis < 3; axis++) {
            JsonElement coordinate = array.get(axis);
            if (coordinate == null || !coordinate.isJsonPrimitive() || !coordinate.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException(label + " must contain only numbers");
            }
            double value;
            try {
                value = coordinate.getAsDouble();
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException(label + " contains an unreadable number");
            }
            if (!Double.isFinite(value)) throw new IllegalArgumentException(label + " must contain finite numbers");
            if (space == Space.LOCAL) {
                if (Math.abs(value) > LOCAL_BOUND) {
                    throw new IllegalArgumentException(label + " local values must be within [-64, 64]");
                }
            } else if (value < 0.0D || value > 1.0D) {
                throw new IllegalArgumentException(label + " values must be within [0, 1]");
            }
            vector[axis] = value;
        }
        return vector;
    }

    private static List<String> parseStringArray(JsonElement element, String label) {
        if (element == null || !element.isJsonArray()) {
            throw new IllegalArgumentException(label + " must be an array of strings");
        }
        List<String> values = new ArrayList<>();
        for (JsonElement item : element.getAsJsonArray()) {
            if (item == null || !item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException(label + " must contain only strings");
            }
            values.add(item.getAsString());
        }
        return values;
    }

    private static List<Integer> parseIndices(JsonElement element, String label) {
        if (element == null || !element.isJsonArray()) {
            throw new IllegalArgumentException(label + " must be an array of non-negative integers");
        }
        List<Integer> values = new ArrayList<>();
        for (JsonElement item : element.getAsJsonArray()) {
            if (item == null || !item.isJsonPrimitive() || !item.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException(label + " must contain only non-negative integers");
            }
            int index;
            try {
                BigDecimal number = item.getAsBigDecimal();
                index = number.intValueExact();
            } catch (ArithmeticException | NumberFormatException ex) {
                throw new IllegalArgumentException(label + " must contain only non-negative integers");
            }
            if (index < 0) throw new IllegalArgumentException(label + " must contain only non-negative integers");
            values.add(index);
        }
        return values;
    }

    private static String requireString(JsonElement element, String label) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("'" + label + "' must be a string");
        }
        return element.getAsString();
    }

    private static void requireOnlyKeys(JsonObject object, Set<String> allowed, String label) {
        for (String key : object.keySet()) {
            if (!allowed.contains(key)) throw new IllegalArgumentException(label + " has unknown field '" + key + "'");
        }
    }

    private static <T> List<T> dedupe(List<T> values) {
        return List.copyOf(new LinkedHashSet<>(values));
    }

    private static <T> List<T> union(List<T> first, List<T> second) {
        LinkedHashSet<T> merged = new LinkedHashSet<>(first);
        merged.addAll(second);
        return List.copyOf(merged);
    }

    private static EntityRule merge(EntityRule first, EntityRule second) {
        return new EntityRule(union(first.partNames(), second.partNames()),
                union(first.partClasses(), second.partClasses()),
                union(first.partIndices(), second.partIndices()),
                union(first.headRanges(), second.headRanges()));
    }

    /**
     * Replaces the whole rule table with the valid files from one reload. Files are visited in
     * resource-location order, every bad file logs exactly one warning with its reason and is
     * skipped, and rules for the same entity type are merged as a union.
     */
    static void replace(Map<ResourceLocation, JsonElement> objects) {
        Map<ResourceLocation, EntityRule> next = new LinkedHashMap<>();
        if (objects != null) {
            for (Map.Entry<ResourceLocation, JsonElement> entry : new TreeMap<>(objects).entrySet()) {
                ResourceLocation file = entry.getKey();
                try {
                    ParsedRule parsed = parse(entry.getValue());
                    next.merge(parsed.entity(), parsed.rule(), HeadshotRules::merge);
                } catch (RuntimeException | StackOverflowError ex) {
                    String reason = ex.getMessage();
                    Xlvlib.LOGGER.warn("Ignoring invalid xlvlib_headshot rule {}: {}", file,
                            reason == null || reason.isEmpty() ? ex.toString() : reason);
                }
            }
        }
        rules = Collections.unmodifiableMap(next);
    }

    // ------------------------------------------------------------------ debug snapshot sync

    /**
     * Deterministic snapshot of the currently loaded local rule table as entity id to canonical
     * JSON text, sorted by entity id. The result is meant for the server to client debug overlay
     * sync and is not used for classification. Every produced object round-trips through the
     * strict {@link #parse(JsonElement)}: {@code entity} is always present, {@code parts} carries
     * only the non-empty selector arrays that exist, and each {@code head_ranges} entry states
     * its {@code space} ({@code aabb} or {@code local}) explicitly together with {@code min} and
     * {@code max}. The returned map is an unmodifiable ordered copy; later changes to the local
     * table do not affect it.
     */
    public static Map<ResourceLocation, String> exportRawForSync() {
        Map<ResourceLocation, EntityRule> snapshot = rules;
        Map<ResourceLocation, String> raw = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, EntityRule> entry : new TreeMap<>(snapshot).entrySet()) {
            raw.put(entry.getKey(), canonicalRuleJson(entry.getKey(), entry.getValue()));
        }
        return Collections.unmodifiableMap(raw);
    }

    /**
     * Validates every entry of a received server snapshot with the strict {@link #parse(JsonElement)}
     * and only then atomically replaces the stored debug snapshot. Any null map, null key or value,
     * blank or malformed JSON, entity id mismatch, or parse failure rejects the whole snapshot with
     * a single warning and leaves the previously stored snapshot untouched. A valid empty map is
     * stored as an authoritative empty snapshot, distinct from the "no snapshot" state, so the
     * debug view shows the server's empty table instead of falling back to local rules.
     */
    public static void applySyncedRules(Map<ResourceLocation, String> rawById) {
        if (rawById == null) {
            Xlvlib.LOGGER.warn("xlvlib: 忽略无效的爆头/弱点规则同步快照：快照为 null，保留原有调试快照");
            return;
        }
        if (rawById.isEmpty()) {
            syncedRules = Map.of();
            return;
        }
        TreeMap<ResourceLocation, EntityRule> sorted = new TreeMap<>();
        for (Map.Entry<ResourceLocation, String> entry : rawById.entrySet()) {
            ResourceLocation id = entry.getKey();
            String raw = entry.getValue();
            if (id == null || raw == null || raw.isBlank()) {
                Xlvlib.LOGGER.warn("xlvlib: 忽略无效的爆头/弱点规则同步快照：条目 id 或 JSON 文本为空（共 {} 条），保留原有调试快照",
                        rawById.size());
                return;
            }
            ParsedRule parsed;
            try {
                JsonElement element = SYNC_GSON.fromJson(raw, JsonElement.class);
                parsed = parse(element);
            } catch (RuntimeException | StackOverflowError ex) {
                String reason = ex.getMessage();
                Xlvlib.LOGGER.warn("xlvlib: 忽略无效的爆头/弱点规则同步快照：条目 {} 解析失败：{}，保留原有调试快照", id,
                        reason == null || reason.isEmpty() ? ex.toString() : reason);
                return;
            }
            if (!id.equals(parsed.entity())) {
                Xlvlib.LOGGER.warn("xlvlib: 忽略无效的爆头/弱点规则同步快照：条目 {} 的 entity 为 {}，与键不一致，保留原有调试快照",
                        id, parsed.entity());
                return;
            }
            sorted.put(id, parsed.rule());
        }
        Map<ResourceLocation, EntityRule> next = new LinkedHashMap<>(sorted);
        syncedRules = Collections.unmodifiableMap(next);
        Xlvlib.LOGGER.debug("xlvlib: 已应用服务端爆头/弱点规则调试快照 {} 条", next.size());
    }

    /** Drops the synced server snapshot on disconnect; the debug view falls back to local rules. */
    public static void clearSyncedRules() {
        syncedRules = null;
    }

    /** Whether a server snapshot is currently stored for the client debug view. */
    public static boolean hasSyncedRules() {
        return syncedRules != null;
    }

    /** Builds the canonical sync JSON for one rule; field order and number formatting are stable. */
    private static String canonicalRuleJson(ResourceLocation entityId, EntityRule rule) {
        JsonObject root = new JsonObject();
        root.addProperty("entity", entityId.toString());
        boolean hasNames = !rule.partNames().isEmpty();
        boolean hasClasses = !rule.partClasses().isEmpty();
        boolean hasIndices = !rule.partIndices().isEmpty();
        if (hasNames || hasClasses || hasIndices) {
            JsonObject parts = new JsonObject();
            if (hasNames) {
                JsonArray names = new JsonArray();
                for (String name : rule.partNames()) names.add(name);
                parts.add("names", names);
            }
            if (hasClasses) {
                JsonArray classes = new JsonArray();
                for (String className : rule.partClasses()) classes.add(className);
                parts.add("classes", classes);
            }
            if (hasIndices) {
                JsonArray indices = new JsonArray();
                for (int index : rule.partIndices()) indices.add(index);
                parts.add("indices", indices);
            }
            root.add("parts", parts);
        }
        if (!rule.headRanges().isEmpty()) {
            JsonArray ranges = new JsonArray();
            for (HeadRange range : rule.headRanges()) {
                JsonObject box = new JsonObject();
                box.addProperty("space", range.space() == Space.LOCAL ? "local" : "aabb");
                JsonArray min = new JsonArray();
                min.add(range.minX());
                min.add(range.minY());
                min.add(range.minZ());
                JsonArray max = new JsonArray();
                max.add(range.maxX());
                max.add(range.maxY());
                max.add(range.maxZ());
                box.add("min", min);
                box.add("max", max);
                ranges.add(box);
            }
            root.add("head_ranges", ranges);
        }
        return SYNC_GSON.toJson(root);
    }

    /** Server data pack listener for {@code data/<namespace>/xlvlib_headshot/<path>.json}. */
    public static final class Listener extends SimpleJsonResourceReloadListener {
        private Listener() {
            super(new Gson(), DIRECTORY);
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager manager, ProfilerFiller profiler) {
            replace(objects);
        }
    }
}
