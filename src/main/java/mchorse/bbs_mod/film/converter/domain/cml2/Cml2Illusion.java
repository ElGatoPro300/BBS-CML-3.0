package mchorse.bbs_mod.film.converter.domain.cml2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.fs.FsModifiers;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsFields;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The illusions of a form: copies of it that move away in up to six directions. They become an Array with no step of its own, a Math
 * modifier that takes each copy to its place and the rules that make the copies fade and turn.
 */
public final class Cml2Illusion
{
    public static final String FIELD = "illusion";

    private static final String TRANSFORM = "illusion_transform";
    private static final String COPIES = "illusion_copies";
    private static final String SPREAD = "illusion_spread";
    private static final String SPACING = "illusion_spacing";
    private static final String OFFSET = "illusion_offset";
    private static final String OPACITY = "illusion_opacity";

    /** The direction of each bit, in the order CML 2 gave them out. */
    private static final int[][] DIRECTIONS = {{1, 2, 1}, {4, 0, 1}, {8, 0, -1}, {2, 2, -1}, {16, 1, 1}, {32, 1, -1}};
    private static final int SIDES = 15;

    /** What an illusion can have that an Array cannot give to its copies. */
    private static final Map<String, Object> UNSUPPORTED = Map.of(
        "textures", "", "real", false, "distort", 0F, "glow", 0F, "distribute_particles", false, "independent_particles", false
    );

    /** The position of a copy among the illusions, from 0, and how many times all of the directions were given out before it. */
    private static final String INDEX = "(var.index - 1)";
    private static final String COUNT = "(var.count - 1)";

    private final MapType settings;
    private final int directions;

    /** Whether a field or a track, without the place of its form, belongs to the illusions. */
    public static boolean isField(String field)
    {
        return field.startsWith(FIELD);
    }

    public static void form(MapType form, String place, FsModifiers modifiers, MigrationContext context)
    {
        List<String> fields = new ArrayList<>();

        for (String key : form.keys())
        {
            if (isField(key))
            {
                fields.add(key);
            }
        }

        fields.sort(null);

        boolean converted = false;

        for (String field : fields)
        {
            MapType value = form.getMap(field);

            form.remove(field);

            if (field.startsWith(TRANSFORM))
            {
                if (!value.isEmpty())
                {
                    context.issue("archived_field", field);
                }
            }
            else if (value.getInt("count") > 0)
            {
                /* The copies of a second Array would be copies of the ones of the first */
                if (converted)
                {
                    context.issue("archived_field", field);
                }
                else
                {
                    new Cml2Illusion(value).write(place, form, modifiers, context);
                }

                converted = true;
            }
        }
    }

    public static void track(String field, MapType channel, MapType form, String place, FsModifiers modifiers, MapType keyed, MigrationContext context)
    {
        MapType shape = null;
        boolean changes = false;

        for (BaseType data : channel.getList("keyframes"))
        {
            if (data instanceof MapType key && key.getMap("value").getInt("count") > 0)
            {
                changes |= shape != null && !sameShape(shape, key.getMap("value"));
                shape = shape == null ? key.getMap("value") : shape;
            }
        }

        if (channel.getList("keyframes").isEmpty() || shape == null && field.equals(FIELD) && form.getMap(FIELD).getInt("count") <= 0)
        {
            return;
        }

        if (modifiers == null || !field.equals(FIELD))
        {
            context.issue("unsupported_type", "track." + field);

            return;
        }

        if (changes)
        {
            context.issue("approximation", "illusion.shape");
        }

        Cml2Illusion illusion = new Cml2Illusion(shape == null ? form.getMap(FIELD) : shape);
        MapType array = illusion.write(place, form, modifiers, context);
        Cml2Variables variables = new Cml2Variables(place, FIELD, modifiers);

        FsModifiers.key(keyed, array, "count", channel, (value) -> new FloatType(number(value, "count") + 1F), context);
        FsModifiers.key(keyed, array, "delay", channel, (value) -> new FloatType(number(value, "delay")), context);
        variables.key(keyed, SPREAD, channel, (value) -> value.getFloat("spread"), context);
        variables.key(keyed, SPACING, channel, (value) -> value.getFloat("spacing"), context);
        variables.key(keyed, OFFSET, channel, (value) -> value.getFloat("offset"), context);
        variables.key(keyed, OPACITY, channel, (value) -> value.getFloat("opacity"), context);
    }

    private static float number(BaseType value, String key)
    {
        return value instanceof MapType map ? map.getFloat(key) : 0F;
    }

    /** Whether two illusions only differ in their numbers. */
    private static boolean sameShape(MapType first, MapType second)
    {
        for (String flag : List.of("directions", "invert", "uniform", "gradual", "gradual_invert", "opacity_uniform"))
        {
            if (first.getInt(flag) != second.getInt(flag))
            {
                return false;
            }
        }

        return first.getMap("transform").equals(second.getMap("transform"));
    }

    private Cml2Illusion(MapType settings)
    {
        int directions = settings.getInt("directions");

        this.settings = settings;
        this.directions = directions == 0 ? SIDES : directions;
    }

    /** @return the Array */
    private MapType write(String place, MapType form, FsModifiers modifiers, MigrationContext context)
    {
        Cml2Variables variables = new Cml2Variables(place, FIELD, modifiers);
        MapType array = modifiers.get(place, "array", FIELD);
        MapType move = Cml2Variables.math(place, "illusion_move", "translate", modifiers);
        MapType transform = this.settings.getMap("transform");

        for (Map.Entry<String, Object> entry : UNSUPPORTED.entrySet())
        {
            if (this.settings.has(entry.getKey()) && !FsFields.isNeutral(this.settings.get(entry.getKey()), entry.getValue()))
            {
                context.issue("archived_field", "illusion." + entry.getKey());
            }
        }

        /* A copy moves along the axes of its form, and an illusion moved before its form turned */
        if (isTurned(form.getMap("transform")))
        {
            context.issue("approximation", "illusion.rotation");
        }

        variables.set(SPREAD, this.settings.getFloat("spread"));
        variables.set(SPACING, this.settings.getFloat("spacing"));
        variables.set(OFFSET, this.settings.getFloat("offset"));
        variables.set(OPACITY, this.settings.getFloat("opacity"));

        array.putFloat("count", this.settings.getInt("count") + 1F);
        array.putFloat("relative_x", 0F);
        array.putFloat("delay", this.settings.getFloat("delay"));
        move.putString("formula", this.move(transform.getList("t")));
        variables.rule(array, "opacity", this.opacity());
        this.transform(transform, array, variables, context);

        return array;
    }

    private static boolean isTurned(MapType transform)
    {
        for (String key : List.of("r", "r2"))
        {
            for (BaseType angle : transform.getList(key))
            {
                if (angle.isNumeric() && angle.asNumeric().floatValue() != 0F)
                {
                    return true;
                }
            }
        }

        return false;
    }

    /** How many copies away a copy is, from 1. */
    private String rank()
    {
        return "(floor(" + INDEX + " / " + Integer.bitCount(this.directions) + ") + 1)";
    }

    /** The rank of the last copies. */
    private String last()
    {
        int sides = Integer.bitCount(this.directions);

        return "floor((" + COUNT + " + " + (sides - 1) + ") / " + sides + ")";
    }

    private String move(ListType translate)
    {
        String rank = this.rank();
        String last = this.last();
        String distance = this.settings.getBool("uniform")
            ? "(var." + SPACING + " * " + rank + " + var." + OFFSET + ")"
            : "(var." + SPREAD + " * (" + rank + " * " + last + " - " + rank + " * (" + rank + " - 1) / 2) / max(" + last + ", 1) + var." + OFFSET + ")";
        String[] sides = {"", "", ""};
        int position = 0;

        for (int[] direction : DIRECTIONS)
        {
            if ((this.directions & direction[0]) != 0)
            {
                String side = "(mod(" + INDEX + ", " + Integer.bitCount(this.directions) + ") == " + position + ")";

                sides[direction[1]] += (direction[2] > 0 ? " + " : " - ") + side;
                position += 1;
            }
        }

        List<String> axes = new ArrayList<>();

        for (int i = 0; i < sides.length; i++)
        {
            float extra = i < translate.size() ? translate.getFloat(i) : 0F;
            String axis = sides[i].isEmpty() ? "" : "(0" + sides[i] + ") * " + distance;

            if (extra != 0F)
            {
                axis += (axis.isEmpty() ? "" : " + ") + this.factor(number(extra), "0");
            }

            axes.add(axis.isEmpty() ? "0" : "(var.index > 0) * (" + axis + ")");
        }

        return String.join(", ", axes);
    }

    private String opacity()
    {
        String strength = "max(var." + OPACITY + ", 0)";
        String fade = "((" + this.rank() + " - 0.5) / max(" + this.last() + ", 1))";

        if (this.settings.getBool("opacity_uniform"))
        {
            return "clamp(1 - " + strength + ", 0, 1)";
        }

        return "clamp(1 - " + strength + " * " + (this.settings.getBool("invert") ? "(1 - " + fade + ")" : fade) + ", 0, 1)";
    }

    /** What each copy turned and grew, all of them the same or little by little. */
    private void transform(MapType data, MapType array, Cml2Variables variables, MigrationContext context)
    {
        Transform transform = new Transform();

        if (data.isEmpty())
        {
            return;
        }

        transform.fromData(data);

        Vector3f angles = angles(transform.rotate, second(data));
        boolean turnsMore = axes(angles) > 1;

        if (this.settings.getBool("gradual") && turnsMore)
        {
            context.issue("approximation", "illusion.transform");
        }

        for (int i = 0; i < 3; i++)
        {
            char axis = "xyz".charAt(i);

            if (Math.abs(angles.get(i)) > 1.0E-6F)
            {
                variables.rule(array, "transform.rotate_" + axis, this.factor(number((float) Math.toDegrees(angles.get(i))), "0"));
            }

            if (transform.scale.get(i) != 1F)
            {
                variables.rule(array, "transform.scale_" + axis, this.factor(number(transform.scale.get(i)), "1"));
            }

            if (transform.pivot.get(i) != 0F)
            {
                variables.rule(array, "transform.pivot_" + axis, this.factor(number(transform.pivot.get(i)), "0"));
            }
        }
    }

    /** The rotation of the copies in the order an Array turns them. Around one axis the order says nothing, and the angle can be any. */
    private static Vector3f angles(Vector3f rotation, Quaternionf second)
    {
        if (axes(rotation) < 2 && second.equals(new Quaternionf()))
        {
            return new Vector3f(rotation);
        }

        return new Quaternionf().rotateZ(rotation.z).rotateY(rotation.y).rotateX(rotation.x).mul(second).getEulerAnglesXYZ(new Vector3f());
    }

    private static int axes(Vector3f angles)
    {
        return (angles.x != 0F ? 1 : 0) + (angles.y != 0F ? 1 : 0) + (angles.z != 0F ? 1 : 0);
    }

    /** The second rotation of a transform, which 3.0 does not have. */
    private static Quaternionf second(MapType data)
    {
        ListType angles = data.getList("r2");

        return angles.size() < 3 ? new Quaternionf() : new Quaternionf().rotateZ(angles.getFloat(2)).rotateY(angles.getFloat(1)).rotateX(angles.getFloat(0));
    }

    /** The part of a value that a copy gets. */
    private String factor(String value, String neutral)
    {
        if (!this.settings.getBool("gradual"))
        {
            return value;
        }

        String factor = this.settings.getBool("gradual_invert") ? "(1 - " + INDEX + " / " + COUNT + ")" : "(var.index / " + COUNT + ")";

        return "(" + neutral + " + (" + value + " - " + neutral + ") * " + factor + ")";
    }

    private static String number(float value)
    {
        return "(" + String.format(Locale.ROOT, "%.6f", value) + ")";
    }
}
