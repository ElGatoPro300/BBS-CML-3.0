package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.motion.MotionPace;
import mchorse.bbs_mod.modifiers.motion.MotionPath;
import mchorse.bbs_mod.modifiers.motion.PieceMotion;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The smear of a piece whose limbs move by themselves. What each limb does next to the one it hangs from smears it, with everything that hangs from it, and
 * nothing else; what the one it hangs from does is added to that. So an arm that swings leaves the body alone, and a body that dashes takes the arm along.
 * Zero-UI.
 */
final class SmearLimbs implements GeometryDeform
{
    private final GeometryPiece piece;
    private final String top;
    private final SmearNoise noise;
    private final float squash;
    private final float lead;
    /** By the limb whose own motion it is. */
    private final Map<String, List<SmearPull>> pulls = new HashMap<>();
    /** By the nearest limb with a motion of its own, so the ones that only go along with it share its deform. */
    private final Map<String, GeometryDeform> made = new HashMap<>();

    /** @return the deform, or {@code null} when nothing of the piece moves enough */
    static GeometryDeform of(SmearEffect effect, GeometryPiece piece, MotionPath path, boolean curved)
    {
        SmearLimbs limbs = new SmearLimbs(effect, piece);

        limbs.prepare(effect, path, curved);

        return limbs.pulls.isEmpty() ? null : limbs;
    }

    private SmearLimbs(SmearEffect effect, GeometryPiece piece)
    {
        this.piece = piece;
        this.top = piece.top();
        this.noise = effect.noise();
        this.squash = effect.squash();
        this.lead = effect.lead();
    }

    private void prepare(SmearEffect effect, MotionPath path, boolean curved)
    {
        Map<String, List<GeometryPiece.Part>> hanging = new HashMap<>();

        for (GeometryPiece.Part part : this.piece.parts())
        {
            for (String limb : this.piece.upFrom(part.bone(), this.top))
            {
                hanging.computeIfAbsent(limb, (key) -> new ArrayList<>()).add(part);
            }
        }

        Map<String, GeometryPiece> moved = new HashMap<>();
        Map<String, List<PieceMotion.Leg>> legs = new HashMap<>();

        hanging.forEach((limb, parts) ->
        {
            MotionPath way = limb.equals(this.top) ? path : path.within(this.piece.parents().getOrDefault(limb, this.top));

            if (!way.isStill(limb))
            {
                moved.put(limb, this.piece.limb(limb, parts));
                legs.put(limb, PieceMotion.legs(moved.get(limb), way));
            }
        });

        Map<String, Float> longest = this.longest(hanging.keySet(), legs);
        /* The limbs of a runner are fast because he runs: how fast they are is seen from what they all go with */
        MotionPace own = new MotionPace(path.within(this.top), effect.motion().tolerance());
        MotionPace seen = new MotionPace(path, effect.motion().tolerance());

        moved.forEach((limb, piece) ->
        {
            float factor = limb.equals(this.top) ? seen.factor(piece.parts()) : own.factor(hanging.get(limb));
            List<SmearPull> pulls = factor > 0F ? effect.pulls(piece, legs.get(limb), factor, longest.get(limb), curved ? limb : null) : List.of();

            if (!pulls.isEmpty())
            {
                this.pulls.put(limb, pulls);
            }
        });
    }

    /** How long, in blocks, the motions that are added up are for the one that goes the furthest among what hangs from each limb. */
    private Map<String, Float> longest(Collection<String> limbs, Map<String, List<PieceMotion.Leg>> legs)
    {
        Map<String, Float> longest = new HashMap<>();

        for (String limb : limbs)
        {
            List<String> up = this.piece.upFrom(limb, this.top);
            float all = 0F;

            for (String each : up)
            {
                all += SmearEffect.longest(legs.getOrDefault(each, List.of()));
            }

            for (String each : up)
            {
                longest.merge(each, all, Math::max);
            }
        }

        return longest;
    }

    @Override
    public GeometryDeform of(String bone)
    {
        List<SmearPull> all = new ArrayList<>();
        String nearest = null;

        for (String limb : this.piece.upFrom(bone, this.top))
        {
            List<SmearPull> pulls = this.pulls.get(limb);

            if (pulls != null)
            {
                nearest = nearest == null ? limb : nearest;
                all.addAll(pulls);
            }
        }

        return nearest == null ? null : this.made.computeIfAbsent(nearest, (key) -> this.join(all));
    }

    /** @param pulls from the one of the limb itself to the one of what everything hangs from */
    private GeometryDeform join(List<SmearPull> pulls)
    {
        SmearDeform simple = SmearDeform.sum(pulls);

        return pulls.get(0).curve() == null ? simple : new SmearCurve(pulls, this.lead, this.squash, this.noise, simple.matrix());
    }

    /** It is asked for by bone. */
    @Override
    public Matrix4f matrix()
    {
        return null;
    }
}
