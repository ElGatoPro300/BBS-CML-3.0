package mchorse.bbs_mod.utils.presets;

import java.util.Collections;
import java.util.List;

/**
 * Pure domain inspection summary of any saved preset {@code MapType}.
 */
public final class PresetInspection
{
    public enum Kind
    {
        KEYFRAMES,
        ANIMATION_STATE,
        CLIPS,
        BODY_PART,
        LAYOUT,
        GUN,
        GENERIC
    }

    public static final class TrackSummary
    {
        public final String id;
        public final String shortName;
        public final String type;
        public final int keyframeCount;
        public final float[] normalizedTicks;
        public final int[] colorSamples;
        public final String detail;

        public TrackSummary(
            String id,
            String shortName,
            String type,
            int keyframeCount,
            float[] normalizedTicks,
            int[] colorSamples,
            String detail
        )
        {
            this.id = id;
            this.shortName = shortName;
            this.type = type;
            this.keyframeCount = keyframeCount;
            this.normalizedTicks = normalizedTicks;
            this.colorSamples = colorSamples;
            this.detail = detail;
        }
    }

    public static final class ClipSummary
    {
        public final String type;
        public final String title;
        public final int tick;
        public final int duration;
        public final int layer;

        public ClipSummary(String type, String title, int tick, int duration, int layer)
        {
            this.type = type;
            this.title = title;
            this.tick = tick;
            this.duration = duration;
            this.layer = layer;
        }
    }

    public final Kind kind;
    public final float minTick;
    public final float maxTick;
    public final float durationTicks;
    public final int totalKeyframes;
    public final boolean supports3DPreview;
    public final List<TrackSummary> tracks;
    public final List<ClipSummary> clips;
    public final List<String> details;

    public PresetInspection(
        Kind kind,
        float minTick,
        float maxTick,
        int totalKeyframes,
        boolean supports3DPreview,
        List<TrackSummary> tracks,
        List<ClipSummary> clips,
        List<String> details
    )
    {
        this.kind = kind;
        this.minTick = minTick;
        this.maxTick = maxTick;
        this.durationTicks = Math.max(0F, maxTick - minTick);
        this.totalKeyframes = totalKeyframes;
        this.supports3DPreview = supports3DPreview;
        this.tracks = Collections.unmodifiableList(tracks);
        this.clips = Collections.unmodifiableList(clips);
        this.details = Collections.unmodifiableList(details);
    }
}
