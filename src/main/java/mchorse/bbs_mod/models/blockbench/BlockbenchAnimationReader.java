package mchorse.bbs_mod.models.blockbench;

import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.AnimationPart;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.math.Constant;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.math.molang.expressions.MolangExpression;
import mchorse.bbs_mod.math.molang.expressions.MolangValue;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Turns the animations of a Blockbench project into the animations of a model. */
public final class BlockbenchAnimationReader
{
    private static final float TICKS = 20F;
    private static final float HANDLE = 0.1F;
    private static final String[] AXES = {"x", "y", "z"};
    private static final String RETURN = "return ";

    private final BlockbenchDocument document;
    private final MolangParser parser;
    private int failed;

    private BlockbenchAnimationReader(BlockbenchDocument document, MolangParser parser)
    {
        this.document = document;
        this.parser = parser;
    }

    /**
     * @param bones the name of each bone in the model, by its uuid in the project.
     * @return how many expressions could not be read, and stay at their value at rest.
     */
    public static int read(BlockbenchDocument document, Map<String, String> bones, Animations animations)
    {
        BlockbenchAnimationReader reader = new BlockbenchAnimationReader(document, animations.parser);

        for (JsonObject source : document.animations)
        {
            animations.add(reader.createAnimation(source, bones));
        }

        return reader.failed;
    }

    private Animation createAnimation(JsonObject source, Map<String, String> bones)
    {
        Animation animation = new Animation(BlockbenchDocument.text(source, "name"), this.parser);
        JsonObject animators = BlockbenchDocument.object(source, "animators");
        double last = 0D;

        for (Map.Entry<String, JsonElement> entry : animators.entrySet())
        {
            if (!entry.getValue().isJsonObject())
            {
                continue;
            }

            JsonObject animator = entry.getValue().getAsJsonObject();
            String bone = findBone(entry.getKey(), animator, animators, bones);

            if (bone == null)
            {
                continue;
            }

            AnimationPart part = new AnimationPart(this.parser);
            List<JsonObject> keyframes = BlockbenchDocument.objects(animator, "keyframes");

            this.fillChannel(keyframes, "position", 0F, part.x, part.y, part.z);
            this.fillChannel(keyframes, "scale", 1F, part.sx, part.sy, part.sz);
            this.fillChannel(keyframes, "rotation", 0F, part.rx, part.ry, part.rz);

            for (KeyframeChannel<MolangExpression> channel : part.channels)
            {
                last = Math.max(last, channel.getLength() / TICKS);
            }

            animation.parts.put(bone, part);
        }

        double length = BlockbenchDocument.number(source, "length", 0F);

        animation.setLength(length > 0D ? length : last);

        return animation;
    }

    /** An animator whose bone was made again is found by its name, unless the bone has one of its own. */
    private static String findBone(String uuid, JsonObject animator, JsonObject animators, Map<String, String> bones)
    {
        String bone = bones.get(uuid);
        String type = BlockbenchDocument.text(animator, "type");

        if (bone != null || !type.isEmpty() && !type.equals("bone"))
        {
            return bone;
        }

        String name = BlockbenchDocument.text(animator, "name");

        for (Map.Entry<String, String> entry : bones.entrySet())
        {
            if (entry.getValue().equals(name))
            {
                return animators.has(entry.getKey()) ? null : name;
            }
        }

        return null;
    }

    private void fillChannel(List<JsonObject> all, String name, float rest, KeyframeChannel<MolangExpression> x, KeyframeChannel<MolangExpression> y, KeyframeChannel<MolangExpression> z)
    {
        List<JsonObject> keyframes = new ArrayList<>();

        for (JsonObject keyframe : all)
        {
            if (BlockbenchDocument.text(keyframe, "channel").equals(name) && !BlockbenchDocument.objects(keyframe, "data_points").isEmpty())
            {
                keyframes.add(keyframe);
            }
        }

        keyframes.sort(Comparator.comparingDouble((keyframe) -> BlockbenchDocument.number(keyframe, "time", 0F)));

        List<KeyframeChannel<MolangExpression>> channels = List.of(x, y, z);

        for (int axis = 0; axis < AXES.length; axis++)
        {
            boolean flipped = this.document.flippedAnimations && (name.equals("position") && axis == 0 || name.equals("rotation") && axis < 2);

            this.fillAxis(keyframes, axis, rest, flipped, channels.get(axis));
        }
    }

    /**
     * A segment has the interpolation of its last keyframe here, and one that depends on both in Blockbench. A keyframe
     * with two values is one for each value, with nothing between them.
     */
    private void fillAxis(List<JsonObject> keyframes, int axis, float rest, boolean flipped, KeyframeChannel<MolangExpression> channel)
    {
        for (int i = 0; i < keyframes.size(); i++)
        {
            JsonObject keyframe = keyframes.get(i);
            List<JsonObject> points = BlockbenchDocument.objects(keyframe, "data_points");
            IInterp in = i == 0 ? Interpolations.LINEAR : getInterpolation(keyframes.get(i - 1), keyframe);
            IInterp out = i == keyframes.size() - 1 ? Interpolations.LINEAR : getInterpolation(keyframe, keyframes.get(i + 1));
            float tick = BlockbenchDocument.number(keyframe, "time", 0F) * TICKS;
            MolangExpression value = this.createValue(points.get(0), axis, rest, flipped);

            if (points.size() > 1 && tick > 0F)
            {
                float before = Math.nextDown(tick);

                /* The curve that arrives does not see the value that comes after the jump, nor the one that leaves the previous one */
                if (in == Interpolations.HERMITE)
                {
                    this.insert(channel, Math.nextDown(before), value, in, keyframe, axis, flipped);
                    this.insert(channel, before, value, Interpolations.LINEAR, keyframe, axis, flipped);
                }
                else
                {
                    this.insert(channel, before, value, in, keyframe, axis, flipped);
                }

                in = Interpolations.LINEAR;
            }

            if (points.size() > 1)
            {
                value = this.createValue(points.get(points.size() - 1), axis, rest, flipped);
            }

            this.insert(channel, tick, value, in, keyframe, axis, flipped);

            if (points.size() > 1 && out == Interpolations.HERMITE)
            {
                this.insert(channel, Math.nextUp(tick), value, Interpolations.LINEAR, keyframe, axis, flipped);
            }
        }
    }

    private void insert(KeyframeChannel<MolangExpression> channel, float tick, MolangExpression value, IInterp interp, JsonObject source, int axis, boolean flipped)
    {
        Keyframe<MolangExpression> keyframe = channel.get(channel.insert(tick, value));
        float sign = flipped ? -1F : 1F;

        keyframe.getInterpolation().setInterp(interp);

        if (BlockbenchDocument.text(source, "interpolation").equals("bezier"))
        {
            keyframe.lx = Math.max(0F, -getHandle(source, "bezier_left_time", axis, -HANDLE)) * TICKS;
            keyframe.ly = getHandle(source, "bezier_left_value", axis, 0F) * sign;
            keyframe.rx = Math.max(0F, getHandle(source, "bezier_right_time", axis, HANDLE)) * TICKS;
            keyframe.ry = getHandle(source, "bezier_right_value", axis, 0F) * sign;
        }
        else
        {
            keyframe.lx = keyframe.rx = HANDLE * TICKS;
        }
    }

    private static float getHandle(JsonObject keyframe, String key, int axis, float fallback)
    {
        JsonArray array = BlockbenchDocument.array(keyframe, key);

        return axis < array.size() ? BlockbenchDocument.number(array.get(axis), fallback) : fallback;
    }

    private static IInterp getInterpolation(JsonObject from, JsonObject to)
    {
        String a = BlockbenchDocument.text(from, "interpolation");
        String b = BlockbenchDocument.text(to, "interpolation");

        if (a.equals("step"))
        {
            return Interpolations.CONST;
        }

        if (a.equals("catmullrom") || b.equals("catmullrom"))
        {
            return Interpolations.HERMITE;
        }

        return a.equals("bezier") || b.equals("bezier") ? Interpolations.BEZIER : Interpolations.LINEAR;
    }

    private MolangExpression createValue(JsonObject point, int axis, float rest, boolean flipped)
    {
        String source = BlockbenchDocument.text(point, AXES[axis]).trim();

        if (source.isEmpty())
        {
            return this.createConstant(rest);
        }

        try
        {
            double value = Double.parseDouble(source);

            return this.createConstant(flipped && value != 0D ? -value : value);
        }
        catch (NumberFormatException notNumber)
        {}

        try
        {
            return this.parser.parseExpression(flipped ? negate(source) : source);
        }
        catch (Exception exception)
        {
            this.failed += 1;

            return this.createConstant(rest);
        }
    }

    private MolangExpression createConstant(double value)
    {
        return new MolangValue(this.parser, new Constant(value));
    }

    /** Only what the expression gives back changes its sign, not the statements before it. */
    static String negate(String expression)
    {
        String source = expression.trim();

        while (source.endsWith(";"))
        {
            source = source.substring(0, source.length() - 1).trim();
        }

        int start = source.lastIndexOf(';') + 1;
        String statement = source.substring(start).trim();
        String prefix = source.substring(0, start);

        if (statement.toLowerCase().startsWith(RETURN))
        {
            prefix += RETURN;
            statement = statement.substring(RETURN.length()).trim();
        }

        return prefix + "-(" + statement + ")";
    }
}
