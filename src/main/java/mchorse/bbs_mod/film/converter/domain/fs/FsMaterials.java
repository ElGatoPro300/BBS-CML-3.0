package mchorse.bbs_mod.film.converter.domain.fs;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.Map;

/**
 * The materials of a model: the texture of each one is still a value of the form, and what its surface is like is the Material
 * modifier. 3.0 cannot give a color, a glow or a visibility to only one material, so those are reported.
 */
public final class FsMaterials
{
    private static final String MODIFIER = "material";
    private static final String CULLING = "culling";

    /** The parameters of the modifier by the property they come from. */
    private static final Map<String, String> PARAMETERS = Map.of(
        "smoothness", "smoothness", "metallic", "metallic", "sss", "sss", "pixel_emission", "emission", "relief", "relief", CULLING, CULLING
    );

    private FsMaterials()
    {}

    /** @param path the place of the form in the replay */
    public static void migrate(MapType form, String path, FsModifiers modifiers, MigrationContext context)
    {
        MapType textures = form.getMap("material_textures");
        MapType old = form.getMap("materials");
        MapType materials = new MapType();

        for (Map.Entry<String, BaseType> entry : old)
        {
            if (entry.getValue() instanceof MapType material)
            {
                surface(material.copy().asMap(), entry.getKey(), path, modifiers, context);
            }
        }

        for (Map.Entry<String, BaseType> entry : textures)
        {
            if (entry.getValue().isString() && !entry.getValue().asString().isEmpty())
            {
                MapType material = new MapType();

                material.put("texture", entry.getValue());
                materials.put(ValueMaterials.key(entry.getKey()), material);
            }
        }

        form.remove("material_textures");
        form.remove("materials");

        if (!materials.isEmpty())
        {
            form.put("materials", materials);
        }
    }

    private static void surface(MapType material, String name, String path, FsModifiers modifiers, MigrationContext context)
    {
        for (Map.Entry<String, String> entry : PARAMETERS.entrySet())
        {
            float value = material.getFloat(entry.getKey());

            if (value != 0F && supported(name, entry.getKey()))
            {
                modifier(path, name, modifiers).putFloat(entry.getValue(), value);
            }
        }

        /* A model without materials ignores all of these */
        if (name.isEmpty())
        {
            return;
        }

        report(material.getInt("color", -1) != -1, name, "color", context);
        report(material.getInt("color_overlay") >>> 24 != 0, name, "color_overlay", context);
        report(material.getFloat("lighting", 1F) != 1F, name, "lighting", context);
        report(!material.getBool("visible", true), name, "visible", context);
    }

    private static void report(boolean changed, String name, String property, MigrationContext context)
    {
        if (changed)
        {
            context.issue("archived_field", "materials." + name + "." + property);
        }
    }

    /** The key in 3.0 of the track of the texture of a material. */
    public static String texture(String material)
    {
        return "materials/" + ValueMaterials.key(material) + "/texture";
    }

    /** Adds the track of a property of a material to the ones of the modifiers. */
    public static void track(FsTrack track, String path, FsModifiers modifiers, MapType keyed, MigrationContext context)
    {
        String parameter = PARAMETERS.get(track.property());

        if (parameter == null || !supported(track.subject(), track.property()))
        {
            if (!track.subject().isEmpty())
            {
                context.issue("unsupported_type", track.describe());
            }

            return;
        }

        MapType channel = track.channel().copy().asMap();

        FsTrackFlattener.interpolations(channel, context);

        if (parameter.equals(CULLING))
        {
            hold(channel);
        }

        FsModifiers.key(keyed, modifier(path, track.subject(), modifiers), parameter, channel, FsMaterials::number, context);
    }

    /** The mode of the culling has no values in between, whatever the keyframe says. */
    private static void hold(MapType channel)
    {
        for (BaseType entry : channel.getList("keyframes"))
        {
            if (entry instanceof MapType key)
            {
                key.putString("interp", Interpolations.CONST.getKey());
            }
        }
    }

    private static BaseType number(BaseType value)
    {
        return new FloatType(value != null && value.isNumeric() ? value.asNumeric().floatValue() : 0F);
    }

    /** The culling of a model without materials did nothing. */
    private static boolean supported(String material, String property)
    {
        return !material.isEmpty() || !property.equals(CULLING);
    }

    private static MapType modifier(String path, String material, FsModifiers modifiers)
    {
        MapType modifier = modifiers.get(path, MODIFIER, ValueMaterials.key(material));

        modifier.putString("material", material);

        return modifier;
    }
}
