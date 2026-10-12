package mchorse.bbs_mod.modifiers.keyframes;

/**
 * Builds canonical keyframe-channel path strings for modifier parameters.
 *
 * <p>Path scheme:
 * <ul>
 *   <li>{@code instances/<instanceId>/<paramId>} — amount, speed, …</li>
 *   <li>{@code instances/<instanceId>/mask/<componentId>} — per-axis mask weights</li>
 *   <li>{@code instances/<instanceId>/scope/form|limb} — dual scope weights</li>
 *   <li>{@code instances/<instanceId>/targets/<limbPath>} — per-limb target weights</li>
 * </ul>
 *
 * <p>All methods are null-safe and return an empty string for invalid inputs
 * so callers can treat a blank path as "no channel" without null-checks.
 */
public final class ModifierKeyframePaths
{
    private static final String INSTANCES_PREFIX = "instances/";
    private static final String SEPARATOR = "/";
    private static final String MASK_SEGMENT = "mask";
    private static final String SCOPE_SEGMENT = "scope";
    private static final String TARGETS_SEGMENT = "targets";
    public static final String SCOPE_FORM = "form";
    public static final String SCOPE_LIMB = "limb";

    private ModifierKeyframePaths()
    {
        /* Utility class — do not instantiate */
    }

    /**
     * Builds the channel path for {@code instanceId} + {@code paramId}.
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

    public static String maskPath(String instanceId, String componentId)
    {
        if (instanceId == null || instanceId.isEmpty() || componentId == null || componentId.isEmpty())
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR + MASK_SEGMENT + SEPARATOR + componentId;
    }

    public static String scopePath(String instanceId, String scopeId)
    {
        if (instanceId == null || instanceId.isEmpty() || scopeId == null || scopeId.isEmpty())
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR + SCOPE_SEGMENT + SEPARATOR + scopeId;
    }

    public static String scopeFormPath(String instanceId)
    {
        return scopePath(instanceId, SCOPE_FORM);
    }

    public static String scopeLimbPath(String instanceId)
    {
        return scopePath(instanceId, SCOPE_LIMB);
    }

    /**
     * Channel for one limb / body-part target path (e.g. {@code limb/head}).
     */
    public static String targetPath(String instanceId, String limbPath)
    {
        if (instanceId == null || instanceId.isEmpty() || limbPath == null || limbPath.isEmpty())
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR + TARGETS_SEGMENT + SEPARATOR + limbPath;
    }

    /**
     * Prefix shared by all channels of one instance: {@code instances/<instanceId>/}.
     */
    public static String instancePrefix(String instanceId)
    {
        if (instanceId == null || instanceId.isEmpty())
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR;
    }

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
     * Parameter segment after {@code instances/<id>/}. For mask/scope paths this
     * is {@code mask/<componentId>} or {@code scope/form} (not only the leaf).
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

    public static boolean isMaskPath(String path)
    {
        String param = extractParamId(path);

        return param.startsWith(MASK_SEGMENT + SEPARATOR);
    }

    public static boolean isScopePath(String path)
    {
        String param = extractParamId(path);

        return param.startsWith(SCOPE_SEGMENT + SEPARATOR);
    }

    public static boolean isTargetPath(String path)
    {
        String param = extractParamId(path);

        return param.startsWith(TARGETS_SEGMENT + SEPARATOR);
    }

    public static String extractMaskComponentId(String path)
    {
        String param = extractParamId(path);

        if (!param.startsWith(MASK_SEGMENT + SEPARATOR))
        {
            return "";
        }

        return param.substring(MASK_SEGMENT.length() + 1);
    }

    public static String extractScopeId(String path)
    {
        String param = extractParamId(path);

        if (!param.startsWith(SCOPE_SEGMENT + SEPARATOR))
        {
            return "";
        }

        return param.substring(SCOPE_SEGMENT.length() + 1);
    }

    /**
     * Limb path after {@code targets/} (may itself contain slashes).
     */
    public static String extractTargetLimbPath(String path)
    {
        String param = extractParamId(path);

        if (!param.startsWith(TARGETS_SEGMENT + SEPARATOR))
        {
            return "";
        }

        return param.substring(TARGETS_SEGMENT.length() + 1);
    }
}
