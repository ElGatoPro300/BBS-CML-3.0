package mchorse.bbs_mod.utils.presets;

import java.util.Collections;
import java.util.List;
import java.util.Map;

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
        MODIFIERS,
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

    /**
     * A modifier of a preset of modifiers.
     *
     * @param type   the id of its type
     * @param folder the folder it is in, or an empty text
     * @param tracks how many of its tracks have keys
     * @param names  the names the user gave it, by language (empty when it has none)
     */
    public record ModifierSummary(String type, String folder, int tracks, Map<String, String> names)
    {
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
    public final List<ModifierSummary> modifiers;
    /** For a preset of modifiers: how many of its tracks are folded. */
    public final int foldedTracks;
    /** For a preset of modifiers: the kind of stack it was saved from ({@code replay}, {@code state}, {@code clip}, {@code form}), or an empty text. */
    public final String source;

    public PresetInspection(Kind kind, List<ModifierSummary> modifiers, int tracksWithKeys, int foldedTracks, String source)
    {
        this(kind, 0F, 0F, tracksWithKeys, false, List.of(), List.of(), List.of(), modifiers, foldedTracks, source);
    }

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
        this(kind, minTick, maxTick, totalKeyframes, supports3DPreview, tracks, clips, details, List.of(), 0, "");
    }

    private PresetInspection(
        Kind kind,
        float minTick,
        float maxTick,
        int totalKeyframes,
        boolean supports3DPreview,
        List<TrackSummary> tracks,
        List<ClipSummary> clips,
        List<String> details,
        List<ModifierSummary> modifiers,
        int foldedTracks,
        String source
    )
    {
        this.source = source;
        this.modifiers = Collections.unmodifiableList(modifiers);
        this.foldedTracks = foldedTracks;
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
