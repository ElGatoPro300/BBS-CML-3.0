package mchorse.bbs_mod.modifiers.bevel;

import mchorse.bbs_mod.modifiers.runtime.ModifierCapabilities;
import mchorse.bbs_mod.modifiers.runtime.ModifierCapability;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/** What the modifiers that round edges ask for on a form in one frame. The ones that reach the same bone add up. Zero-UI. */
public final class BevelTable
{
    /** {@code null} there when none reaches the form. */
    public static final ModifierCapability<BevelTable> CAPABILITY = ModifierCapabilities.register(
        "bevel", IBevelModifier.class, BevelTable::new,
        (modifier, table, place, env, pass) -> modifier.contributeBevel(table, place.prefix(), env),
        ModifierCapabilities.unless(BevelTable::isEmpty)
    );

    /** Sizes a pixel is told apart in: the faces are made again for each one, so a size that is animated goes by steps nobody sees. */
    private static final float STEPS = 16F;

    private record Entry(float size, int segments, PieceReach reach)
    {}

    private final List<Entry> entries = new ArrayList<>();

    private static float step(float size)
    {
        return Math.round(size * STEPS) / STEPS;
    }

    /** @param size in pixels */
    public void contribute(float size, int segments, PieceReach reach)
    {
        if (!reach.isNone())
        {
            this.entries.add(new Entry(size, segments, reach));
        }
    }

    public boolean isEmpty()
    {
        return this.entries.isEmpty();
    }

    /** Whether what hangs from a bone goes along with it because a limb was chosen. In the Form scope each body part is asked by itself. */
    public boolean carries(String bone, Collection<String> bones, UnaryOperator<String> parent)
    {
        return this.entries.stream().flatMap((entry) -> entry.reach().pieces(bones, parent).stream())
            .anyMatch((piece) -> piece.bodyParts() == PieceReach.BodyParts.ALONG && piece.bones().contains(bone));
    }

    /**
     * @param bones  the bones of the form; empty for a form without them
     * @param parent the bone a bone hangs from; an empty text or {@code null} for none
     * @return what each one gets, or {@code null} for nothing
     */
    public BevelPlan plan(Collection<String> bones, UnaryOperator<String> parent)
    {
        Map<String, Float> sizes = new HashMap<>();
        int segments = 1;

        for (Entry entry : this.entries)
        {
            for (PieceReach.Piece piece : entry.reach().pieces(bones, parent))
            {
                for (String bone : piece.bones())
                {
                    sizes.merge(bone, entry.size() * piece.weight(), Float::sum);
                }

                segments = Math.max(segments, entry.segments());
            }
        }

        sizes.replaceAll((bone, size) -> step(size));

        if (sizes.values().stream().noneMatch((size) -> size > 0F))
        {
            return null;
        }

        float whole = sizes.getOrDefault(PieceReach.FORM, 0F);
        Map<String, Float> others = new HashMap<>();

        for (String bone : bones)
        {
            float size = sizes.getOrDefault(bone, 0F);

            if (size != whole)
            {
                others.put(bone, size);
            }
        }

        return new BevelPlan(whole, others, segments);
    }
}
