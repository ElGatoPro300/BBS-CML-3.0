package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.motion.MotionPace;
import mchorse.bbs_mod.modifiers.motion.MotionPath;
import mchorse.bbs_mod.modifiers.motion.MotionSpells;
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
    private final SmearEffect effect;
    private final boolean mesh;
    private final List<Float> held;
    /** By the limb whose own motion it is. */
    private final Map<String, List<SmearPull>> pulls = new HashMap<>();
    /** By the nearest limb with a motion of its own, so the ones that only go along with it share its deform. */
    private final Map<String, GeometryDeform> made = new HashMap<>();

    /**
     * @param longer the way further back than the window, for one that comes in little by little, or {@code null}
     * @param mesh   whether it is drawn as faces that can be cut and moved
     * @param held   as in {@link SmearPull}
     * @return the deform, or {@code null} when nothing of the piece moves enough
     */
    static GeometryDeform of(SmearEffect effect, GeometryPiece piece, MotionPath path, MotionPath longer, boolean mesh, List<Float> held)
    {
        SmearLimbs limbs = new SmearLimbs(effect, piece, mesh, held);

        limbs.prepare(path, longer);

        return limbs.pulls.isEmpty() ? null : limbs;
    }

    private SmearLimbs(SmearEffect effect, GeometryPiece piece, boolean mesh, List<Float> held)
    {
        this.piece = piece;
        this.top = piece.top();
        this.effect = effect;
        this.mesh = mesh;
        this.held = held;
    }

    private void prepare(MotionPath path, MotionPath longer)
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
            MotionPath way = this.wayOf(limb, path);

            if (!way.isStill(limb))
            {
                moved.put(limb, this.piece.limb(limb, parts));
                legs.put(limb, PieceMotion.legs(moved.get(limb), way));
            }
        });

        Map<String, Float> longest = this.longest(hanging.keySet(), legs);
        /* The limbs of a runner are fast because he runs: how fast they are is seen from what they all go with */
        MotionPace own = new MotionPace(path.within(this.top), this.effect.motion().tolerance());
        MotionPace seen = new MotionPace(path, this.effect.motion().tolerance());
        MotionPace ownLonger = longer == null ? null : new MotionPace(longer.within(this.top), this.effect.motion().tolerance());
        MotionPace seenLonger = longer == null ? null : new MotionPace(longer, this.effect.motion().tolerance());

        moved.forEach((limb, piece) ->
        {
            boolean isTop = limb.equals(this.top);
            List<GeometryPiece.Part> parts = isTop ? piece.parts() : hanging.get(limb);
            SmearStart start = longer == null ? null : this.startOf(piece, this.wayOf(limb, path), this.wayOf(limb, longer), isTop ? seenLonger : ownLonger, parts);
            List<SmearPull> pulls = this.effect.pulls(piece, limb, legs.get(limb), isTop ? seen : own, parts, longest.get(limb), start, isTop ? this.held : List.of());

            if (!pulls.isEmpty())
            {
                this.pulls.put(limb, pulls);
            }
        });
    }

    /** What a limb does next to the one it hangs from. */
    private MotionPath wayOf(String limb, MotionPath path)
    {
        return limb.equals(this.top) ? path : path.within(this.piece.parents().getOrDefault(limb, this.top));
    }

    private SmearStart startOf(GeometryPiece limb, MotionPath way, MotionPath longer, MotionPace pace, List<GeometryPiece.Part> parts)
    {
        MotionSpells spells = new MotionSpells(longer, pace, parts, this.effect.motion().reach());

        return new SmearStart(way, spells.grown(this.effect.entry()), spells.before(PieceMotion.legs(limb, longer)));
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
                for (PieceMotion.Leg leg : legs.getOrDefault(each, List.of()))
                {
                    all += leg.motion().longest();
                }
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

        return nearest == null ? null : this.made.computeIfAbsent(nearest, (key) -> this.effect.join(all, this.mesh));
    }

    /** It is asked for by bone. */
    @Override
    public Matrix4f matrix()
    {
        return null;
    }
}
