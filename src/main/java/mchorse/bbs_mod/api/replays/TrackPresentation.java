package mchorse.bbs_mod.api.replays;

import java.util.Objects;

/** Client presentation metadata. Property IDs may be full bodypart paths or property names. */
public record TrackPresentation(String id, String labelKey, int color, String groupId,
    String groupLabelKey, String parentId, int order)
{
    public TrackPresentation
    {
        Objects.requireNonNull(id, "Track ID");
        Objects.requireNonNull(labelKey, "Label key");
        Objects.requireNonNull(groupId, "Group ID");
        Objects.requireNonNull(groupLabelKey, "Group label key");
        Objects.requireNonNull(parentId, "Parent ID");

        if (id.isBlank() || labelKey.isBlank() || groupLabelKey.isBlank()
            || !groupId.matches("[a-z0-9_.-]+:[a-z0-9_.-]+") || id.equals(parentId))
        {
            throw new IllegalArgumentException("Invalid track presentation: " + id);
        }
    }
}
