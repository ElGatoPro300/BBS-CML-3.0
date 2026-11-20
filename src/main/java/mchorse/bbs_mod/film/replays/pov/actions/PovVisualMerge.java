package mchorse.bbs_mod.film.replays.pov.actions;

import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;

import java.util.List;
import java.util.Set;

/** Replaces recorded families inside a take; authored clips and outside fragments remain editable. */
public final class PovVisualMerge
{
    public static void merge(Clips target, Clips take, int start, int end, Set<Class<? extends PovVisualClip>> families)
    {
        int finish = end + 1;
        for (Clip old : List.copyOf(target.get()))
        {
            int left = old.tick.get();
            int right = left + old.duration.get();
            if (!(old instanceof PovVisualClip visual) || !visual.recorded.get() || !families.contains(old.getClass())
                || left >= finish || right <= start)
            {
                continue;
            }
            target.remove(old);
            if (left < start)
            {
                Clip prefix = old.copy();
                prefix.duration.set(start - left);
                target.addClip(prefix);
            }
            if (right > finish)
            {
                Clip suffix = old.breakDown(finish - left);
                suffix.tick.set(finish);
                target.addClip(suffix);
            }
        }
        for (Clip clip : take.get())
        {
            if (clip.tick.get() >= finish || clip.tick.get() + clip.duration.get() <= start)
            {
                continue;
            }
            Clip copy = clip.copy();
            if (copy.tick.get() < start)
            {
                copy = copy.breakDown(start - copy.tick.get());
                copy.tick.set(start);
            }
            copy.duration.set(Math.min(copy.duration.get(), finish - copy.tick.get()));
            copy.layer.set(target.findFreeLayer(copy));
            target.addClip(copy);
        }
    }

    private PovVisualMerge()
    {}
}
