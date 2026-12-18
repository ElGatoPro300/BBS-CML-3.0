package mchorse.bbs_mod.forms.particles;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.particles.preset.ParticlePreset;
import mchorse.bbs_mod.particles.preset.ParticlePresetCodecs;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The tracks of the emitters of a Particle group in the film that is open: the keys selected in the timeline, for Record event, and the keys
 * a preset puts there when it is applied. Without an open film there are no tracks, and both do nothing.
 */
public final class ParticleGroupReplayTracks
{
    private ParticleGroupReplayTracks()
    {}

    private static UIFilmPanel film()
    {
        UIDashboard dashboard = BBSModClient.getDashboard();

        return dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);
    }

    /** @return where the tracks of the emitters of a group are written in the replay: the path of the form, then {@code emitters/<id>/<value>} */
    private static String path(ParticleGroupForm group, ParticleEmitterEntry entry, String value)
    {
        String path = FormUtils.getPath(group);

        return (path.isEmpty() ? "" : path + "/") + "emitters/" + entry.getId() + "/" + value;
    }

    /** @return the keys selected in the timeline for each value of an emitter, by the name of the value; empty when there is no film or no key selected */
    public static Map<String, List<ParticlePreset.Key>> selected(ParticleGroupForm group, ParticleEmitterEntry entry)
    {
        Map<String, List<ParticlePreset.Key>> tracks = new LinkedHashMap<>();
        UIFilmPanel film = film();

        if (film == null || film.replayEditor == null || film.replayEditor.keyframeEditor == null || film.replayEditor.keyframeEditor.view.getGraph() == null)
        {
            return tracks;
        }

        for (String value : ParticlePresetCodecs.TRACKS)
        {
            String path = path(group, entry, value);

            for (UIKeyframeSheet sheet : film.replayEditor.keyframeEditor.view.getGraph().getSheets())
            {
                if (!sheet.id.equals(path))
                {
                    continue;
                }

                List<ParticlePreset.Key> keys = new ArrayList<>();

                for (Keyframe<?> key : sheet.selection.getSelected())
                {
                    if (key.getValue() instanceof Number number)
                    {
                        keys.add(new ParticlePreset.Key(Math.round(key.getTick()), number.doubleValue()));
                    }
                    else if (key.getValue() instanceof Boolean flag)
                    {
                        keys.add(new ParticlePreset.Key(Math.round(key.getTick()), flag ? 1D : 0D));
                    }
                }

                if (!keys.isEmpty())
                {
                    tracks.put(value, keys);
                }
            }
        }

        return tracks;
    }

    /**
     * Keys the tracks of an emitter of a preset in the replay of the film that is open, from the cursor: the tick of a key is counted from there.
     *
     * @return how many keys were written
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static int apply(ParticleGroupForm group, ParticleEmitterEntry entry, ParticlePreset.Emitter emitter)
    {
        UIFilmPanel film = film();
        Replay replay = film == null || film.replayEditor == null ? null : film.replayEditor.getReplay();
        int written = 0;

        if (replay == null || replay.form.get() == null || emitter.tracks().isEmpty())
        {
            return 0;
        }

        int start = film.getCursor();

        for (Map.Entry<String, List<ParticlePreset.Key>> track : emitter.tracks().entrySet())
        {
            KeyframeChannel channel = replay.properties.getOrCreate(replay.form.get(), path(group, entry, track.getKey()));

            if (channel == null)
            {
                continue;
            }

            for (ParticlePreset.Key key : track.getValue())
            {
                Object value = convert(channel, key.value());

                BaseValue.edit(replay.properties, (properties) -> channel.insert(start + key.tick(), value));
                written++;
            }
        }

        return written;
    }

    /** @return a number of a track as the kind of value the channel holds: a whole number, a switch or a number with decimals */
    @SuppressWarnings("rawtypes")
    private static Object convert(KeyframeChannel channel, double value)
    {
        if (channel.getFactory() == KeyframeFactories.INTEGER)
        {
            return (int) Math.round(value);
        }

        if (channel.getFactory() == KeyframeFactories.BOOLEAN)
        {
            return value >= 0.5D;
        }

        return (float) value;
    }
}
