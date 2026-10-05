package mchorse.bbs_mod.api.adapter.replays;

import mchorse.bbs_mod.api.AddonFailures;
import mchorse.bbs_mod.api.replays.ReplayTrack;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Startup-scoped definitions; IDs cannot silently replace another addon's channel. */
public final class ReplayTrackRegistry
{
    private static final Logger LOGGER = LoggerFactory.getLogger(ReplayTrackRegistry.class);

    private final Map<String, Binding<?>> tracks = new LinkedHashMap<>();
    private boolean frozen;

    public synchronized <T> void register(ReplayTrack<T> track, Function<ReplayTrackContext, T> capture,
        BiConsumer<ReplayTrackContext, T> apply)
    {
        if (this.frozen)
        {
            throw new IllegalStateException("Replay tracks must be registered during RegisterReplayTracksEvent");
        }

        if (this.tracks.containsKey(track.id()))
        {
            throw new IllegalArgumentException("Duplicate replay track: " + track.id());
        }

        if (!KeyframeFactories.FACTORIES.containsValue(track.factory()))
        {
            throw new IllegalArgumentException("Register the keyframe factory before the replay track: " + track.id());
        }

        this.tracks.put(track.id(), new Binding<>(track, capture, apply));
    }

    public void freeze()
    {
        this.frozen = true;
    }

    public List<ReplayTrack<?>> definitions()
    {
        return this.tracks.values().stream().<ReplayTrack<?>>map(binding -> binding.track).toList();
    }

    public void attach(ReplayKeyframes keyframes)
    {
        for (Binding<?> binding : this.tracks.values())
        {
            if (keyframes.get(binding.track.id()) == null)
            {
                keyframes.add(new KeyframeChannel<>(binding.track.id(), binding.track.factory()));
            }
        }
    }

    public void record(ReplayKeyframes keyframes, int tick, IEntity entity, List<String> groups)
    {
        for (Binding<?> binding : this.tracks.values())
        {
            if (groups == null || groups.isEmpty() || groups.contains(binding.track.recordingGroup()))
            {
                binding.record(new ReplayTrackContext(entity, tick, keyframes));
            }
        }
    }

    /** Playback groups exclude channels currently controlled by recording, matching vanilla tracks. */
    public void apply(ReplayKeyframes keyframes, int tick, IEntity entity, List<String> groups)
    {
        for (Binding<?> binding : this.tracks.values())
        {
            if (groups == null || !groups.contains(binding.track.recordingGroup()))
            {
                binding.apply(new ReplayTrackContext(entity, tick, keyframes));
            }
        }
    }

    private static final class Binding<T>
    {
        private final ReplayTrack<T> track;
        private final Function<ReplayTrackContext, T> capture;
        private final BiConsumer<ReplayTrackContext, T> apply;
        private boolean captureFailed;
        private boolean applyFailed;

        private Binding(ReplayTrack<T> track, Function<ReplayTrackContext, T> capture, BiConsumer<ReplayTrackContext, T> apply)
        {
            this.track = track;
            this.capture = capture;
            this.apply = apply;
        }

        @SuppressWarnings("unchecked")
        private KeyframeChannel<T> channel(ReplayTrackContext context)
        {
            return context.keyframes().get(this.track.id()) instanceof KeyframeChannel<?> channel
                ? (KeyframeChannel<T>) channel : null;
        }

        private void record(ReplayTrackContext context)
        {
            if (this.capture == null || this.captureFailed)
            {
                return;
            }

            try
            {
                T value = this.capture.apply(context);

                KeyframeChannel<T> channel = this.channel(context);

                if (value != null && channel != null)
                {
                    channel.insert(context.tick(), this.track.factory().copy(value));
                }
            }
            catch (Throwable e)
            {
                AddonFailures.rethrowFatal(e);
                this.captureFailed = true;
                LOGGER.error("Disabled failing addon capture for {} until restart", this.track.id(), e);
            }
        }

        private void apply(ReplayTrackContext context)
        {
            if (this.apply == null || this.applyFailed)
            {
                return;
            }

            try
            {
                KeyframeChannel<T> channel = this.channel(context);

                if (channel != null && !channel.isEmpty())
                {
                    this.apply.accept(context, this.track.factory().copy(channel.interpolate(context.tick())));
                }
            }
            catch (Throwable e)
            {
                AddonFailures.rethrowFatal(e);
                this.applyFailed = true;
                LOGGER.error("Disabled failing addon playback for {} until restart", this.track.id(), e);
            }
        }
    }
}
