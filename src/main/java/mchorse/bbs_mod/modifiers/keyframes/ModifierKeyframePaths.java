package mchorse.bbs_mod.modifiers.keyframes;

/**
 * Builds canonical keyframe-channel path strings for modifier parameters.
 *
 * <p>Path scheme: {@code instances/<instanceId>/<paramId>}
 *
 * <p>All methods are null-safe and return an empty string for invalid inputs
 * so callers can treat a blank path as "no channel" without null-checks.
 */
public final class ModifierKeyframePaths
{
    private static final String INSTANCES_PREFIX = "instances/";
    private static final String SEPARATOR = "/";

    private ModifierKeyframePaths()
    {
        /* Utility class — do not instantiate */
    }

    /**
     * Builds the channel path for {@code instanceId} + {@code paramId}.
     *
     * @param instanceId UUID string of the modifier instance (from
     *                   {@link mchorse.bbs_mod.modifiers.model.Modifier#instanceId})
     * @param paramId    serialized parameter name (e.g. {@code "amount"})
     * @return canonical path, or {@code ""} if either argument is null or blank
     */
    public static String path(String instanceId, String paramId)
    {
        if (instanceId == null || instanceId.isEmpty())
        {
            return "";
        }

        if (paramId == null || paramId.isEmpty())
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR + paramId;
    }
}
