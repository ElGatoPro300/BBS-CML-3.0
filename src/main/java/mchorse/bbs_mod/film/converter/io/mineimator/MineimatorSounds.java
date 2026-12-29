package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.audio.Wave;
import mchorse.bbs_mod.audio.ogg.VorbisReader;
import mchorse.bbs_mod.audio.wav.WaveReader;
import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorKeyframe;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorTimeline;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorValue;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.FFMpegUtils;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The sounds of a project as audio clips. Each keyframe of the object plays one from start to end, whatever comes after it. */
final class MineimatorSounds
{
    private static final Link AUDIO = Link.bbs("audio");
    private static final String FOLDER = "audio/";
    private static final String WAV = ".wav";
    private static final String OGG = ".ogg";
    private static final double TICKS = 20D;
    private static final int RATE = 44100;
    /** How many clips a sound that repeats itself can take. */
    private static final int MAX_LOOPS = 200;

    /** @param seconds how long it is, at its pitch */
    record Sound(Link link, double seconds)
    {}

    private final MineimatorProject project;
    private final MineimatorFiles files;
    private final MineimatorReport report;
    /** The copy of each resource at each pitch, or {@code null} when there is none. */
    private final Map<String, Sound> sounds = new HashMap<>();

    MineimatorSounds(MineimatorProject project, MineimatorFiles files, MineimatorReport report)
    {
        this.project = project;
        this.files = files;
        this.report = report;
    }

    void write(Film film)
    {
        for (MineimatorTimeline timeline : this.project.timelines())
        {
            if (!timeline.is("audio") || timeline.hidden())
            {
                continue;
            }

            for (MineimatorKeyframe keyframe : timeline.keyframes())
            {
                this.write(film, timeline, keyframe);
            }
        }
    }

    private void write(Film film, MineimatorTimeline timeline, MineimatorKeyframe keyframe)
    {
        double volume = getNumber(timeline, keyframe, MineimatorValue.SOUND_VOLUME);
        double pitch = getNumber(timeline, keyframe, MineimatorValue.SOUND_PITCH);
        double start = getNumber(timeline, keyframe, MineimatorValue.SOUND_START);
        double end = getNumber(timeline, keyframe, MineimatorValue.SOUND_END);
        Sound sound = this.get(timeline, keyframe);

        if (sound == null || sound.seconds <= 0D)
        {
            return;
        }

        double at = this.project.toTick(keyframe.frame()) / TICKS;
        double left = sound.seconds + end - start;
        /* The start is a place of the sound as it is in its file */
        double offset = start / pitch;

        for (int i = 0; i < MAX_LOOPS && left > 0D; i++)
        {
            /* With an end after its own, it starts again */
            double length = Math.min(left, sound.seconds - offset);

            if (length <= 0D)
            {
                return;
            }

            this.addClip(film, timeline, sound, at, offset, length, volume);
            at += length;
            left -= length;
            offset = 0D;
        }
    }

    private void addClip(Film film, MineimatorTimeline timeline, Sound sound, double at, double offset, double length, double volume)
    {
        /* The client has a class of its own for it */
        AudioClip clip = (AudioClip) BBSMod.getFactoryCameraClips().create(AUDIO);
        int tick = (int) Math.round(at * TICKS);

        clip.title.set(timeline.name());
        clip.tick.set(tick);
        clip.duration.set(Math.max(1, (int) Math.round((at + length) * TICKS) - tick));
        clip.audio.set(sound.link);
        clip.offset.set((int) Math.round(offset * TICKS));
        clip.volume.set((float) volume);
        clip.layer.set(film.camera.findFreeLayer(clip));
        film.camera.addClip(clip);
    }

    static double getNumber(MineimatorTimeline timeline, MineimatorKeyframe keyframe, MineimatorValue value)
    {
        return timeline.get(keyframe, value) instanceof Number number ? number.doubleValue() : value.fallback;
    }

    /** The file that an object plays, or {@code null} when it plays more than one or it is also of another object. */
    Link getOnly(MineimatorTimeline timeline)
    {
        Set<Link> own = this.getLinks(timeline);

        if (own.size() != 1 || timeline.hidden())
        {
            return null;
        }

        for (MineimatorTimeline other : this.project.timelines())
        {
            if (other != timeline && other.is("audio") && !other.hidden() && this.getLinks(other).containsAll(own))
            {
                return null;
            }
        }

        return own.iterator().next();
    }

    private Set<Link> getLinks(MineimatorTimeline timeline)
    {
        Set<Link> links = new HashSet<>();

        for (MineimatorKeyframe keyframe : timeline.keyframes())
        {
            Sound sound = this.get(timeline, keyframe);

            if (sound != null)
            {
                links.add(sound.link);
            }
        }

        return links;
    }

    /** What a keyframe plays, or {@code null}. */
    Sound get(MineimatorTimeline timeline, MineimatorKeyframe keyframe)
    {
        String resource = timeline.get(keyframe, MineimatorValue.SOUND_OBJ) instanceof String text ? text : "";
        double pitch = getNumber(timeline, keyframe, MineimatorValue.SOUND_PITCH);

        return pitch <= 0D || getNumber(timeline, keyframe, MineimatorValue.SOUND_VOLUME) <= 0D ? null : this.get(resource, pitch);
    }

    /** @return {@code null} when this mod cannot play it */
    Wave read(Sound sound)
    {
        try
        {
            return read(this.files.getCopy(sound.link.path), sound.link.path);
        }
        catch (Exception exception)
        {
            return null;
        }
    }

    private Sound get(String resource, double pitch)
    {
        JsonObject data = this.project.resources().get(resource);
        String key = resource + "#" + pitch;

        if (data == null)
        {
            return null;
        }

        if (!this.sounds.containsKey(key))
        {
            this.sounds.put(key, this.read(MineimatorProjectReader.string(data, "filename", ""), pitch));
        }

        return this.sounds.get(key);
    }

    private Sound read(String filename, double pitch)
    {
        Path file = this.files.find(filename);

        if (file == null)
        {
            this.report.add(MineimatorReport.Reason.MISSING_FILE, filename);

            return null;
        }

        String name = FOLDER + this.files.createName(FOLDER, file.getFileName().toString());

        try
        {
            String lower = filename.toLowerCase(Locale.ROOT);

            if (pitch == 1D && (lower.endsWith(WAV) || lower.endsWith(OGG)))
            {
                String path = name + (lower.endsWith(WAV) ? WAV : OGG);
                double seconds = getSeconds(file, path);

                if (seconds > 0D)
                {
                    this.files.copy(file, path);

                    return new Sound(Link.assets(path), seconds);
                }
            }

            Path target = this.files.create(name + WAV);
            /* A clip has no pitch, so it is of the file. One channel, as the other sounds that are imported */
            String filter = pitch == 1D ? "anull" : "aresample=" + RATE + ",asetrate=" + Math.round(RATE * pitch) + ",aresample=" + RATE;

            if (FFMpegUtils.execute(target.getParent().toFile(), "-y", "-i", file.toString(), "-vn", "-af", filter, "-ac", "1", target.toString()))
            {
                double seconds = getSeconds(target, name + WAV);

                if (seconds > 0D)
                {
                    return new Sound(Link.assets(name + WAV), seconds);
                }
            }

            this.files.remove(name + WAV);
        }
        catch (IOException exception)
        {
            /* The same as if it could not be converted */
        }

        this.report.add(MineimatorReport.Reason.SOUND, filename);

        return null;
    }

    /** @return 0 when this mod cannot play it */
    private static double getSeconds(Path file, String name)
    {
        try
        {
            Wave wave = read(file, name);

            return wave == null ? 0D : wave.getDuration();
        }
        catch (Exception exception)
        {
            return 0D;
        }
    }

    private static Wave read(Path file, String name) throws Exception
    {
        try (InputStream stream = Files.newInputStream(file))
        {
            return name.endsWith(OGG) ? VorbisReader.read(Link.assets(name), stream) : new WaveReader().read(stream);
        }
    }
}
