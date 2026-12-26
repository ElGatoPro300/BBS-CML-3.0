package mchorse.bbs_mod.modifiers.motionlines;

import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerReach;
import mchorse.bbs_mod.modifiers.runtime.ModifierCapabilities;
import mchorse.bbs_mod.modifiers.runtime.ModifierCapability;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The motion lines the modifiers of a form ask for in one frame, in stack order. Zero-UI. */
public final class MotionLinesTable
{
    /** The key the table of a form is read with; {@code null} there when no modifier draws lines on the form. */
    public static final ModifierCapability<MotionLinesTable> CAPABILITY = ModifierCapabilities.register(
        "motion_lines", IMotionLinesModifier.class, MotionLinesTable::new,
        (modifier, table, place, env, pass) -> modifier.contributeMotionLines(new MotionLinesTarget(pass.form(), table, place.prefix()), env),
        ModifierCapabilities.unless(MotionLinesTable::isEmpty)
    );

    /**
     * @param modifier the instance id of the modifier it comes from
     * @param reach    the pieces of the form the lines leave from
     * @param layers   the render layers the lines belong to
     */
    public record Entry(String modifier, MotionLinesSettings settings, PieceReach reach, RenderLayerReach layers)
    {}

    private final List<Entry> entries = new ArrayList<>();

    public void contribute(String modifier, MotionLinesSettings settings, PieceReach reach, RenderLayerReach layers)
    {
        if (!reach.isNone())
        {
            this.entries.add(new Entry(modifier, settings, reach, layers));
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
            window = Math.max(window, entry.settings().motion().reach());
        }

        return window;
    }
}
