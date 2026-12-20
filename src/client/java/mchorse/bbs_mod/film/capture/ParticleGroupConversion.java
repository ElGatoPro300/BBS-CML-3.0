package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.forms.forms.ParticleStreamForm;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;

/**
 * Makes a Particle stream of the emitters of a Particle group, in a new replay at the place of the replay of the group; the group stays as
 * it is. The keys of the emitters are read from the replay, so what the film plays is what the stream records.
 */
public final class ParticleGroupConversion
{
    private ParticleGroupConversion()
    {}

    /**
     * The events the emitters give off, with the keys the replay has for them.
     *
     * @param prefix the path of the form among the parts of the form of the replay, with a slash: empty for the form itself
     */
    public static ParticleGroupStreams.Result events(Film film, Replay source, String prefix, List<ParticleEmitterEntry> entries)
    {
        return ParticleGroupStreams.convert(entries, (entry, name, tick) ->
        {
            KeyframeChannel<?> channel = source.properties.properties.get(prefix + "emitters/" + entry.getId() + "/" + name);

            return channel == null || channel.isEmpty() ? null : channel.interpolate(tick);
        }, Math.max(1, film.camera.calculateDuration()));
    }

    /**
     * @param entries the emitters to make events of
     * @return what was made, or {@code null} when the group is in no replay of the film
     */
    public static ParticleGroupStreams.Result convert(Film film, ParticleGroupForm form, List<ParticleEmitterEntry> entries)
    {
        Replay source = ParticleStreamConversion.replayOf(film, form);

        if (source == null)
        {
            return null;
        }

        String path = FormUtils.getPath(form);
        ParticleGroupStreams.Result result = events(film, source, path.isEmpty() ? "" : path + "/", entries);

        if (result.stream().size() == 0)
        {
            return result;
        }

        double[] position = {source.keyframes.x.interpolate(0F), source.keyframes.y.interpolate(0F), source.keyframes.z.interpolate(0F)};

        BaseValue.edit(film.replays, (replays) ->
        {
            Replay replay = replays.addReplay();
            ParticleStreamForm stream = new ParticleStreamForm();

            stream.events.set(result.stream().toText());
            replay.form.set(stream);
            replay.label.set(UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLES_STREAM_LABEL.get());
            replay.keyframes.x.insert(0F, position[0]);
            replay.keyframes.y.insert(0F, position[1]);
            replay.keyframes.z.insert(0F, position[2]);
        });
        MobCaptureRecorder.refreshFilmUi(film);

        return result;
    }
}
