package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

/**
 * Merges a stopped recorder's keyframes / properties / inventory into a film replay.
 */
final class FilmRecordingMerge
{
    private static final Logger LOGGER = LoggerFactory.getLogger(FilmRecordingMerge.class);

    private FilmRecordingMerge()
    {}

    static void applyRecordedKeyframes(Recorder recorder, Film film)
    {
        Replay rp = recorder.resolveTarget(film);

        if (rp == null)
        {
            LOGGER.info("The take has no replay to merge into in this film");

            return;
        }

        LOGGER.info("Merging the take into a film of {} replays", film.replays.getList().size());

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
