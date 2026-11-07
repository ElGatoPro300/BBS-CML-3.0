package mchorse.bbs_mod.models.scene;

import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.AnimationPart;
import mchorse.bbs_mod.math.Constant;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.math.molang.expressions.MolangValue;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Pure scene-to-Emoticons retargeting, sampled at native 20 Hz.
 * Arm/hand conventions follow BBS SNB Addon (Glaxium, MIT); see licenses/BBS-SNB-Addon.md. */
public final class MixamoRetargeter
{
    private static final List<String> TARGETS = List.of("body", "low_body", "head", "left_arm", "right_arm",
        "low_left_arm", "low_right_arm", "low_left_arm.end", "low_right_arm.end", "left_leg", "right_leg", "low_left_leg", "low_leg_right");

    public static Animation convert(String name, ModelScene scene, MolangParser parser)
    {
        if (scene.clips().isEmpty()) return null;
        ModelScene.Clip clip = scene.clips().getFirst();
        if (!Float.isFinite(clip.duration()) || clip.duration() * 20F > 1000000F) throw new IllegalArgumentException("Mixamo animation exceeds sampling budget");
        Map<String, Integer> nodes = new HashMap<>();
        for (int index = 0; index < scene.nodes().size(); index++) nodes.put(normalize(scene.nodes().get(index).name()), index);
        if (!nodes.containsKey("hips")) return null;
        SceneRig rig = new SceneRig(scene);
        Animation result = new Animation(name, parser);
        result.setLength(clip.duration());
        int frames = Math.max(1, (int) Math.ceil(clip.duration() * 20F));

        Map<String, Vector3f> previous = new HashMap<>();
        Map<String, Quaternionf> inverseRest = new HashMap<>();
        for (Map.Entry<String, Integer> entry : nodes.entrySet())
        {
            inverseRest.put(entry.getKey(), scene.nodes().get(entry.getValue()).local().getUnnormalizedRotation(new Quaternionf()).normalize().conjugate());
        }
        for (String target : TARGETS) result.parts.put(target, new AnimationPart(parser));
        for (int frame = 0; frame <= frames; frame++)
        {
            float seconds = Math.min(frame / 20F, clip.duration());
            rig.reset();
            rig.apply(clip, seconds, 1F);
            Map<String, Quaternionf> rotations = new HashMap<>();
            for (Map.Entry<String, Integer> entry : nodes.entrySet())
            {
                Quaternionf animated = rig.bone(entry.getValue()).relBoneMat.getUnnormalizedRotation(new Quaternionf()).normalize();
                rotations.put(entry.getKey(), new Quaternionf(inverseRest.get(entry.getKey())).mul(animated).normalize());
            }
            for (String target : TARGETS)
            {
                AnimationPart part = result.parts.get(target);
                Vector3f euler = rotation(target, rotations).getEulerAnglesZYX(new Vector3f());
                Vector3f prior = previous.get(target);
                if (prior != null)
                {
                    euler.set(unwrap(euler.x, prior.x), unwrap(euler.y, prior.y), unwrap(euler.z, prior.z));
                }
                previous.put(target, new Vector3f(euler));
                float tick = seconds * 20F;
                part.rx.insert(tick, value(parser, euler.x));
                part.ry.insert(tick, value(parser, euler.y));
                part.rz.insert(tick, value(parser, euler.z));
                if (target.equals("body"))
                {
                    int hips = nodes.get("hips");
                    Vector3f offset = rig.bone(hips).relBoneMat.getTranslation(new Vector3f())
                        .sub(scene.nodes().get(hips).local().getTranslation(new Vector3f()));
                    part.x.insert(tick, value(parser, -offset.x));
                    part.y.insert(tick, value(parser, offset.y));
                    part.z.insert(tick, value(parser, -offset.z));
                }
            }
        }
        return result;
    }

    private static String normalize(String name)
    {
        int separator = name.lastIndexOf(':');
        if (separator >= 0) name = name.substring(separator + 1);
        if (name.toLowerCase(Locale.ROOT).startsWith("mixamorig_")) name = name.substring(10);
        return name.toLowerCase(Locale.ROOT);
    }

    private static Quaternionf get(Map<String, Quaternionf> values, String key)
    {
        return new Quaternionf(values.getOrDefault(key.toLowerCase(Locale.ROOT), new Quaternionf()));
    }

    private static Quaternionf rotation(String target, Map<String, Quaternionf> values)
    {
        return switch (target)
        {
            case "body" -> mirrorY(get(values, "hips"));
            case "low_body" -> mirrorY(get(values, "spine").mul(get(values, "spine1")).mul(get(values, "spine2")));
            case "head" -> get(values, "neck").mul(get(values, "head"));
            case "left_arm" -> arm(values, "left", false);
            case "right_arm" -> arm(values, "right", false);
            case "low_left_arm" -> arm(values, "left", true);
            case "low_right_arm" -> arm(values, "right", true);
            case "low_left_arm.end" -> hand(values, "left");
            case "low_right_arm.end" -> hand(values, "right");
            case "left_leg" -> get(values, "leftupleg");
            case "right_leg" -> get(values, "rightupleg");
            case "low_left_leg" -> get(values, "leftleg");
            case "low_leg_right" -> get(values, "rightleg");
            default -> new Quaternionf();
        };
    }

    private static Quaternionf arm(Map<String, Quaternionf> values, String side, boolean lower)
    {
        Quaternionf upper = get(values, side + "shoulder").mul(get(values, side + "arm"));
        Quaternionf forearm = new Quaternionf(upper).mul(get(values, side + "forearm"));
        Vector3f direction = armDirection(upper, side);
        Vector3f foreDirection = armDirection(forearm, side);
        float offset = side.equals("left") ? Math.max(0F, foreDirection.x) : Math.min(0F, foreDirection.x);
        direction.x += offset * 0.75F;
        Quaternionf mappedUpper = new Quaternionf().rotateTo(new Vector3f(0F, 1F, 0F), direction.normalize());
        if (!lower) return mappedUpper;
        if (!values.containsKey(side + "forearm")) return new Quaternionf();
        foreDirection.x += offset * 0.75F;
        mappedUpper.conjugate().transform(foreDirection.normalize());
        return new Quaternionf().rotateTo(new Vector3f(0F, 1F, 0F), foreDirection.normalize());
    }

    private static Vector3f armDirection(Quaternionf rotation, String side)
    {
        Vector3f vector = rotation.transform(new Vector3f(0F, 1F, 0F));
        return side.equals("left") ? new Vector3f(-vector.y, vector.z, -vector.x) : new Vector3f(vector.y, vector.z, vector.x);
    }

    private static Quaternionf hand(Map<String, Quaternionf> values, String side)
    {
        Quaternionf rotation = get(values, side + "hand");
        float x = rotation.x;
        rotation.x = -rotation.y;
        rotation.y = x;
        rotation.z = -rotation.z;
        if (side.equals("left")) rotation.x = -rotation.x;
        else rotation.y = -rotation.y;
        return rotation.normalize();
    }

    private static Quaternionf mirrorY(Quaternionf rotation)
    {
        rotation.x = -rotation.x;
        rotation.z = -rotation.z;
        return rotation;
    }

    private static float unwrap(float angle, float previous)
    {
        float circle = (float) Math.PI * 2F;
        while (angle - previous > Math.PI) angle -= circle;
        while (angle - previous < -Math.PI) angle += circle;
        return angle;
    }

    private static MolangValue value(MolangParser parser, float value)
    {
        return new MolangValue(parser, new Constant(value));
    }

    private MixamoRetargeter()
    {}
}
