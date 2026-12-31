package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.api.film.FilmEdits;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import org.joml.Vector3f;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Collection;

/** Keyframes of poses from a few bones, in degrees and without having to write the rest of the pose. */
public final class FilmPoses
{
    public static JsonSchemaBuilder createSchema()
    {
        JsonSchemaBuilder bone = new JsonSchemaBuilder()
            .string("bone", "Name of the bone")
            .optional()
            .data("rotate", "[x, y, z] in degrees")
            .data("translate", "[x, y, z] in the units of the model, 16 to a block")
            .data("scale", "[x, y, z]")
            .data("bend", "[x, y, z] in degrees, for models whose limbs bend");
        JsonSchemaBuilder pose = new JsonSchemaBuilder()
            .number("tick", "Tick of the film")
            .objects("bones", "Bones that change; the others stay as they are at that tick", bone)
            .optional()
            .string("interpolation", "Id of bbs_catalog for the way to the next pose")
            .bool("reset", "Start from the rest pose instead of the one that is there at that tick");

        return new JsonSchemaBuilder()
            .integer("replay", "Index of the replay", 0L, 100000L)
            .objects("poses", "Poses, in order", pose)
            .optional()
            .string("channel", "Channel of poses, \"pose\" by default. The ones called pose_overlay go on top of it");
    }

    /** @param bones the bones of the model, or an empty list when they are not known */
    public static int apply(Film film, JsonObject arguments, Collection<String> bones)
    {
        Replay replay = FilmOperations.getReplay(film, McpArguments.getInt(arguments, "replay", 0));
        String id = McpArguments.getString(arguments, "channel", "pose");
        KeyframeChannel<?> channel = FilmEdits.getChannel(replay, id);

        if (channel.getFactory() != KeyframeFactories.POSE)
        {
            throw new McpToolException("The channel " + id + " does not have poses");
        }

        JsonArray poses = arguments.getAsJsonArray("poses");

        for (JsonElement element : poses)
        {
            JsonObject entry = element.getAsJsonObject();
            float tick = entry.get("tick").getAsFloat();
            Pose pose = McpArguments.getBool(entry, "reset", false) ? new Pose() : getPose(replay, channel, id, tick);

            for (JsonElement bone : entry.getAsJsonArray("bones"))
            {
                applyBone(pose, bone.getAsJsonObject(), bones);
            }

            FilmEdits.insertKeyframe(channel, tick, KeyframeFactories.POSE.toData(pose), McpArguments.getString(entry, "interpolation", null));
        }

        return poses.size();
    }

    /** What the model shows at a tick: the keyframes, or the pose of the form while there are none */
    private static Pose getPose(Replay replay, KeyframeChannel<?> channel, String id, float tick)
    {
        Object value = null;

        if (!channel.isEmpty())
        {
            value = channel.interpolate(tick);
        }
        else if (replay.form.get() != null && replay.form.get().get(id) instanceof BaseValueBasic<?> property)
        {
            value = property.get();
        }

        return value instanceof Pose pose ? pose.copy() : new Pose();
    }

    private static void applyBone(Pose pose, JsonObject entry, Collection<String> bones)
    {
        String name = entry.get("bone").getAsString();

        if (!bones.isEmpty() && !bones.contains(name))
        {
            throw new McpToolException("The model has no bone " + name + ". It has " + String.join(", ", bones));
        }

        PoseTransform transform = pose.get(name);

        if (entry.has("rotate"))
        {
            transform.rotationMode = PoseTransform.RotationMode.EULER;
            transform.rotate2.zero();
            transform.rotate.set(getVector(entry, "rotate").mul(MathUtils.toRad(1F)));
        }

        if (entry.has("translate"))
        {
            transform.translate.set(getVector(entry, "translate"));
        }

        if (entry.has("scale"))
        {
            transform.scale.set(getVector(entry, "scale"));
        }

        if (entry.has("bend"))
        {
            transform.bend.set(getVector(entry, "bend"));
        }
    }

    private static Vector3f getVector(JsonObject entry, String name)
    {
        double[] numbers = McpArguments.getNumbers(entry, name, 3);

        return new Vector3f((float) numbers[0], (float) numbers[1], (float) numbers[2]);
    }

    private FilmPoses()
    {}
}
