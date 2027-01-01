package com.xlxyvergil.xlvlib.net;

import net.minecraft.resources.ResourceLocation;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/** Immutable, bounded wire data for a complete server generation. */
public record VariantGeneration(long generation, Map<String, Map<ResourceLocation, String>> tables) {
    public static final int MAX_TABLES = 256;
    public static final int MAX_ENTRIES = 10_000;
    public static final int MAX_STRING_BYTES = 262_144;
    public static final int MAX_WIRE_BYTES = 1_048_576;

    public VariantGeneration {
        if (generation < 0 || tables == null || tables.size() > MAX_TABLES) {
            throw new IllegalArgumentException("Invalid generation or table count");
        }
        long bytes = 8 + 5;
        int entries = 0;
        Map<String, Map<ResourceLocation, String>> copy = new LinkedHashMap<>();
        for (var table : new TreeMap<>(tables).entrySet()) {
            String name = table.getKey();
            if (name == null || name.isBlank() || table.getValue() == null) {
                throw new IllegalArgumentException("Invalid table");
            }
            int nameBytes = utf8Length(name);
            if (nameBytes > 64) throw new IllegalArgumentException("Table name too long");
            bytes += 5L + nameBytes + 5;
            Map<ResourceLocation, String> contents = new LinkedHashMap<>();
            for (var entry : new TreeMap<>(table.getValue()).entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    throw new IllegalArgumentException("Null generation entry");
                }
                int idBytes = utf8Length(entry.getKey().toString());
                int valueBytes = utf8Length(entry.getValue());
                if (idBytes > 32767 || valueBytes > MAX_STRING_BYTES || ++entries > MAX_ENTRIES) {
                    throw new IllegalArgumentException("Generation entry exceeds limit");
                }
                bytes += 10L + idBytes + valueBytes;
                if (bytes > MAX_WIRE_BYTES) throw new IllegalArgumentException("Generation exceeds wire limit");
                contents.put(entry.getKey(), entry.getValue());
            }
            copy.put(name, Collections.unmodifiableMap(contents));
        }
        if (bytes > MAX_WIRE_BYTES) throw new IllegalArgumentException("Generation exceeds wire limit");
        tables = Collections.unmodifiableMap(copy);
    }

    private static int utf8Length(String text) {
        try {
            return StandardCharsets.UTF_8.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).encode(java.nio.CharBuffer.wrap(text)).remaining();
        } catch (CharacterCodingException ex) {
            throw new IllegalArgumentException("Malformed UTF-8 text", ex);
        }
    }
}
