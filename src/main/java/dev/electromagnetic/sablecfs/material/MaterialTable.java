package dev.electromagnetic.sablecfs.material;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Block registry id to electromagnetic material properties. */
public final class MaterialTable {
    private final Map<String, MaterialSpec> blocks;
    private final MaterialSpec fallback;

    private MaterialTable(final Map<String, MaterialSpec> blocks, final MaterialSpec fallback) {
        this.blocks = Map.copyOf(blocks);
        this.fallback = fallback;
    }

    public static MaterialTable load(final Path path) throws IOException {
        return parse(Files.readString(path));
    }

    public static MaterialTable parse(final String json) {
        final JsonElement root = JsonParser.parseString(json);
        if (!root.isJsonObject()) {
            throw new IllegalArgumentException("material table must be a JSON object");
        }
        final JsonObject object = root.getAsJsonObject();
        final Map<String, MaterialSpec> blocks = new LinkedHashMap<>();
        if (object.has("blocks")) {
            final JsonElement blocksElement = object.get("blocks");
            if (!blocksElement.isJsonObject()) {
                throw new IllegalArgumentException("blocks must be an object");
            }
            for (final Map.Entry<String, JsonElement> entry : blocksElement.getAsJsonObject().entrySet()) {
                blocks.put(entry.getKey(), parseSpec(entry.getValue(), entry.getKey()));
            }
        }
        final MaterialSpec fallback = object.has("fallback")
                ? parseSpec(object.get("fallback"), "fallback")
                : MaterialSpec.AIR;
        return new MaterialTable(blocks, fallback);
    }

    public MaterialSpec resolve(final String blockId) {
        return blocks.getOrDefault(blockId, fallback);
    }

    public int size() {
        return blocks.size();
    }

    public MaterialSpec fallback() {
        return fallback;
    }

    private static MaterialSpec parseSpec(final JsonElement element, final String name) {
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException(name + " material must be an object");
        }
        final JsonObject spec = element.getAsJsonObject();
        return new MaterialSpec(
                required(spec, name, "mu"),
                optional(spec, name, "sigma", 0.0),
                optional(spec, name, "epsilon", 1.0),
                optional(spec, name, "saturation", 0.0));
    }

    private static double required(final JsonObject spec, final String name, final String field) {
        if (!spec.has(field)) {
            throw new IllegalArgumentException(name + " is missing " + field);
        }
        return number(spec.get(field), name + "." + field);
    }

    private static double optional(final JsonObject spec, final String name,
                                   final String field, final double defaultValue) {
        return spec.has(field) ? number(spec.get(field), name + "." + field) : defaultValue;
    }

    private static double number(final JsonElement element, final String field) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(field + " must be a number");
        }
        return element.getAsDouble();
    }
}
