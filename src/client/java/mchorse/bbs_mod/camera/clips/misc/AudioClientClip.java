package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.audio.SoundPlayer;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class AudioClientClip extends AudioClip
{
    static final class Playback
    {
        final Link link;
        final float seconds;
        final float gain;

        Playback(Link link, float seconds, float gain)
        {
            this.link = link;
            this.seconds = seconds;
            this.gain = gain;
        }
    }

    public AudioClientClip()
    {
        super();
    }

    public static Map<Object, Playback> getPlayback(ClipContext context)
    {
        return context.clipData.get("audio", ConcurrentHashMap::new);
    }

    public static void manageSounds(ClipContext context)
    {
        if (BBSModClient.getVideoRecorder().isCapturingGameAudio())
        {
            return;
        }

        Map<Object, Playback> playback = getPlayback(context);

        /* The film's audio is mixed into the video apart from the game: nothing plays in real time meanwhile */
        if (BBSModClient.getVideoRecorder().isMutingClipAudio())
        {
            for (Map.Entry<Object, Playback> entry : playback.entrySet())
            {
                BBSModClient.getSounds().stop(entry.getKey(), entry.getValue().link);
            }

            playback.clear();

            return;
        }

        for (Map.Entry<Object, Playback> entry : playback.entrySet())
        {
            Playback state = entry.getValue();
            syncSound(entry.getKey(), state.link, state.seconds, state.gain, context.playing);
        }
    }

    /** Shared transport for camera audio and editor-only reference windows. */
    public static void syncSound(Object owner, Link link, float seconds, float gain, boolean playing)
    {
        SoundPlayer player = BBSModClient.getSounds().playUnique(owner, link);

        if (player == null)
        {
            return;
        }

        player.setVolume(gain);

        if (seconds < 0 || seconds >= player.getBuffer().getDuration())
        {
            if (player.isPlaying())
            {
                player.pause();
            }
            return;
        }

        float diff = Math.abs(seconds - player.getPlaybackPosition());

        if (playing && !player.isPlaying())
        {
            player.play();
        }
        else if (!playing && player.isPlaying())
        {
            player.pause();
        }

        if (diff > 0.05F)
        {
            player.setPlaybackPosition(seconds);
        }
    }

    @Override
    public boolean isGlobal()
    {
        return true;
    }

    @Override
    public void shutdown(ClipContext context)
    {
        BBSModClient.getSounds().stopOwned(this);
    }

    public static void scheduleAudio(ClipContext context, AudioClip clip, float gain)
    {
        scheduleAudio(context, clip, gain, 0F);
    }

    public static void scheduleAudio(ClipContext context, AudioClip clip, float gain, float loopSeconds)
    {
        if (BBSModClient.getVideoRecorder().isCapturingGameAudio())
        {
            return;
        }

        Link link = clip.audio.get();

        if (link != null)
        {
            SoundPlayer player = BBSModClient.getSounds().playUnique(clip, link);

            if (player == null)
            {
                return;
            }

            float tickTime = (context.relativeTick + context.transition) / 20F;
            Map<Object, Playback> playback = getPlayback(context);

            if (context.relativeTick >= clip.duration.get() || tickTime < 0)
            {
                playback.putIfAbsent(clip, new Playback(link, -1F, gain));
            }
            else
            {
                float position = TimeUtils.toSeconds(clip.offset.get()) + tickTime;

                if (loopSeconds > 0F)
                {
                    position = position % loopSeconds;

                    if (position < 0F)
                    {
                        position += loopSeconds;
                    }
                }

                playback.put(clip, new Playback(link, position, gain));
            }
        }
    }

    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        scheduleAudio(context, this, this.volume.get());
    }

    @Override
    protected Clip create()
    {
        return new AudioClientClip();
    }
}
