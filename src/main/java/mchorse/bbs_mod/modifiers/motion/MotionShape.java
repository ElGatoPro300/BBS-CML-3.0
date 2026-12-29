package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometrySource;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * How big what is drawn with each bone of a form is, next to that bone, so it can be told how fast it goes in any pose. {@link PieceReach#FORM} is what goes with none of them. Zero-UI.
 *
 * @param parents the bone each bone hangs from, or {@link PieceReach#FORM}
 * @param own     what is drawn with each bone, in the space of that bone
 * @param hung    the body parts that hang from it, the same way
 */
public record MotionShape(Map<String, String> parents, Map<String, List<GeometryPiece.Part>> own, Map<String, List<GeometryPiece.Part>> hung)
{
    /** Blocks: half the side of what a bone is taken for while its size is not known. */
    private static final double HALF = 0.25D;

    /**
     * @param source the form as it is drawn
     * @param bones  from each bone to the root of the form, in the same draw
     */
    public static MotionShape of(GeometrySource source, Map<String, Matrix4f> bones)
    {
        Map<String, List<GeometryPiece.Part>> own = new HashMap<>();
        Map<String, List<GeometryPiece.Part>> hung = new HashMap<>();
        Map<String, String> parents = parents(source.bones(), source::parent);

        for (String bone : names(parents))
        {
            Matrix4f back = new Matrix4f(bones.getOrDefault(bone, new Matrix4f())).invert();

            /* One with no size is not seen */
            if (back.isFinite())
            {
                own.put(bone, within(bone, back, source.parts(bone)));
                hung.put(bone, within(bone, back, source.bodyParts(bone)));
            }
        }

        return new MotionShape(parents, own, hung);
    }

    /** One that was not drawn yet: its bones are there, and not how big they are. */
    public static MotionShape unknown(Collection<String> bones, UnaryOperator<String> parent)
    {
        Map<String, String> parents = parents(bones, parent);
        Map<String, List<GeometryPiece.Part>> own = new HashMap<>();
        AABB box = new AABB(-HALF, -HALF, -HALF, HALF * 2D, HALF * 2D, HALF * 2D);

        for (String bone : bones.isEmpty() ? List.of(PieceReach.FORM) : bones)
        {
            own.put(bone, List.of(new GeometryPiece.Part(bone, box, new Matrix4f())));
        }

        return new MotionShape(parents, own, Map.of());
    }

    private static Map<String, String> parents(Collection<String> bones, UnaryOperator<String> parent)
    {
        Map<String, String> parents = new HashMap<>();
        Set<String> known = new HashSet<>(bones);

        for (String bone : bones)
        {
            String above = parent.apply(bone);

            parents.put(bone, above == null || !known.contains(above) ? PieceReach.FORM : above);
        }

        return parents;
    }

    private static List<String> names(Map<String, String> parents)
    {
        List<String> names = new ArrayList<>(parents.keySet());

        names.add(PieceReach.FORM);

        return names;
    }

    private static List<GeometryPiece.Part> within(String bone, Matrix4f back, List<GeometryPiece.Part> parts)
    {
        return parts.stream().map((part) -> new GeometryPiece.Part(bone, part.box(), new Matrix4f(back).mul(part.matrix()))).toList();
    }

    /** @return the bones, and {@link PieceReach#FORM} */
    List<String> names()
    {
        return names(this.parents);
    }

    /** @return the bones from one of them up to the form, both among them */
    List<String> up(String bone)
    {
        List<String> up = new ArrayList<>();

        for (String at = bone; !at.equals(PieceReach.FORM) && up.size() < this.parents.size(); at = this.parents.getOrDefault(at, PieceReach.FORM))
        {
            up.add(at);
        }

        up.add(PieceReach.FORM);

        return up;
    }

    /**
     * @param bones     where the bones are
     * @param bodyParts whether what hangs from them counts too
     * @return for each bone all that hangs from it, itself included, as one thing that moves as that bone does, in the space of the root
     */
    Map<String, List<GeometryPiece.Part>> hanging(Map<String, Matrix4f> bones, boolean bodyParts)
    {
        Map<String, List<GeometryPiece.Part>> hanging = new HashMap<>();

        for (String bone : this.names())
        {
            List<GeometryPiece.Part> parts = new ArrayList<>(this.own.getOrDefault(bone, List.of()));

            if (bodyParts)
            {
                parts.addAll(this.hung.getOrDefault(bone, List.of()));
            }

            Matrix4f place = bones.get(bone);

            for (GeometryPiece.Part part : parts)
            {
                Matrix4f matrix = place == null ? part.matrix() : new Matrix4f(place).mul(part.matrix());

                for (String limb : this.up(bone))
                {
                    hanging.computeIfAbsent(limb, (key) -> new ArrayList<>()).add(new GeometryPiece.Part(limb, part.box(), matrix));
                }
            }
        }

        return hanging;
    }
}
