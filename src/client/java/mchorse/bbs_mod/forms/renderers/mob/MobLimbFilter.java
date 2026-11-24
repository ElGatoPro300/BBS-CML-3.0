package mchorse.bbs_mod.forms.renderers.mob;

import net.minecraft.client.model.geom.ModelPart;

import java.util.Set;
import java.util.function.Predicate;

/**
 * Restricts the draw of a mob to some of its bones, for the modifiers in the Limb scope: while a filter is open, a part whose bone it does
 * not reach draws none of its own cuboids. The children of the part still draw (a bone is independent of the ones below it, as in the models
 * of the mod), and so does the layer that hangs from a bone, which follows the bone of the same name (wool, armor, saddle). The test comes
 * before the cuboids are recorded for sorting, so a translucent mob queues only what the filter lets through.
 *
 * <p>The filter takes the name of the bone ({@link MobSkeleton}), or {@code null} for a part that is no bone of the mob.</p>
 */
public final class MobLimbFilter
{
    private static Predicate<String> reaches;

    private MobLimbFilter()
    {}

    /** @return a filter that reaches only these bones; a part that is no bone of the mob is left out */
    public static Predicate<String> only(Set<String> bones)
    {
        return (bone) -> bone != null && bones.contains(bone);
    }

    /** @return a filter that reaches every bone but these, and the parts that are no bone of the mob */
    public static Predicate<String> except(Set<String> bones)
    {
        return (bone) -> bone == null || !bones.contains(bone);
    }

    /**
     * Runs a draw of the mob with only the bones the filter reaches; the previous filter is put back after. A filter inside another one
     * narrows it: a bone is drawn when both reach it (the copy of a Trail that shows some bones, drawn bone by bone for its effects).
     */
    public static void during(Predicate<String> filter, Runnable draw)
    {
        Predicate<String> previous = reaches;

        reaches = previous == null ? filter : previous.and(filter);

        try
        {
            draw.run();
        }
        finally
        {
            reaches = previous;
        }
    }

    /** @return whether the cuboids of the part are drawn: always when no filter is open */
    public static boolean allows(ModelPart part)
    {
        return reaches == null || reaches.test(MobPoseRenderContext.boneOf(part));
    }
}
