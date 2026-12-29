package mchorse.bbs_mod.film.converter.domain.mineimator;

import org.joml.Matrix3d;
import org.joml.Vector3d;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.Locale;

/**
 * One kind of particle of a spawner, as a particle effect of this mod. What the keyframes of the spawner say comes in the user variables: how
 * many times its rate it spawns, whether all of them go away, the three axes of what attracts them and how strongly.
 */
public final class MineimatorParticles
{
    public static final String KINDS = "types";

    private static final double UNITS = 16D;
    private static final double STEPS = 60D;
    /** A particle here also keeps a twentieth of the last push. */
    private static final double PUSH = 0.95D;
    /** Mine-imator takes five times the square root of what slows a particle, at each step. */
    private static final double ROOTS = 32D;
    /** The size of a particle of this mod whose size is 1, in blocks. */
    private static final double SIZE = 2.25D;
    private static final double MAX_AMOUNT = 1000D;
    /** How often one by itself spawns again all of them, in seconds. */
    private static final double LOOP = 5D;
    /** Each one gives another random number out of the ones a particle has. */
    private static final int[] PRIMES = {1, 61, 127, 251, 509, 1021};
    private static final String AGE = "variable.particle_age";

    /**
     * The frames of a particle side by side.
     *
     * @param first the frame of the left
     */
    public record Strip(String texture, int width, int height, int first, int count)
    {}

    private final JsonObject spawner;
    private final JsonObject kind;
    private final Strip strip;
    private final int[] tint;
    private final Matrix3d turn;
    private final double ground;
    private final boolean alone;
    private int randoms;

    /** Whether it is a picture, which is what a particle can be here. */
    public static boolean isPicture(JsonObject kind)
    {
        String type = MineimatorProjectReader.string(kind, "temp_type", "");

        return type.equals("sheet") || type.equals("template") || MineimatorProjectReader.string(kind, "temp", "").isEmpty();
    }

    /** Whether all of its particles are spawned at once, at a keyframe. */
    public static boolean isBurst(JsonObject spawner)
    {
        return !MineimatorProjectReader.flag(spawner, "spawn_constant", true);
    }

    /** Whether what attracts it does it from where the particle is, and not from where the spawner is. */
    public static boolean isOrbit(JsonObject kind)
    {
        return MineimatorProjectReader.flag(kind, "orbit", false);
    }

    /** Whether it uses something that a particle of this mod does not have. */
    public static boolean isPartial(JsonObject spawner)
    {
        String box = MineimatorProjectReader.string(spawner, "bounding_box_type", "none");
        boolean along = MineimatorProjectReader.flag(spawner, "spawn_region_use", false) && MineimatorProjectReader.string(spawner, "spawn_region_type", "").equals("path");

        boolean high = MineimatorProjectReader.number(spawner, "bounding_box_ground_z", 0D) > UNITS;

        if (along || !box.equals("none") && (!box.equals("ground") || high))
        {
            return true;
        }

        for (JsonElement kind : MineimatorProjectReader.array(spawner, KINDS))
        {
            if (!isPicture(kind.getAsJsonObject()))
            {
                return true;
            }
        }

        return false;
    }

    /** @param node the spawner at the start, for the ones that do not turn, or {@code null} for one by itself: it spawns with no track */
    public static String create(JsonObject spawner, JsonObject kind, Strip strip, MineimatorNode node)
    {
        return new MineimatorParticles(spawner, kind, strip, node).write().toString();
    }

    private MineimatorParticles(JsonObject spawner, JsonObject kind, Strip strip, MineimatorNode node)
    {
        this.spawner = spawner;
        this.kind = kind;
        this.strip = strip;
        this.tint = new int[3];
        this.alone = node == null;
        this.turn = this.alone ? new Matrix3d() : node.matrix.normalize3x3(new Matrix3d());
        this.ground = MineimatorProjectReader.number(spawner, "bounding_box_ground_z", 0D);

        for (int i = 0; i < 3; i++)
        {
            this.tint[i] = this.alone ? 255 : (int) Math.round(node.getTint()[i] * 255D);
        }
    }

    private JsonObject write()
    {
        JsonObject root = new JsonObject();
        JsonObject effect = new JsonObject();
        JsonObject description = new JsonObject();
        JsonObject look = new JsonObject();
        JsonObject components = new JsonObject();

        look.addProperty("material", "particles_blend");
        look.addProperty("texture", this.strip.texture());
        description.addProperty("identifier", MineimatorProjectReader.string(this.kind, "name", ""));
        description.add("basic_render_parameters", look);
        effect.add("description", description);
        effect.add("components", components);
        root.addProperty("format_version", "1.10.0");
        root.add("particle_effect", effect);

        this.writeSpawning(components);
        this.writeMotion(components);
        this.writeLook(components);

        return root;
    }

    private void writeSpawning(JsonObject components)
    {
        double amount = MineimatorProjectReader.number(this.kind, "spawn_rate", 1D) * MineimatorProjectReader.number(this.spawner, "spawn_amount", 0D);
        boolean burst = isBurst(this.spawner);
        /* In a second: a burst is one twentieth of it, and the constant ones say how many in a minute */
        double rate = burst ? Math.floor(amount) * 20D : amount / STEPS;
        double most = MineimatorProjectReader.flag(this.spawner, "destroy_at_amount", false) ? MineimatorProjectReader.number(this.spawner, "destroy_at_amount_val", MAX_AMOUNT) : MAX_AMOUNT;
        JsonObject time = new JsonObject();
        JsonObject spawned = new JsonObject();

        if (this.alone && burst)
        {
            time.addProperty("active_time", LOOP);
            spawned.addProperty("num_particles", Math.floor(amount));
            components.add("minecraft:emitter_lifetime_looping", time);
            components.add("minecraft:emitter_rate_instant", spawned);
        }
        else
        {
            time.addProperty("activation_expression", 1);
            spawned.addProperty("spawn_rate", this.alone ? number(rate) : "variable.emitter_user_1 * " + number(rate));
            spawned.addProperty("max_particles", most);
            components.add("minecraft:emitter_lifetime_expression", time);
            components.add("minecraft:emitter_rate_steady", spawned);
        }

        this.writePlace(components);

        JsonObject life = new JsonObject();
        String gone = this.alone ? "0" : "variable.emitter_user_2 > 0";

        for (String end : this.getEnds(burst ? 0D : rate, most))
        {
            gone += " || " + AGE + " >= " + end;
        }

        life.addProperty("expiration_expression", gone);
        components.add("minecraft:particle_lifetime_expression", life);
    }

    /** The ages, in seconds, at which a particle goes away: the first of them does it. */
    private String[] getEnds(double rate, double most)
    {
        String time = "100000";
        String animation = "100000";

        if (MineimatorProjectReader.flag(this.spawner, "destroy_at_time", false))
        {
            time = this.random(
                "destroy_at_time", MineimatorProjectReader.number(this.spawner, "destroy_at_time_seconds", 5D), MineimatorProjectReader.flag(this.spawner, "destroy_at_time_israndom", false),
                MineimatorProjectReader.number(this.spawner, "destroy_at_time_random_min", 5D), MineimatorProjectReader.number(this.spawner, "destroy_at_time_random_max", 10D)
            );
        }

        if (this.isAnimated() && this.getEnd() != this.getStart() && MineimatorProjectReader.flag(this.spawner, "destroy_at_animation_finish", false) && MineimatorProjectReader.number(this.kind, "sprite_animation_onend", 0D) == 0D)
        {
            animation = number(Math.abs(this.getEnd() - this.getStart())) + " / math.max(0.001, " + this.random("sprite_animation_speed", 0) + ")";
        }

        /* Mine-imator takes the oldest away for the new one to fit */
        String full = rate <= 0D ? "100000" : number(most / rate);

        return new String[] {paren(time), paren(animation), full};
    }

    private void writePlace(JsonObject components)
    {
        JsonObject shape = new JsonObject();
        String type = MineimatorProjectReader.string(this.spawner, "spawn_region_type", "");
        boolean region = MineimatorProjectReader.flag(this.spawner, "spawn_region_use", false) && MineimatorProjectReader.flag(this.kind, "spawn_region", true);

        if (region && type.equals("sphere"))
        {
            shape.addProperty("radius", MineimatorProjectReader.number(this.spawner, "spawn_region_sphere_radius", 100D) / UNITS);
            components.add("minecraft:emitter_shape_sphere", shape);

            return;
        }

        JsonArray offset = new JsonArray();
        JsonArray size = MineimatorProjectReader.array(this.spawner, "spawn_region_box_size");
        double cube = MineimatorProjectReader.number(this.spawner, "spawn_region_cube_size", 200D);

        for (int axis : new int[] {0, 2, 1})
        {
            double half = type.equals("cube") ? cube : type.equals("box") && size.size() == 3 ? size.get(axis).getAsDouble() : 0D;

            half = region ? half / UNITS / 2D : 0D;
            offset.add(half == 0D ? new JsonPrimitive(0) : new JsonPrimitive("math.random(" + number(-half) + ", " + number(half) + ")"));
        }

        shape.add("offset", offset);
        components.add("minecraft:emitter_shape_point", shape);
    }

    private void writeMotion(JsonObject components)
    {
        String[] direction = this.getDirection();
        JsonArray speed = new JsonArray();
        JsonArray push = new JsonArray();
        String along = this.random("angle_speed", 0);
        String faster = this.random("angle_speed_add", 0);
        boolean orbit = isOrbit(this.kind);
        String[] places = {"variable.particle_x", "variable.particle_y", "variable.particle_z"};

        for (int i = 0; i < 3; i++)
        {
            int axis = i == 0 ? 0 : 3 - i;
            String far = "variable.emitter_user_" + (3 + i) + (orbit ? " - " + places[i] : "");
            String force = "variable.emitter_user_6";

            speed.add("(" + this.random("spd", axis) + " + " + direction[axis] + " * " + along + ") / 16");
            String own = "(" + this.random("spd_add", axis) + " + " + direction[axis] + " * " + faster + ") * " + number(STEPS / UNITS * PUSH);

            push.add(this.alone ? own : "(" + own + ") + math.clamp((" + far + ") * 16, 0 - " + force + ", " + force + ") * " + number(STEPS / UNITS * PUSH));
        }

        JsonObject dynamic = new JsonObject();
        boolean turns = !along.equals("0");
        boolean moves = this.isMoving("spd") || this.isMoving("spd_add");
        String slow = getDrag(this.random("spd_mul", 0));
        String slowAlong = getDrag(this.random("angle_speed_mul", 0));

        dynamic.add("linear_acceleration", push);
        dynamic.addProperty("linear_drag_coefficient", turns && moves ? "(" + slow + " + " + slowAlong + ") / 2" : turns ? slowAlong : slow);
        components.add("minecraft:particle_initial_speed", speed);
        components.add("minecraft:particle_motion_dynamic", dynamic);

        JsonObject spin = new JsonObject();

        spin.addProperty("rotation", this.random("sprite_angle", 0));
        spin.addProperty("rotation_rate", this.random("sprite_angle_add", 0));
        components.add("minecraft:particle_initial_spin", spin);

        if (MineimatorProjectReader.string(this.spawner, "bounding_box_type", "").equals("ground") && MineimatorProjectReader.flag(this.kind, "bounding_box", true) && this.ground <= UNITS)
        {
            /* The ground of a project is where the world has its own */
            JsonObject collision = new JsonObject();

            collision.addProperty("collision_radius", 0.05D);
            collision.addProperty("coefficient_of_restitution", MineimatorProjectReader.flag(this.kind, "bounce", false) ? MineimatorProjectReader.number(this.kind, "bounce_factor", 0.5D) : 0D);
            collision.addProperty("expire_on_contact", MineimatorProjectReader.number(this.spawner, "destroy_at_bounding_box", 0D) != 0D);
            components.add("minecraft:particle_motion_collision", collision);
        }
    }

    /** Up, turned by its three angles and then by the spawner, in the axes of the project. */
    private String[] getDirection()
    {
        String[] angles = {this.random("angle", 0), this.random("angle", 1), this.random("angle", 2)};
        String x = "math.sin(" + angles[0] + ")";
        String cosX = "math.cos(" + angles[0] + ")";
        String y = "math.sin(" + angles[1] + ")";
        String cosY = "math.cos(" + angles[1] + ")";
        String z = "math.sin(" + angles[2] + ")";
        String cosZ = "math.cos(" + angles[2] + ")";
        String[] own = {
            "(" + cosY + " * " + x + " * " + z + " - " + y + " * " + cosZ + ")",
            "(" + y + " * " + z + " + " + cosY + " * " + x + " * " + cosZ + ")",
            "(" + cosY + " * " + cosX + ")"
        };
        String[] result = new String[3];

        for (int i = 0; i < 3; i++)
        {
            Vector3d row = this.turn.getRow(i, new Vector3d());

            result[i] = "(" + number(row.x) + " * " + own[0] + " + " + number(row.y) + " * " + own[1] + " + " + number(row.z) + " * " + own[2] + ")";
        }

        return result;
    }

    private void writeLook(JsonObject components)
    {
        JsonObject billboard = new JsonObject();
        JsonObject uv = new JsonObject();
        String scale = "math.max(0, " + this.random("scale", 0) + " + " + this.random("scale_add", 0) + " * " + AGE + ")";

        uv.addProperty("texture_width", this.strip.width() * this.strip.count());
        uv.addProperty("texture_height", this.strip.height());
        uv.add("uv", list("math.clamp(" + this.getFrame() + ", 0, " + (this.strip.count() - 1) + ") * " + this.strip.width(), "0"));
        uv.add("uv_size", list(number(this.strip.width()), number(this.strip.height())));
        billboard.add("size", list(scale + " * " + number(this.strip.width() / UNITS / SIZE), scale + " * " + number(this.strip.height() / UNITS / SIZE)));
        billboard.addProperty("facing_camera_mode", "rotate_xyz");
        billboard.add("uv", uv);
        components.add("minecraft:particle_appearance_billboard", billboard);

        JsonObject tinting = new JsonObject();
        JsonArray color = new JsonArray();
        String shift = this.next();
        String mixShift = this.next();
        String mixed = MineimatorProjectReader.flag(this.kind, "color_mix_enabled", false)
            ? "math.clamp(" + AGE + " / math.max(0.017, " + this.random("color_mix_time", 0) + "), 0, 1)"
            : "0";

        for (int i = 0; i < 3; i++)
        {
            String start = this.getColor("color", i, shift);

            if (!mixed.equals("0"))
            {
                start = "math.lerp(" + start + ", " + this.getColor("color_mix", i, mixShift) + ", " + mixed + ")";
            }

            color.add(start + " * " + number(this.tint[i] / 255D));
        }

        color.add("math.clamp(" + this.random("alpha", 0) + " + " + this.random("alpha_add", 0) + " * " + AGE + ", 0, 1)");
        tinting.add("color", color);
        components.add("minecraft:particle_appearance_tinting", tinting);
        components.add("minecraft:particle_appearance_lighting", new JsonObject());
    }

    private String getColor(String name, int channel, String random)
    {
        int shift = 16 - channel * 8;

        if (!MineimatorProjectReader.flag(this.kind, name + "_israndom", false))
        {
            return number(MineimatorMath.channel(this.getColor(name), shift) / 255D);
        }

        return "math.lerp(" + number(MineimatorMath.channel(this.getColor(name + "_random_start"), shift) / 255D) + ", " + number(MineimatorMath.channel(this.getColor(name + "_random_end"), shift) / 255D) + ", " + random + ")";
    }

    private int getColor(String name)
    {
        String text = MineimatorProjectReader.string(this.kind, name, "#FFFFFF");

        try
        {
            return Integer.parseInt(text.startsWith("#") ? text.substring(1) : text, 16);
        }
        catch (NumberFormatException exception)
        {
            return 0xFFFFFF;
        }
    }

    private boolean isSheet()
    {
        return !MineimatorProjectReader.string(this.kind, "temp_type", "").equals("template");
    }

    private boolean isAnimated()
    {
        return this.isSheet() || !MineimatorProjectReader.flag(this.kind, "sprite_template_still_frame", false);
    }

    private double getStart()
    {
        return this.isSheet() ? MineimatorProjectReader.number(this.kind, "sprite_frame_start", 0D) : MineimatorProjectReader.flag(this.kind, "sprite_template_reverse", false) ? this.strip.count() - 1D : 0D;
    }

    private double getEnd()
    {
        return this.isSheet() ? MineimatorProjectReader.number(this.kind, "sprite_frame_end", 0D) : MineimatorProjectReader.flag(this.kind, "sprite_template_reverse", false) ? 0D : this.strip.count() - 1D;
    }

    private String getFrame()
    {
        if (!this.isAnimated())
        {
            return MineimatorProjectReader.flag(this.kind, "sprite_template_random_frame", false) ? "math.floor(" + this.next() + " * " + this.strip.count() + ")" : "0";
        }

        double start = this.getStart() - this.strip.first();
        double way = this.getEnd() - this.getStart();

        if (way == 0D)
        {
            return number(start);
        }

        String progress = AGE + " * " + this.random("sprite_animation_speed", 0) + " / " + number(Math.abs(way));

        progress = switch ((int) MineimatorProjectReader.number(this.kind, "sprite_animation_onend", 0D))
        {
            case 0 -> "math.min(" + progress + ", 1)";
            case 1 -> "math.mod(" + progress + ", 1)";
            default -> "(1 - math.abs(math.mod(" + progress + ", 2) - 1))";
        };

        return "math.round(" + number(start) + " + " + number(way) + " * " + progress + ")";
    }

    private boolean isMoving(String name)
    {
        for (int i = 0; i < 3; i++)
        {
            if (!this.random(name, i).equals("0"))
            {
                return true;
            }
        }

        return false;
    }

    /** What slows it in a second, from how much of its speed it keeps. */
    private static String getDrag(String kept)
    {
        return "(math.ln(math.max(0.001, " + kept + ")) * " + number(-STEPS / ROOTS * PUSH) + ")";
    }

    /** A setting of the kind that can be a random one. */
    private String random(String name, int axis)
    {
        JsonElement value = this.kind.get(name);
        boolean list = value != null && value.isJsonArray();
        String extend = switch (name)
        {
            case "spd", "spd_add", "spd_mul" -> "spd_extend";
            default -> name + "_extend";
        };
        /* Without it, the settings of X are the ones of all the axes */
        int index = list && MineimatorProjectReader.flag(this.kind, extend, false) ? axis : 0;

        return this.random(
            name + axis, this.getNumber(name, index, name.endsWith("_mul") || name.equals("scale") || name.equals("alpha") ? 1D : 0D), this.getNumber(name + "_israndom", index, 0D) > 0D,
            this.getNumber(name + "_random_min", index, 0D), this.getNumber(name + "_random_max", index, 0D)
        );
    }

    private double getNumber(String name, int index, double fallback)
    {
        JsonElement value = this.kind.get(name);

        if (value != null && value.isJsonArray())
        {
            value = value.getAsJsonArray().size() > index ? value.getAsJsonArray().get(index) : null;
        }

        if (value == null || !value.isJsonPrimitive())
        {
            return fallback;
        }

        JsonPrimitive primitive = value.getAsJsonPrimitive();

        return primitive.isBoolean() ? (primitive.getAsBoolean() ? 1D : 0D) : primitive.isNumber() ? primitive.getAsDouble() : fallback;
    }

    /** The same name is always the same number for a particle. */
    private String random(String name, double value, boolean random, double min, double max)
    {
        if (!random || min == max)
        {
            return number(random ? min : value);
        }

        return "(" + number(min) + " + " + number(max - min) + " * " + getRandom(Math.floorMod(name.hashCode(), PRIMES.length * 4)) + ")";
    }

    private String next()
    {
        this.randoms += 5;

        return getRandom(this.randoms % (PRIMES.length * 4));
    }

    /** From 0 to 1. */
    private static String getRandom(int index)
    {
        String own = "variable.particle_random_" + (index % 4 + 1);
        int prime = PRIMES[index / 4];

        return prime == 1 ? own : "math.mod(" + own + " * " + prime + ", 1)";
    }

    private static JsonArray list(String... values)
    {
        JsonArray list = new JsonArray();

        for (String value : values)
        {
            list.add(value);
        }

        return list;
    }

    private static String paren(String text)
    {
        return "(" + text + ")";
    }

    private static String number(double value)
    {
        String text = String.format(Locale.ROOT, "%.5f", value).replaceAll("0+$", "").replaceAll("\\.$", "");

        /* A minus of its own can be right after another one */
        return text.equals("-0") ? "0" : text.startsWith("-") ? "(0 - " + text.substring(1) + ")" : text;
    }
}
