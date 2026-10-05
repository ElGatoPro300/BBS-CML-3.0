package mchorse.bbs_mod.api.replays;

import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;

import java.util.Objects;

/** Persistent channel definition, independent of Minecraft and UI. */
public record ReplayTrack<T>(String id, IKeyframeFactory<T> factory, Category category, String recordingGroup)
{
    public enum Category
    {
        PLAYER, ACTIONS
    }

    public ReplayTrack
    {
        Objects.requireNonNull(factory, "Keyframe factory");
        Objects.requireNonNull(category, "Category");
        Objects.requireNonNull(recordingGroup, "Recording group");

        if (id == null || !id.matches("[a-z0-9_.-]+:[a-z0-9_.-]+"))
        {
            throw new IllegalArgumentException("Replay track IDs must be namespaced: " + id);
        }
    }
}
