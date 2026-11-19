package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.Map;

/**
 * Merges a stopped recorder's keyframes / properties / inventory into a film replay.
 */
final class FilmRecordingMerge
{
    private FilmRecordingMerge()
    {}

    static void applyRecordedKeyframes(Recorder recorder, Film film)
    {
        int replayId = recorder.exception;
        Replay rp = CollectionUtils.getSafe(film.replays.getList(), replayId);

        if (rp == null)
        {
            return;
        }

        BaseValue.edit(film, (f) ->
        {
            rp.keyframes.copyOver(recorder.keyframes, 0);
            recorder.pov.merge(rp);

            Form form = rp.form.get();

            if (form != null)
            {
                for (Map.Entry<String, KeyframeChannel> entry : recorder.properties.properties.entrySet())
                {
                    KeyframeChannel channel = rp.properties.getOrCreate(form, entry.getKey());

                    if (channel != null && entry.getValue() != null)
                    {
                        channel.copyOver(entry.getValue(), 0);
                    }
                }
            }

            if (rp.fp.get())
            {
                f.inventory.fromData(recorder.inventory.toData());
            }
            f.hp.set(recorder.hp);
            f.hunger.set(recorder.hunger);
            f.xpLevel.set(recorder.xpLevel);
            f.xpProgress.set(recorder.xpProgress);
        });
    }
}
