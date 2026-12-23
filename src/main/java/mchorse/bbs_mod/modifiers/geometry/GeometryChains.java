package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * What the geometry modifiers do to each bone of a form in one draw: the effects of the {@link GeometryTable} prepared for the pose that is drawn.
 * It is made once per draw, and all its passes ask it, so they see the same shape. Zero-UI.
 */
public final class GeometryChains
{
    private final Map<String, GeometryChain> bones = new HashMap<>();
    private final Map<String, GeometryChain> bodyParts = new HashMap<>();
    /** The modifiers that take along the body parts of each bone. */
    private final Map<String, Set<String>> takers = new HashMap<>();
    private final Set<String> above;

    /**
     * @param table  the table of the form, or {@code null} when it has none
     * @param source the bones of the form as they are posed
     * @param above  the modifiers that already take this form along, as a body part ({@link #takers} of the form it hangs from); empty for one that hangs
     *               from none. They do nothing else to it, also when it was chosen by itself: a limb chosen inside another joins it
     * @return the chains, or {@code null} when no modifier has to do with the shape of the form
     */
    public static GeometryChains of(GeometryTable table, GeometrySource source, GeometryContext context, Set<String> above)
    {
        if (table == null && above.isEmpty())
        {
            return null;
        }

        GeometryChains chains = new GeometryChains(above);

        if (table != null)
        {
            chains.prepare(table, source, context);
        }

        return chains;
    }

    /** Adds what is drawn with some bones; a bone is measured once, whatever the number of pieces it is in. */
    private static void gather(
        List<String> bones, Function<String, List<GeometryPiece.Part>> source, Map<String, List<GeometryPiece.Part>> known, List<GeometryPiece.Part> out
    )
    {
        for (String bone : bones)
        {
            out.addAll(known.computeIfAbsent(bone, source));
        }
    }

    private static void append(Map<String, GeometryChain> chains, List<String> bones, GeometryDeform deform)
    {
        /* The bones that went through the same deforms until now go on sharing one chain */
        Map<GeometryChain, GeometryChain> longer = new IdentityHashMap<>();

        for (String bone : bones)
        {
            chains.put(bone, longer.computeIfAbsent(chains.get(bone), (before) -> new GeometryChain(before, deform)));
        }
    }

    private GeometryChains(Set<String> above)
    {
        this.above = above;
    }

    private void prepare(GeometryTable table, GeometrySource source, GeometryContext context)
    {
        Map<String, List<GeometryPiece.Part>> parts = new HashMap<>();
        Map<String, List<GeometryPiece.Part>> hanging = new HashMap<>();

        for (GeometryTable.Entry entry : table.entries())
        {
            if (this.above.contains(entry.modifier()))
            {
                continue;
            }

            for (PieceReach.Piece reached : entry.reach().pieces(source.bones(), source::parent))
            {
                List<GeometryPiece.Part> drawn = new ArrayList<>();

                gather(reached.bones(), source::parts, parts, drawn);

                if (reached.bodyParts())
                {
                    gather(reached.bones(), source::bodyParts, hanging, drawn);
                    this.take(reached.bones(), entry.modifier());
                }

                /* Nothing to measure nor to draw */
                if (drawn.isEmpty())
                {
                    continue;
                }

                GeometryDeform deform = entry.effect().prepare(new GeometryPiece(reached.bones(), drawn, reached.weight()), context);

                if (deform != null)
                {
                    this.add(reached, deform);
                }
            }
        }
    }

    private void take(List<String> bones, String modifier)
    {
        for (String bone : bones)
        {
            this.takers.computeIfAbsent(bone, (key) -> new HashSet<>(this.above)).add(modifier);
        }
    }

    private void add(PieceReach.Piece piece, GeometryDeform deform)
    {
        append(this.bones, piece.bones(), deform);

        if (piece.bodyParts())
        {
            append(this.bodyParts, piece.bones(), deform);
        }
    }

    /**
     * @param bone a bone, or {@link PieceReach#FORM} for a form without them
     * @return what is done to it, its armor and its held item, or {@code null} when they are drawn as they are
     */
    public GeometryChain bone(String bone)
    {
        return this.bones.get(bone);
    }

    /**
     * What a body part is drawn with besides its own modifiers, which act before: it goes in front of the matrix that places it. A modifier that leaves
     * the body parts out is not in it.
     *
     * @param bone the bone it hangs from, or {@link PieceReach#FORM} for none
     */
    public GeometryChain bodyParts(String bone)
    {
        return this.bodyParts.get(bone);
    }

    /** @return the modifiers that take along the body parts that hang from a bone, by instance id: what they are asked not to do again by themselves */
    public Set<String> takers(String bone)
    {
        return this.takers.getOrDefault(bone, this.above);
    }
}
