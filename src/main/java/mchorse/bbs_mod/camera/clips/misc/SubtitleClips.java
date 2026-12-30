package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.text.subtitle.SubtitleCue;
import mchorse.bbs_mod.utils.clips.Clips;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The subtitles of a film as a whole: the ones of a file become clips, and the clips a file. */
public final class SubtitleClips
{
    private static final long MS_PER_TICK = 50L;

    private SubtitleClips()
    {}

    /** All of them in the order they appear. */
    public static List<SubtitleClip> list(Clips clips)
    {
        List<SubtitleClip> out = new ArrayList<>(clips.getClips(SubtitleClip.class));

        out.sort(Comparator.comparingInt((SubtitleClip clip) -> clip.tick.get()).thenComparingInt((clip) -> clip.layer.get()));

        return out;
    }

    /**
     * Adds a clip for each subtitle, on a layer over the rest.
     *
     * @param template the clip whose look they get, or {@code null}
     */
    public static void add(Clips clips, List<SubtitleCue> cues, SubtitleClip template)
    {
        int layer = clips.get().isEmpty() ? 0 : clips.getTopLayer() + 1;

        BaseValue.edit(clips, (value) ->
        {
            for (SubtitleCue cue : cues)
            {
                SubtitleClip clip = template == null ? new SubtitleClip() : (SubtitleClip) template.copy();
                int start = Math.round(cue.start() / (float) MS_PER_TICK);

                clip.tick.set(start);
                clip.duration.set(Math.max(1, Math.round(cue.end() / (float) MS_PER_TICK) - start));
                clip.layer.set(layer);
                clip.layer.set(value.findFreeLayer(clip));
                clip.write(cue.text(), cue.spans());
                value.addClip(clip);
            }
        });
    }

    public static List<SubtitleCue> toCues(Clips clips)
    {
        List<SubtitleCue> out = new ArrayList<>();

        for (SubtitleClip clip : list(clips))
        {
            if (clip.enabled.get())
            {
                long start = clip.tick.get() * MS_PER_TICK;

                out.add(new SubtitleCue(start, start + clip.duration.get() * MS_PER_TICK, clip.getText(), clip.content.spans.get()));
            }
        }

        return out;
    }
}
