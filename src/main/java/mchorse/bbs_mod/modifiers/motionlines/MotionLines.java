package mchorse.bbs_mod.modifiers.motionlines;

import mchorse.bbs_mod.modifiers.geometry.GeometryCarrier;
import mchorse.bbs_mod.modifiers.geometry.GeometryChains;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometrySource;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.motion.MotionPaths;
import mchorse.bbs_mod.modifiers.runtime.PieceHandOver;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import org.joml.Matrix3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * The lines of a form in one draw: the entries of the {@link MotionLinesTable} worked out for the pose that is drawn. They leave from the form as it is posed, whatever
 * the geometry modifiers do to its shape. Zero-UI.
 */
public final class MotionLines
{
    /**
     * The lines of a modifier on a piece.
     *
     * @param entry where they come from; the one of the form above for a body part that goes apart
     * @param settings how they are on that piece
     * @param lines there is at least one
     */
    public record Group(MotionLinesTable.Entry entry, MotionLinesSettings settings, List<MotionLine> lines)
    {}

    /** The weight up to which a copy hides a bone. */
    private static final float HIDDEN = 1.0E-3F;

    private final PieceHandOver<MotionLinesTable.Entry> handOver;
    private final List<Group> groups = new ArrayList<>();
    /** The form as what its body parts hang from. One with nothing to draw takes nothing along by itself. */
    private GeometryCarrier carrier;

    /**
     * @param table  the table of the form, or {@code null} when it has none
     * @param source the bones of the form as they are posed
     * @param motion where the form comes from
     * @param above  what the form it hangs from says about it
     * @param shown  how much is seen of each bone in this draw, 0 to 1 (a copy of some limbs), or {@code null} for all of it. The form is measured whole anyway, for its lines to be the ones it has
     * @param shapes what the modifiers with some instance ids do to the shape of the form in this draw, or {@code null} for nothing
     * @param mesh   whether its points are moved one by one
     * @param place  a number of the place of the form in its actor, 0 for the actor itself, so two body parts that are the same do not have the same lines
     * @return {@code null} when no modifier gives lines to the form
     */
    public static MotionLines of(MotionLinesTable table, GeometrySource source, MotionPaths motion, MotionLinesAbove above, Map<String, Float> shown, Function<Set<String>, GeometryChains> shapes, boolean mesh, int place)
    {
        if (table == null && above.apart().isEmpty())
        {
            return null;
        }

        MotionLines lines = new MotionLines(above);

        lines.prepare(table == null ? List.of() : table.entries(), source, motion, above, shown, shapes, mesh, place);

        return lines;
    }

    private static void gather(List<String> bones, Function<String, List<GeometryPiece.Part>> source, Map<String, List<GeometryPiece.Part>> known, List<GeometryPiece.Part> out)
    {
        for (String bone : bones)
        {
            out.addAll(known.computeIfAbsent(bone, source));
        }
    }

    /** Whether a copy leaves a bone out: it is hidden there, but not in the form the lines are the ones of. */
    private static boolean isLeftOut(String bone, Map<String, Float> shown)
    {
        return shown != null && !(shown.getOrDefault(bone, 0F) > HIDDEN);
    }

    private MotionLines(MotionLinesAbove above)
    {
        this.handOver = new PieceHandOver<>(above.handled());
        this.carrier = above.carrier();
    }

    /** @return the axes of the bone of a chosen limb, or {@code null} for the ones of the form */
    private static Matrix3f axesOf(PieceReach.Piece piece, GeometryPiece geometry, GeometrySource source)
    {
        boolean whole = piece.limb().equals(PieceReach.FORM) || piece.limb().equals(LimbTarget.SELF_SEGMENT);
        GeometryPiece.Part faces = whole ? null : source.faces(geometry.top());

        return faces == null ? null : new Matrix3f(faces.matrix());
    }

    private void prepare(
        List<MotionLinesTable.Entry> own, GeometrySource source, MotionPaths motion, MotionLinesAbove above, Map<String, Float> shown, Function<Set<String>, GeometryChains> shapes, boolean mesh, int place
    )
    {
        Map<String, List<GeometryPiece.Part>> parts = new HashMap<>();
        Map<String, List<GeometryPiece.Part>> hanging = new HashMap<>();
        Map<String, String> parents = new HashMap<>();
        List<MotionLinesTable.Entry> entries = new ArrayList<>(above.apart());

        for (String bone : source.bones())
        {
            String parent = source.parent(bone);

            parents.put(bone, parent == null ? PieceReach.FORM : parent);
        }

        for (MotionLinesTable.Entry entry : own)
        {
            /* What was chosen in the Limb scope has its lines already with the limb it hangs from */
            entries.add(!above.handled().contains(entry.modifier()) ? entry : entry.formOnly());
        }

        for (MotionLinesTable.Entry entry : entries)
        {
            GeometryChains chains = shapes.apply(entry.before());
            MotionLineShape shape = chains == null ? null : new MotionLineShape(chains, mesh);

            for (PieceReach.Piece piece : entry.reach().pieces(source.bones(), source::parent))
            {
                MotionLinesSettings settings = entry.settings(piece.limb());
                List<GeometryPiece.Part> drawn = new ArrayList<>();

                this.handOver.add(piece, entry.modifier(), entry.apart(piece));
                gather(piece.bones(), (bone) -> isLeftOut(bone, shown) ? source.parts(bone) : source.seen(bone), parts, drawn);

                if (piece.bodyParts() == PieceReach.BodyParts.ALONG)
                {
                    gather(piece.bones(), source::bodyParts, hanging, drawn);
                }

                /* A bone that goes apart is there because of the limb it hangs from, and has lines of its own */
                String name = piece.bodyParts() == PieceReach.BodyParts.APART ? piece.bones().get(0) : piece.limb();

                if (drawn.isEmpty() || !settings.isSeen())
                {
                    continue;
                }

                GeometryPiece geometry = new GeometryPiece(piece.bones(), drawn, piece.weight(), parents);
                List<MotionLine> lines = MotionLineTracer.trace(settings, geometry, axesOf(piece, geometry, source), place * 31 + name.hashCode(), motion, above.carrier(), shown, shape);

                if (!lines.isEmpty())
                {
                    this.groups.add(new Group(entry, settings, lines));
                }
            }
        }

        List<GeometryPiece.Part> all = parts.values().stream().flatMap(List::stream).toList();

        if (!all.isEmpty())
        {
            this.carrier = new GeometryCarrier(motion, all, above.carrier(), Set.of());
        }
    }

    public List<Group> groups()
    {
        return this.groups;
    }

    /** @return what a body part that hangs from a bone ({@link PieceReach#FORM} for none) has to know when its own lines are made */
    public MotionLinesAbove above(String bone)
    {
        return new MotionLinesAbove(this.handOver.handled(bone), this.handOver.apart(bone), this.carrier);
    }
}
