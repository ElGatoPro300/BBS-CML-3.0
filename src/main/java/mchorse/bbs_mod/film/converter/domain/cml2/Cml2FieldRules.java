package mchorse.bbs_mod.film.converter.domain.cml2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ByteType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/** The fields of the forms of CML 2 that have another name or another shape in 3.0, for their values and for their tracks alike. */
public final class Cml2FieldRules
{
    private static final String STRUCTURES = "structures/";
    private static final String STRUCTURE_FILE = ".nbt";
    private static final int FULL_LIGHT = 15;

    /** What a field becomes; the type is the one of its track. */
    public record Rule(String target, String type, BiFunction<BaseType, MigrationContext, BaseType> value)
    {}

    private static final Map<String, List<Rule>> LIGHT = Map.of(
        "biome_id", List.of(rename("biome", "string")),
        "structure_light", List.of(
            new Rule("emit_light", "boolean", (value, context) -> new ByteType(value instanceof MapType map && map.getBool("enabled"))),
            new Rule("light_intensity", "integer", (value, context) -> new IntType(value instanceof MapType map ? map.getInt("intensity") : FULL_LIGHT))
        )
    );

    private static final Map<String, List<Rule>> BLOCK = with(LIGHT, Map.of(
        "breaking", List.of(new Rule("destroy_stage", "float", (value, context) -> new FloatType(number(value))))
    ));

    private static final Map<String, List<Rule>> STRUCTURE = with(LIGHT, Map.of(
        "structure_file", List.of(new Rule("structure", "string", (value, context) -> new StringType(structure(value, context))))
    ));

    private static final Map<String, List<Rule>> FLUID = Map.of(
        "mode", List.of(new Rule("mode", "integer", (value, context) -> new IntType(fluidMode(value)))),
        "flowSpeed", List.of(rename("flow_speed", "float")),
        "sizeX", List.of(rename("width", "float")),
        "sizeZ", List.of(rename("depth", "float")),
        "waveAmplitude", List.of(rename("amplitude", "float")),
        "waveFrequency", List.of(rename("frequency", "float")),
        "surfaceTension", List.of(rename("tension", "float")),
        "dropSize", List.of(rename("radius", "float")),
        "viscosity", List.of(rename("damping", "float")),
        "physicsSensitivity", List.of(rename("sensitivity", "float"))
    );

    /** One color for the whole trail. */
    private static final Map<String, List<Rule>> TRAIL = Map.of(
        "color", List.of(rename("start_color", "color"), rename("end_color", "color"))
    );

    /** The fields only one type of form has, for the tracks that come without their form. */
    private static final Map<String, List<Rule>> UNKNOWN = with(BLOCK, STRUCTURE);

    /** Fields 3.0 has no place for, with the value that changes nothing. */
    private static final Map<String, Map<String, Object>> UNSUPPORTED = Map.of(
        "billboard", Map.of("subdivision", 1),
        "fluid", Map.of("sizeY", 1, "subdivisions", 1, "smoothShading", true, "debug", false, "fillBlock", false),
        "item", Map.of("same_animation_when_dropped", false),
        "label", Map.ofEntries(
            Map.entry("wrapLineGap", 2), Map.entry("fontSize", 1), Map.entry("fontWeight", 400), Map.entry("fontStyle", 0),
            Map.entry("letterSpacing", 0), Map.entry("lineHeight", 0), Map.entry("textAlign", 0), Map.entry("underline", false),
            Map.entry("strikethrough", false), Map.entry("shadowBlur", 0), Map.entry("outline", false), Map.entry("outlineWidth", 1),
            Map.entry("gradient", false), Map.entry("gradientOffset", 0.5F)
        ),
        "model", Map.of("solid_hitbox", false),
        "vanilla_particles", Map.of("color_mode", 0)
    );

    /** Values CML 2 gave to a form that did not say them, where 3.0 has another one. */
    private static final Map<String, Map<String, BaseType>> DEFAULTS = Map.of(
        "fluid", Map.of(
            "mode", new StringType("WATER_DROP"), "waveAmplitude", new FloatType(0.5F), "physicsSensitivity", new FloatType(1F),
            "color", new IntType(0xCC007FFF), "texture", new StringType("minecraft:textures/block/water_still.png")
        ),
        "structure", Map.of("structure_file", new StringType(""))
    );

    /** Fields that never changed what was drawn, or that only go with another one. */
    private static final Map<String, List<String>> UNUSED = Map.of(
        "structure", List.of("pivot_x", "pivot_y", "pivot_z", "pivot", "auto_pivot"),
        "label", List.of("outlineColor", "gradientEndColor"),
        "vanilla_particles", List.of("color2")
    );

    /** The type of a form without its namespace. */
    public static String type(MapType form)
    {
        String id = form.getString("id");

        return id.startsWith("bbs:") ? id.substring(4) : id;
    }

    /** @param type the type of the form, empty when it is not known */
    public static Map<String, List<Rule>> of(String type)
    {
        return switch (type)
        {
            case "block" -> BLOCK;
            case "structure" -> STRUCTURE;
            case "fluid" -> FLUID;
            case "trail" -> TRAIL;
            case "" -> UNKNOWN;
            default -> Map.of();
        };
    }

    public static Map<String, Object> unsupported(String type)
    {
        return UNSUPPORTED.getOrDefault(type, Map.of());
    }

    public static Map<String, BaseType> defaults(String type)
    {
        return DEFAULTS.getOrDefault(type, Map.of());
    }

    public static List<String> unused(String type)
    {
        return UNUSED.getOrDefault(type, List.of());
    }

    private static Rule rename(String target, String type)
    {
        return new Rule(target, type, (value, context) -> value);
    }

    private static Map<String, List<Rule>> with(Map<String, List<Rule>> first, Map<String, List<Rule>> second)
    {
        Map<String, List<Rule>> rules = new HashMap<>(first);

        rules.putAll(second);

        return Map.copyOf(rules);
    }

    /** CML 2 kept the path of the file; 3.0 keeps its id, which starts inside the folder of structures. */
    private static String structure(BaseType value, MigrationContext context)
    {
        String link = value != null && value.isString() ? value.asString() : "";

        if (link.isEmpty())
        {
            return "";
        }

        int colon = link.indexOf(':');
        String source = colon < 0 ? "assets" : link.substring(0, colon);
        String path = link.substring(colon + 1);
        String name = path.endsWith(STRUCTURE_FILE) ? path.substring(0, path.length() - STRUCTURE_FILE.length()) : path;

        if (source.equals("world"))
        {
            return "minecraft:" + name;
        }

        if (source.equals("assets") && name.startsWith(STRUCTURES))
        {
            return "assets:" + name.substring(STRUCTURES.length());
        }

        context.issue("missing_target", link);

        return "";
    }

    private static int fluidMode(BaseType value)
    {
        String mode = value != null && value.isString() ? value.asString() : "";

        return switch (mode)
        {
            case "FULL_OCEAN" -> 0;
            case "PROCEDURAL" -> 1;
            default -> 2;
        };
    }

    private static float number(BaseType value)
    {
        return value != null && value.isNumeric() ? value.asNumeric().floatValue() : 0F;
    }

    private Cml2FieldRules()
    {}
}
