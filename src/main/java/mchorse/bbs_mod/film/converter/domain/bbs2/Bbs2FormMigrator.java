package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.forms.AnchorMigrator;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsFields;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

import java.util.Map;

/** Migrates BBS 2 form fields, poses (including bone trees), material textures, animation states and body parts. */
public final class Bbs2FormMigrator
{
    private static final float TICKS = 20F;

    private static final Map<String, Object> UNSUPPORTED = Map.of(
        "pickable", true,
        "additive_color", false
    );

    private static final String[] DEFERRED_SOLVER_FIELDS = {"ik", "physics", "constraints"};

    private Bbs2FormMigrator()
    {}

    /** Migrates {@code form} in place, using {@code original} as the pre-conversion reference for track paths. */
    public static void migrate(MapType form, MapType original, MigrationContext context)
    {
        String path = context.getPath();

        FsFields.drop(form, UNSUPPORTED, context);
        rename(form, "shader_shadow", "shaderShadow");

        if (formType(form).equals("framebuffer"))
        {
            FsFields.drop(form, "specular", false, context);
        }

        migrateTypeFields(form, context);
        migratePose(form);
        migrateMaterialTextures(form);

        if (form.get("anchor") instanceof MapType anchor)
        {
            context.path(path + ".anchor");
            AnchorMigrator.migrate(anchor, context);
            context.path(path);
        }

        /* B6 will migrate IK, physics and constraints; report them in B1 so nothing is dropped silently. */
        for (String field : DEFERRED_SOLVER_FIELDS)
        {
            if (form.has(field))
            {
                BaseType value = form.get(field);

                if (!FsFields.isNeutral(value, ""))
                {
                    context.issue("unsupported_type", field);
                }

                form.remove(field);
            }
        }

        migrateStates(form, original, context);
        migrateParts(form, original, context);

        context.path(path);
        context.addForm();
    }

    /** Returns the short form type (without the {@code bbs:} prefix). */
    public static String formType(MapType form)
    {
        String id = form == null ? "" : form.getString("id");

        return id.startsWith("bbs:") ? id.substring(4) : id;
    }

    /** Returns the body parts list of a form (either {@code parts} or legacy {@code body_parts}). */
    public static ListType partsOf(MapType form)
    {
        if (form == null)
        {
            return new ListType();
        }

        if (form.get("parts") instanceof ListType parts)
        {
            return parts;
        }

        if (form.get("body_parts") instanceof ListType parts)
        {
            return parts;
        }

        return new ListType();
    }

    /** Reads {@code center_x}, {@code center_y}, {@code center_z} of a structure form, or {@code null} when zero/absent. */
    public static Vector3f structureCenter(MapType form)
    {
        if (form == null || (!form.has("center_x") && !form.has("center_y") && !form.has("center_z")))
        {
            return null;
        }

        Vector3f center = new Vector3f(form.getFloat("center_x"), form.getFloat("center_y"), form.getFloat("center_z"));

        return center.lengthSquared() == 0F ? null : center;
    }

    /**
     * Flattens a BBS 2 pose (which may be a flat {@code pose.<bone>} map or a nested tree of bones with {@code children} and
     * {@code $anim} wrappers) into the 3.0 {@code { "pose": { "<bone>": { t, s, r } } }} structure.
     */
    public static MapType flattenPose(MapType rawPose)
    {
        MapType bones = new MapType();
        BaseType unwrapped = Bbs2Values.value(rawPose);

        if (unwrapped instanceof MapType map)
        {
            MapType source = map.get("pose") instanceof MapType inner ? inner : map;

            collectBones(source, bones);
        }

        MapType result = new MapType();

        if (!bones.isEmpty())
        {
            result.put("pose", bones);
        }

        return result;
    }

    private static void collectBones(MapType source, MapType out)
    {
        for (Map.Entry<String, BaseType> entry : source)
        {
            String bone = entry.getKey();
            BaseType raw = Bbs2Values.value(entry.getValue());

            if (!(raw instanceof MapType boneMap))
            {
                continue;
            }

            MapType clean = boneMap.copy().asMap();
            BaseType children = clean.get("children");

            clean.remove("children");

            if (!clean.isEmpty())
            {
                out.put(bone, clean);
            }

            if (children instanceof MapType childMap)
            {
                collectBones(childMap, out);
            }
        }
    }

    private static void migrateTypeFields(MapType form, MigrationContext context)
    {
        String type = formType(form);

        if (type.equals("video"))
        {
            rename(form, "video", "texture");
            rename(form, "videoOffset", "video_offset");

            if (form.has("video_offset"))
            {
                form.putFloat("video_offset", form.getFloat("video_offset") * TICKS);
            }
        }
        else if (type.equals("structure"))
        {
            migrateStructure(form, context);
        }
    }

    private static void migrateStructure(MapType form, MigrationContext context)
    {
        if (form.has("biome") && !form.get("biome").isString())
        {
            BaseType biome = Bbs2Values.value(form.get("biome"));

            if (biome instanceof MapType map && map.has("id"))
            {
                form.putString("biome", map.getString("id"));
            }
            else if (biome != null && biome.isString())
            {
                form.putString("biome", biome.asString());
            }
        }

        Vector3f center = structureCenter(form);

        form.remove("center_x");
        form.remove("center_y");
        form.remove("center_z");

        if (center != null)
        {
            Transform transform = new Transform();

            if (form.get("transform") instanceof MapType data)
            {
                transform.fromData(data);
            }

            transform.translate.sub(center);
            transform.pivot.add(center);

            MapType out = new MapType();

            transform.toData(out);
            form.put("transform", out);

            if (!partsOf(form).isEmpty())
            {
                context.issue("approximation", "structure.center");
            }
        }
    }

    private static void migratePose(MapType form)
    {
        if (form.get("pose") instanceof MapType pose)
        {
            MapType flat = flattenPose(pose);

            if (flat.isEmpty())
            {
                form.remove("pose");
            }
            else
            {
                form.put("pose", flat);
            }
        }
    }

    private static void migrateMaterialTextures(MapType form)
    {
        if (!(form.get("material_textures") instanceof MapType textures))
        {
            return;
        }

        MapType materials = form.get("materials") instanceof MapType existing ? existing : new MapType();

        for (Map.Entry<String, BaseType> entry : textures)
        {
            BaseType val = Bbs2Values.value(entry.getValue());

            if (val != null && val.isString() && !val.asString().isEmpty())
            {
                String key = ValueMaterials.key(entry.getKey());
                MapType mat = materials.get(key) instanceof MapType existing ? existing : new MapType();

                mat.put("texture", val.copy());
                materials.put(key, mat);
            }
        }

        form.remove("material_textures");

        if (!materials.isEmpty())
        {
            form.put("materials", materials);
        }
    }

    private static void migrateStates(MapType form, MapType original, MigrationContext context)
    {
        String path = context.getPath();
        ListType states = form.getList("states");

        for (int i = 0; i < states.size(); i++)
        {
            if (!(states.get(i) instanceof MapType state))
            {
                continue;
            }

            context.path(path + ".states[" + i + "]");

            if (state.get("animation") instanceof MapType animation)
            {
                MapType properties = state.get("properties") instanceof MapType existing ? existing : new MapType();

                Bbs2TrackPaths.migrate(animation, original, properties, context);
                state.remove("animation");
                state.put("properties", properties);
            }
        }

        context.path(path);
    }

    private static void migrateParts(MapType form, MapType original, MigrationContext context)
    {
        String path = context.getPath();
        ListType parts = partsOf(form);
        ListType originalParts = partsOf(original);

        for (int i = 0; i < parts.size(); i++)
        {
            context.path(path + ".parts[" + i + "]");

            if (!(parts.get(i) instanceof MapType part))
            {
                context.issue("invalid_entry", "part");

                continue;
            }

            if (part.get("form") instanceof MapType child)
            {
                MapType origChild = i < originalParts.size() && originalParts.get(i) instanceof MapType origPart
                    ? origPart.getMap("form")
                    : child;

                context.path(path + ".parts[" + i + "].form");
                migrate(child, origChild, context);
            }
        }

        context.path(path);
    }

    private static void rename(MapType map, String from, String to)
    {
        if (map.has(from))
        {
            map.put(to, map.get(from));
            map.remove(from);
        }
    }
}
