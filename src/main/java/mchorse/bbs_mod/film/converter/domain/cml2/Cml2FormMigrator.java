package mchorse.bbs_mod.film.converter.domain.cml2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.forms.FormMigrator;
import mchorse.bbs_mod.film.converter.domain.fs.FsModifiers;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsFields;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;

import java.util.List;
import java.util.Map;

/** What each form of CML 2 keeps under another name, in another shape or nowhere in 3.0, with its states and its body parts. */
public final class Cml2FormMigrator
{
    private static final List<String> SCALE = List.of("scale_x", "scale_y", "scale_z");

    /** Forms 3.0 does not have. */
    private static final List<String> MISSING = List.of("shape");

    /** A form on its own, without a replay that animates it. */
    public static MapType convert(MapType form, MigrationContext context)
    {
        FsModifiers modifiers = new FsModifiers("cml2");
        MapType converted = FormMigrator.migrateForm(form, context);

        migrate(converted, form, "", modifiers, context);
        modifiers.write(converted);

        return converted;
    }

    /**
     * @param form     the form, already through {@link FormMigrator}
     * @param original the same form as CML 2 saved it
     * @param place    where the form is in the replay, by the positions of the body parts
     */
    public static void migrate(MapType form, MapType original, String place, FsModifiers modifiers, MigrationContext context)
    {
        String path = context.getPath();
        String type = Cml2FieldRules.type(form);

        if (MISSING.contains(type))
        {
            context.issue("unsupported_type", form.getString("id"));
        }

        rules(form, type, context);
        particles(form, type, context);
        item(form, type, context);
        structure(form, type, context);
        FsFields.drop(form, Cml2FieldRules.unsupported(type), context);
        Cml2FieldRules.unused(type).forEach(form::remove);
        Cml2Colors.form(form, place, modifiers, context);
        Cml2Shake.form(form, place, modifiers);
        Cml2Illusion.form(form, place, modifiers, context);
        materials(form);
        visibility(form);

        if (type.equals("model"))
        {
            Cml2SolverMigrator.migrate(form, context);
        }

        for (BaseType data : form.getList("states"))
        {
            if (data instanceof MapType state && state.get("properties") instanceof MapType properties)
            {
                context.path(path + ".states");
                Cml2TrackMigrator.holder(state, properties, original, place, modifiers, context);
            }
        }

        ListType parts = form.getList("parts");

        for (int i = 0; i < parts.size(); i++)
        {
            if (parts.get(i) instanceof MapType part && part.get("form") instanceof MapType child)
            {
                context.path(path + ".parts[" + i + "].form");
                migrate(child, FormMigrator.owner(original, String.valueOf(i)), FsModifiers.child(place, i), modifiers, context);
            }
        }

        context.path(path);
    }

    private static void rules(MapType form, String type, MigrationContext context)
    {
        for (Map.Entry<String, BaseType> entry : Cml2FieldRules.defaults(type).entrySet())
        {
            if (!form.has(entry.getKey()))
            {
                form.put(entry.getKey(), entry.getValue());
            }
        }

        for (Map.Entry<String, List<Cml2FieldRules.Rule>> entry : Cml2FieldRules.of(type).entrySet())
        {
            BaseType value = form.get(entry.getKey());

            if (value == null)
            {
                continue;
            }

            form.remove(entry.getKey());

            for (Cml2FieldRules.Rule rule : entry.getValue())
            {
                form.put(rule.target(), rule.value().apply(value, context).copy());
            }
        }

        if (type.equals("fluid"))
        {
            context.issue("approximation", "fluid");
        }
    }

    /** CML 2 tinted the particles whenever their color was not white. */
    private static void particles(MapType form, String type, MigrationContext context)
    {
        if (type.equals("vanilla_particles") && (!Cml2Colors.isWhite(form.get(Cml2Colors.FIELD)) || form.getInt("color_mode") != 0))
        {
            form.putBool("colored", true);
        }
    }

    private static void item(MapType form, String type, MigrationContext context)
    {
        if (!type.equals("item"))
        {
            return;
        }

        if (form.has("using_item"))
        {
            form.putBool("using", form.getDouble("using_item") > 0D);
            form.remove("using_item");
        }

        if (form.has("item_use_time"))
        {
            form.putFloat("use_progress", (float) Math.min(1D, form.getDouble("item_use_time") / Cml2ItemUse.ticks(form, context)));
            form.remove("item_use_time");
        }
    }

    /** A structure had a scale of its own after its transform, and it was centered by its blocks instead of by its size. */
    private static void structure(MapType form, String type, MigrationContext context)
    {
        if (!type.equals("structure"))
        {
            return;
        }

        if (!form.getString("structure").isEmpty())
        {
            context.issue("approximation", "structure.center");
        }

        float[] scale = scale(form);

        if (scale != null)
        {
            MapType transform = form.getMap("transform");

            scale(transform, scale);
            form.put("transform", transform);
        }

        SCALE.forEach(form::remove);
    }

    /** The own scale of a structure as CML 2 saved it, null when it changes nothing. */
    static float[] scale(MapType structure)
    {
        float[] scale = new float[SCALE.size()];
        boolean scaled = false;

        for (int i = 0; i < scale.length; i++)
        {
            scale[i] = structure.getFloat(SCALE.get(i), 1F);
            scaled |= scale[i] != 1F;
        }

        return scaled ? scale : null;
    }

    static void scale(MapType transform, float[] scale)
    {
        ListType source = transform.getList("s");
        ListType result = new ListType();

        for (int i = 0; i < scale.length; i++)
        {
            result.addFloat((i < source.size() ? source.getFloat(i) : 1F) * scale[i]);
        }

        transform.put("s", result);
    }

    private static void materials(MapType form)
    {
        MapType materials = new MapType();

        for (Map.Entry<String, BaseType> entry : form.getMap("material_textures"))
        {
            if (!FsFields.isNeutral(entry.getValue(), ""))
            {
                MapType material = new MapType();

                material.put("texture", entry.getValue().copy());
                materials.put(ValueMaterials.key(entry.getKey()), material);
            }
        }

        form.remove("material_textures");

        if (!materials.isEmpty())
        {
            form.put("materials", materials);
        }
    }

    /** A form had two switches that hid it. */
    private static void visibility(MapType form)
    {
        if (!form.getBool("render", true))
        {
            form.putBool("visible", false);
        }

        form.remove("render");
    }

    private Cml2FormMigrator()
    {}
}
