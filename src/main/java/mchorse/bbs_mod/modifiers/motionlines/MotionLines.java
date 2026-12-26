package mchorse.bbs_mod.modifiers.motionlines;

import mchorse.bbs_mod.modifiers.geometry.GeometryCarrier;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometrySource;
import mchorse.bbs_mod.modifiers.motion.MotionPaths;
import mchorse.bbs_mod.modifiers.runtime.PieceHandOver;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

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
     * @param lines there is at least one
     */
    public record Group(MotionLinesTable.Entry entry, List<MotionLine> lines)
    {}

    private final PieceHandOver<MotionLinesTable.Entry> handOver;
    private final List<Group> groups = new ArrayList<>();
    /** The form as what its body parts hang from. One with nothing to draw takes nothing along by itself. */
    private GeometryCarrier carrier;

    /**
     * @param table  the table of the form, or {@code null} when it has none
     * @param source the bones of the form as they are posed
     * @param motion where the form comes from
     * @param above  what the form it hangs from says about it
     * @return {@code null} when no modifier gives lines to the form
     */
    public static MotionLines of(MotionLinesTable table, GeometrySource source, MotionPaths motion, MotionLinesAbove above)
    {
        if (table == null && above.apart().isEmpty())
        {
            return null;
        }

        MotionLines lines = new MotionLines(above);

        lines.prepare(table == null ? List.of() : table.entries(), source, motion, above);

        return lines;
    }

    private static void gather(List<String> bones, Function<String, List<GeometryPiece.Part>> source, Map<String, List<GeometryPiece.Part>> known, List<GeometryPiece.Part> out)
    {
        for (String bone : bones)
        {
            out.addAll(known.computeIfAbsent(bone, source));
        }
    }

    private MotionLines(MotionLinesAbove above)
    {
        this.handOver = new PieceHandOver<>(above.handled());
        this.carrier = above.carrier();
    }

    private void prepare(List<MotionLinesTable.Entry> own, GeometrySource source, MotionPaths motion, MotionLinesAbove above)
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
            entries.add(!above.handled().contains(entry.modifier()) ? entry : new MotionLinesTable.Entry(entry.modifier(), entry.settings(), entry.reach().formOnly(), entry.layers()));
        }

        for (MotionLinesTable.Entry entry : entries)
        {
            for (PieceReach.Piece piece : entry.reach().pieces(source.bones(), source::parent))
            {
                List<GeometryPiece.Part> drawn = new ArrayList<>();

                this.handOver.add(piece, entry.modifier(), new MotionLinesTable.Entry(entry.modifier(), entry.settings(), PieceReach.whole(piece.weight()), entry.layers()));
                gather(piece.bones(), source::parts, parts, drawn);

                if (piece.bodyParts() == PieceReach.BodyParts.ALONG)
                {
                    gather(piece.bones(), source::bodyParts, hanging, drawn);
                }

                if (drawn.isEmpty())
                {
                    continue;
                }

                List<MotionLine> lines = MotionLineTracer.trace(entry.settings(), new GeometryPiece(piece.bones(), drawn, piece.weight(), parents), piece.limb(), motion, above.carrier());

                if (!lines.isEmpty())
                {
                    this.groups.add(new Group(entry, lines));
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
