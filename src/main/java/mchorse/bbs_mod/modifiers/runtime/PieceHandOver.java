package mchorse.bbs_mod.modifiers.runtime;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the modifiers that act on pieces ({@link PieceReach}) of a form do about the body parts that hang from each bone: which ones count on them already, and what
 * they do to them as pieces of their own. Zero-UI.
 *
 * @param <E> what a modifier does to a body part that goes apart
 */
public final class PieceHandOver<E>
{
    private final Set<String> above;
    private final Map<String, Set<String>> handled = new HashMap<>();
    private final Map<String, List<E>> apart = new HashMap<>();

    /** @param above the modifiers, by instance id, that count already on the form itself through what it hangs from */
    public PieceHandOver(Set<String> above)
    {
        this.above = above;
    }

    /** @param entry what the modifier does to the body parts of the piece when they are apart from it */
    public void add(PieceReach.Piece piece, String modifier, E entry)
    {
        if (piece.bodyParts() == PieceReach.BodyParts.OUT)
        {
            return;
        }

        for (String bone : piece.bones())
        {
            this.handled.computeIfAbsent(bone, (key) -> new HashSet<>(this.above)).add(modifier);

            if (piece.bodyParts() == PieceReach.BodyParts.APART)
            {
                this.apart.computeIfAbsent(bone, (key) -> new ArrayList<>()).add(entry);
            }
        }
    }

    /** The modifiers a body part of that bone does not do again when it, or a limb of it, was chosen too. */
    public Set<String> handled(String bone)
    {
        return this.handled.getOrDefault(bone, this.above);
    }

    public List<E> apart(String bone)
    {
        return this.apart.getOrDefault(bone, List.of());
    }
}
