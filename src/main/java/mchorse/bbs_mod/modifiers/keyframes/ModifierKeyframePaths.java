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

    /**
     * Prefix shared by all channels of one instance: {@code instances/<instanceId>/}.
     *
     * @return prefix, or {@code ""} if {@code instanceId} is null or blank
     */
    public static String instancePrefix(String instanceId)
    {
        if (instanceId == null || instanceId.isEmpty())
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR;
    }

    /**
     * Extracts the modifier {@code instanceId} from a canonical channel path.
     *
     * @param path canonical path formatted as {@code instances/<instanceId>/<paramId>}
     * @return instanceId, or {@code ""} if invalid or not prefixed
     */
    public static String extractInstanceId(String path)
    {
        if (path == null || !path.startsWith(INSTANCES_PREFIX))
        {
            return "";
        }

        int start = INSTANCES_PREFIX.length();
        int slash = path.indexOf('/', start);

        return slash == -1 ? path.substring(start) : path.substring(start, slash);
    }

    /**
     * Extracts the parameter name from a canonical channel path.
     *
     * @param path canonical path formatted as {@code instances/<instanceId>/<paramId>}
     * @return parameter id, or {@code ""} if invalid or not prefixed
     */
    public static String extractParamId(String path)
    {
        if (path == null || !path.startsWith(INSTANCES_PREFIX))
        {
            return "";
        }

        int start = INSTANCES_PREFIX.length();
        int slash = path.indexOf('/', start);

        return slash == -1 ? "" : path.substring(slash + 1);
    }
}
