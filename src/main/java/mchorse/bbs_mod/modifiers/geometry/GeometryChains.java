package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleSupplier;
import java.util.function.Function;

/**
 * What the geometry modifiers do to each bone of a form in one draw: the effects of the {@link GeometryTable} prepared for the pose that is drawn.
 * It is made once per draw, and all its passes ask it, so they see the same shape. Zero-UI.
 */
public final class GeometryChains
{
    private final Map<String, GeometryChain> bones = new HashMap<>();
    /** For the body parts that are on the surface, and for the rest. */
    private final Hanging stuck = new Hanging();
    private final Hanging loose = new Hanging();
    private final GeometryAbove above;
    /** The form as what its body parts hang from. One with nothing to draw takes nothing along by itself. */
    private GeometryCarrier carrier;

    /** What is done to the body parts of each bone. */
    private static final class Hanging
    {
        private final Map<String, GeometryChain> chains = new HashMap<>();
        /** The modifiers that count on them, along with the bone or apart. */
        private final Map<String, Set<String>> handled = new HashMap<>();
        private final Map<String, List<GeometryTable.Entry>> apart = new HashMap<>();
    }

    /**
     * @param table  the table of the form, or {@code null} when it has none
     * @param source the bones of the form as they are posed
     * @param above  what the form it hangs from does about it ({@link #above(String)}), for a body part
     * @return the chains, or {@code null} when no modifier has to do with the shape of the form
     */
    public static GeometryChains of(GeometryTable table, GeometrySource source, GeometryContext context, GeometryAbove above)
    {
        if (table == null && above.isNone())
        {
            return null;
        }

        GeometryChains chains = new GeometryChains(above);

        chains.prepare(table == null ? List.of() : table.entries(), source, context.with(above.carrier()));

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

    /** @param grain for the faces of the form itself; {@code null} for its body parts, as each one has its own */
    private static void append(Map<String, GeometryChain> chains, List<String> bones, GeometryDeform deform, DoubleSupplier grain)
    {
        /* The bones that went through the same deforms until now go on sharing one chain */
        Map<GeometryDeform, Map<GeometryChain, GeometryChain>> longer = new IdentityHashMap<>();
        Map<GeometryDeform, GeometryDeform> grained = new IdentityHashMap<>();

        for (String bone : bones)
        {
            GeometryDeform given = deform.of(bone);

            if (given != null)
            {
                GeometryDeform own = grain == null ? given : grained.computeIfAbsent(given, (key) -> key.grained(grain));

                chains.put(bone, longer.computeIfAbsent(own, (key) -> new IdentityHashMap<>()).computeIfAbsent(chains.get(bone), (before) -> new GeometryChain(before, own)));
            }
        }
    }

    private static void hang(Hanging hanging, PieceReach.Piece piece, GeometryDeform deform)
    {
        if (piece.bodyParts() == PieceReach.BodyParts.ALONG)
        {
            append(hanging.chains, piece.bones(), deform, null);
        }
    }

    private GeometryChains(GeometryAbove above)
    {
        this.above = above;
        this.carrier = above.carrier();
    }

    private void prepare(List<GeometryTable.Entry> own, GeometrySource source, GeometryContext context)
    {
        Map<String, List<GeometryPiece.Part>> parts = new HashMap<>();
        Map<String, List<GeometryPiece.Part>> hanging = new HashMap<>();
        Map<String, String> parents = new HashMap<>();
        List<GeometryTable.Entry> entries = new ArrayList<>(this.above.apart());
        Set<String> shaping = new HashSet<>();

        for (String bone : source.bones())
        {
            String parent = source.parent(bone);

            parents.put(bone, parent == null ? PieceReach.FORM : parent);
        }

        for (GeometryTable.Entry entry : own)
        {
            boolean handled = this.above.handled().contains(entry.modifier());

            /* One that sticks them has done all there is to do, in the Form scope too */
            if (!handled || !this.above.stuck() || !entry.effect().sticksBodyParts())
            {
                entries.add(handled ? new GeometryTable.Entry(entry.modifier(), entry.effect(), entry.reach().formOnly()) : entry);
            }
        }

        for (GeometryTable.Entry entry : entries)
        {
            for (PieceReach.Piece piece : entry.reach().pieces(source.bones(), source::parent))
            {
                GeometryEffect effect = entry.effect().of(piece.limb());
                PieceReach.Piece over = effect.sticksBodyParts() ? piece.along() : piece;
                List<GeometryPiece.Part> drawn = new ArrayList<>();

                gather(piece.bones(), source::parts, parts, drawn);

                this.handle(this.loose, piece, entry.modifier(), effect);
                this.handle(this.stuck, over, entry.modifier(), effect);

                /* The ones that are only stuck to it do not change its shape: something big would */
                if (piece.bodyParts() == PieceReach.BodyParts.ALONG)
                {
                    gather(piece.bones(), source::bodyParts, hanging, drawn);
                }

                /* Nothing to measure nor to draw */
                if (drawn.isEmpty())
                {
                    continue;
                }

                GeometryDeform deform = effect.prepare(new GeometryPiece(piece.bones(), drawn, piece.weight(), parents), context.of(entry.modifier()));

                if (deform != null)
                {
                    shaping.add(entry.modifier());
                    append(this.bones, piece.bones(), deform, source::grain);
                    hang(this.loose, piece, deform);
                    hang(this.stuck, over, deform);
                }
            }
        }

        List<GeometryPiece.Part> all = parts.values().stream().flatMap(List::stream).toList();

        if (!all.isEmpty() && context.motion() != null)
        {
            this.carrier = new GeometryCarrier(context.motion(), all, context.carrier(), shaping);
        }

        if (this.above.along() != null)
        {
            List<String> bones = new ArrayList<>(source.bones());

            /* All of it hangs from the limb, and so does what hangs from it */
            bones.add(PieceReach.FORM);
            append(this.bones, bones, this.above.along(), source::grain);
            append(this.loose.chains, bones, this.above.along(), null);
            append(this.stuck.chains, bones, this.above.along(), null);
        }
    }

    /** Keeps what a piece does about the body parts that hang from it, for when they are drawn. */
    private void handle(Hanging hanging, PieceReach.Piece piece, String modifier, GeometryEffect effect)
    {
        if (piece.bodyParts() == PieceReach.BodyParts.OUT)
        {
            return;
        }

        for (String bone : piece.bones())
        {
            hanging.handled.computeIfAbsent(bone, (key) -> new HashSet<>(this.above.handled())).add(modifier);

            if (piece.bodyParts() == PieceReach.BodyParts.APART)
            {
                hanging.apart.computeIfAbsent(bone, (key) -> new ArrayList<>())
                    .add(new GeometryTable.Entry(modifier, effect, PieceReach.whole(piece.weight())));
            }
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
     * What is done to a body part besides its own modifiers, which act before, in the space of the root of this form: a matrix goes in front of the one that
     * places it, and its points go through the rest by themselves ({@link GeometryAbove#along}). A modifier they do not go along with is not in it.
     *
     * @param bone  the bone it hangs from, or {@link PieceReach#FORM} for none
     * @param stuck whether it is on the surface of the form
     */
    public GeometryChain bodyParts(String bone, boolean stuck)
    {
        return (stuck ? this.stuck : this.loose).chains.get(bone);
    }

    /**
     * @param stuck as in {@link #bodyParts}
     * @return what a body part that hangs from a bone has to know when its own chains are made
     */
    public GeometryAbove above(String bone, boolean stuck)
    {
        Hanging hanging = stuck ? this.stuck : this.loose;

        return new GeometryAbove(hanging.handled.getOrDefault(bone, this.above.handled()), hanging.apart.getOrDefault(bone, List.of()), null, this.carrier, stuck || this.above.stuck());
    }
}
