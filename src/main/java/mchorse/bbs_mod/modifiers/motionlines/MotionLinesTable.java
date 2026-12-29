package mchorse.bbs_mod.modifiers.motionlines;

import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerReach;
import mchorse.bbs_mod.modifiers.runtime.ModifierCapabilities;
import mchorse.bbs_mod.modifiers.runtime.ModifierCapability;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The motion lines the modifiers of a form ask for in one frame, in stack order. Zero-UI. */
public final class MotionLinesTable
{
    /** The key the table of a form is read with; {@code null} there when no modifier draws lines on the form. */
    public static final ModifierCapability<MotionLinesTable> CAPABILITY = ModifierCapabilities.register(
        "motion_lines", IMotionLinesModifier.class, MotionLinesTable::new,
        (modifier, table, place, env, pass) -> modifier.contributeMotionLines(new MotionLinesTarget(pass.form(), table, place.prefix(), pass.visited()), env),
        ModifierCapabilities.unless(MotionLinesTable::isEmpty)
    );

    /**
     * @param modifier the instance id of the modifier it comes from
     * @param all      how its lines are
     * @param limbs    how they are on the chosen limbs that have values of their own, by the name of the limb. All of them look at the motion in the same way
     * @param reach    the pieces of the form the lines leave from
     * @param layers   the render layers the lines belong to
     * @param before   the modifiers that come before in the stack, by instance id: the lines leave from the shape those give the form
     */
    public record Entry(String modifier, MotionLinesSettings all, Map<String, MotionLinesSettings> limbs, PieceReach reach, RenderLayerReach layers, Set<String> before)
    {
        public Entry
        {
            limbs = Map.copyOf(limbs);
            before = Set.copyOf(before);
        }

        /** @param limb the one that brings a piece in ({@link PieceReach.Piece#limb}) */
        public MotionLinesSettings settings(String limb)
        {
            return this.limbs.getOrDefault(limb, this.all);
        }

        /** The same without what was chosen in the Limb scope. */
        Entry formOnly()
        {
            return new Entry(this.modifier, this.all, Map.of(), this.reach.formOnly(), this.layers, this.before);
        }

        /** What a body part that hangs from a piece has as one of its own. */
        Entry apart(PieceReach.Piece piece)
        {
            return new Entry(this.modifier, this.settings(piece.limb()), Map.of(), PieceReach.whole(piece.weight()), this.layers, this.before);
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    public void contribute(Entry entry)
    {
        if (!entry.reach().isNone())
        {
            this.entries.add(entry);
        }
    }

    public List<Entry> entries()
    {
        return Collections.unmodifiableList(this.entries);
    }

    public boolean isEmpty()
    {
        return this.entries.isEmpty();
    }

    /** @return how far back the motion of the form has to be known, in ticks: the longest window; under 0 when there are no lines */
    public float motionWindow()
    {
        float window = -1F;

        for (Entry entry : this.entries)
        {
            window = Math.max(window, entry.all().motion().reach());
        }

        return window;
    }
}
