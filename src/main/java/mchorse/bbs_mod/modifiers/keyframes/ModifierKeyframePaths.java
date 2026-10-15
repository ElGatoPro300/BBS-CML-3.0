package mchorse.bbs_mod.modifiers.keyframes;

/**
 * Builds canonical keyframe-channel path strings for modifier parameters.
 *
 * <p>Path scheme (dual banks — approach B):
 * <ul>
 *   <li>{@code instances/<instanceId>/<bank>/<paramId>} — amount, speed, phase, …</li>
 *   <li>{@code instances/<instanceId>/<bank>/mask/<componentId>}</li>
 *   <li>{@code instances/<instanceId>/<bank>/scope/form|limb}</li>
 *   <li>{@code instances/<instanceId>/<bank>/targets/<limbPath>}</li>
 *   <li>{@code instances/<instanceId>/<bank>/replay/<bindingId>/mask|channels|bones/…}</li>
 *   <li>{@code instances/<instanceId>/<bank>/phase} — Shake general phase</li>
 *   <li>{@code instances/<instanceId>/<bank>/phase/limb/&lt;limbRelative&gt;} — Limb extra</li>
 *   <li>{@code instances/<instanceId>/<bank>/phase/bindings/&lt;id&gt;[/bones/&lt;bone&gt;]} — Replay extra</li>
 * </ul>
 * where {@code bank} is {@code compact} or {@code expanded}.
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
    private static final String REPLAY_SEGMENT = "replay";
    private static final String CHANNELS_SEGMENT = "channels";
    private static final String BONES_SEGMENT = "bones";
    private static final String PHASE_SEGMENT = "phase";
    private static final String BINDINGS_SEGMENT = "bindings";
    private static final String LIMB_PATH_PREFIX = "limb/";
    public static final String SCOPE_FORM = "form";
    public static final String SCOPE_LIMB = "limb";
    public static final String SCOPE_REPLAY = "replay";

    private ModifierKeyframePaths()
    {
        /* Utility class — do not instantiate */
    }

    public static String path(String instanceId, ModifierKeyframeBank bank, String paramId)
    {
        if (instanceId == null || instanceId.isEmpty() || bank == null)
        {
            return "";
        }

        if (paramId == null || paramId.isEmpty())
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR + bank.pathSegment + SEPARATOR + paramId;
    }

    public static String maskPath(String instanceId, ModifierKeyframeBank bank, String componentId)
    {
        if (instanceId == null || instanceId.isEmpty() || bank == null
            || componentId == null || componentId.isEmpty())
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR + bank.pathSegment
            + SEPARATOR + MASK_SEGMENT + SEPARATOR + componentId;
    }

    public static String scopePath(String instanceId, ModifierKeyframeBank bank, String scopeId)
    {
        if (instanceId == null || instanceId.isEmpty() || bank == null
            || scopeId == null || scopeId.isEmpty())
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR + bank.pathSegment
            + SEPARATOR + SCOPE_SEGMENT + SEPARATOR + scopeId;
    }

    public static String scopeFormPath(String instanceId, ModifierKeyframeBank bank)
    {
        return scopePath(instanceId, bank, SCOPE_FORM);
    }

    public static String scopeLimbPath(String instanceId, ModifierKeyframeBank bank)
    {
        return scopePath(instanceId, bank, SCOPE_LIMB);
    }

    public static String scopeReplayPath(String instanceId, ModifierKeyframeBank bank)
    {
        return scopePath(instanceId, bank, SCOPE_REPLAY);
    }

    public static String targetPath(String instanceId, ModifierKeyframeBank bank, String limbPath)
    {
        if (instanceId == null || instanceId.isEmpty() || bank == null
            || limbPath == null || limbPath.isEmpty())
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR + bank.pathSegment
            + SEPARATOR + TARGETS_SEGMENT + SEPARATOR + limbPath;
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

    /**
     * Prefix for one bank: {@code instances/<instanceId>/<bank>/}.
     */
    public static String bankPrefix(String instanceId, ModifierKeyframeBank bank)
    {
        if (instanceId == null || instanceId.isEmpty() || bank == null)
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR + bank.pathSegment + SEPARATOR;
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

    public static ModifierKeyframeBank extractBank(String path)
    {
        String afterId = afterInstanceId(path);

        if (afterId.isEmpty())
        {
            return ModifierKeyframeBank.COMPACT;
        }

        int slash = afterId.indexOf('/');
        String segment = slash == -1 ? afterId : afterId.substring(0, slash);

        return ModifierKeyframeBank.fromPathSegment(segment);
    }

    /**
     * Parameter segment after {@code instances/<id>/<bank>/}.
     * For mask/scope paths this is {@code mask/<componentId>} or {@code scope/form}.
     */
    public static String extractParamId(String path)
    {
        String afterId = afterInstanceId(path);

        if (afterId.isEmpty())
        {
            return "";
        }

        int slash = afterId.indexOf('/');

        if (slash == -1)
        {
            return "";
        }

        String first = afterId.substring(0, slash);
        String rest = afterId.substring(slash + 1);

        if (ModifierKeyframeBank.isBankSegment(first))
        {
            return rest;
        }

        /* Legacy flat path (pre-bank): treat whole remainder as param. */
        return afterId;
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

    public static String extractTargetLimbPath(String path)
    {
        String param = extractParamId(path);

        if (!param.startsWith(TARGETS_SEGMENT + SEPARATOR))
        {
            return "";
        }

        return param.substring(TARGETS_SEGMENT.length() + 1);
    }

    /**
     * {@code instances/<id>/<bank>/replay/<bindingId>/mask/<componentId>}
     */
    public static String replayMaskPath(
        String instanceId,
        ModifierKeyframeBank bank,
        String bindingId,
        String componentId
    )
    {
        return replayLeafPath(instanceId, bank, bindingId, MASK_SEGMENT, componentId);
    }

    /**
     * {@code instances/<id>/<bank>/replay/<bindingId>/channels/<channelId>}
     */
    public static String replayChannelPath(
        String instanceId,
        ModifierKeyframeBank bank,
        String bindingId,
        String channelId
    )
    {
        return replayLeafPath(instanceId, bank, bindingId, CHANNELS_SEGMENT, channelId);
    }

    /**
     * {@code instances/<id>/<bank>/replay/<bindingId>/bones/<boneName>}
     */
    public static String replayBonePath(
        String instanceId,
        ModifierKeyframeBank bank,
        String bindingId,
        String boneName
    )
    {
        return replayLeafPath(instanceId, bank, bindingId, BONES_SEGMENT, boneName);
    }

    public static boolean isReplayPath(String path)
    {
        String param = extractParamId(path);

        return param.startsWith(REPLAY_SEGMENT + SEPARATOR);
    }

    /**
     * Relative param id for sink writes:
     * {@code replay/<bindingId>/channels/<channelId>}.
     */
    public static String replayChannelParam(String bindingId, String channelId)
    {
        return replayParam(bindingId, CHANNELS_SEGMENT, channelId);
    }

    public static String replayMaskParam(String bindingId, String componentId)
    {
        return replayParam(bindingId, MASK_SEGMENT, componentId);
    }

    public static String replayBoneParam(String bindingId, String boneName)
    {
        return replayParam(bindingId, BONES_SEGMENT, boneName);
    }

    private static String replayParam(String bindingId, String leafSegment, String leafId)
    {
        if (bindingId == null || bindingId.isEmpty()
            || leafSegment == null || leafSegment.isEmpty()
            || leafId == null || leafId.isEmpty())
        {
            return "";
        }

        return REPLAY_SEGMENT + SEPARATOR + bindingId + SEPARATOR + leafSegment + SEPARATOR + leafId;
    }

    public static String extractReplayBindingId(String path)
    {
        String param = extractParamId(path);

        if (!param.startsWith(REPLAY_SEGMENT + SEPARATOR))
        {
            return "";
        }

        String rest = param.substring(REPLAY_SEGMENT.length() + 1);
        int slash = rest.indexOf('/');

        return slash == -1 ? rest : rest.substring(0, slash);
    }

    public static String extractReplayLeafId(String path)
    {
        String param = extractParamId(path);

        if (!param.startsWith(REPLAY_SEGMENT + SEPARATOR))
        {
            return "";
        }

        String rest = param.substring(REPLAY_SEGMENT.length() + 1);
        int first = rest.indexOf('/');

        if (first == -1)
        {
            return "";
        }

        String afterBinding = rest.substring(first + 1);
        int second = afterBinding.indexOf('/');

        if (second == -1)
        {
            return "";
        }

        return afterBinding.substring(second + 1);
    }

    /**
     * General Shake phase: {@code instances/<id>/<bank>/phase}.
     */
    public static String phasePath(String instanceId, ModifierKeyframeBank bank)
    {
        return path(instanceId, bank, PHASE_SEGMENT);
    }

    /**
     * Limb extra phase: {@code …/phase/limb/&lt;relative&gt;} where
     * {@code limbPath} is a canonical {@code limb/…} id or the relative segment
     * after {@code limb/} (e.g. {@code head}, {@code rightArm/bp/0}).
     */
    public static String phaseLimbPath(String instanceId, ModifierKeyframeBank bank, String limbPath)
    {
        String relative = limbPathRelative(limbPath);

        if (instanceId == null || instanceId.isEmpty() || bank == null || relative.isEmpty())
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR + bank.pathSegment
            + SEPARATOR + PHASE_SEGMENT + SEPARATOR + SCOPE_LIMB + SEPARATOR + relative;
    }

    /**
     * Replay binding phase: {@code …/phase/bindings/&lt;bindingId&gt;}.
     */
    public static String phaseBindingPath(String instanceId, ModifierKeyframeBank bank, String bindingId)
    {
        if (instanceId == null || instanceId.isEmpty() || bank == null
            || bindingId == null || bindingId.isEmpty())
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR + bank.pathSegment
            + SEPARATOR + PHASE_SEGMENT + SEPARATOR + BINDINGS_SEGMENT + SEPARATOR + bindingId;
    }

    /**
     * Replay pose bone phase: {@code …/phase/bindings/&lt;bindingId&gt;/bones/&lt;bone&gt;}.
     */
    public static String phaseBindingBonePath(
        String instanceId,
        ModifierKeyframeBank bank,
        String bindingId,
        String boneName
    )
    {
        if (instanceId == null || instanceId.isEmpty() || bank == null
            || bindingId == null || bindingId.isEmpty()
            || boneName == null || boneName.isEmpty())
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR + bank.pathSegment
            + SEPARATOR + PHASE_SEGMENT + SEPARATOR + BINDINGS_SEGMENT + SEPARATOR + bindingId
            + SEPARATOR + BONES_SEGMENT + SEPARATOR + boneName;
    }

    /** Relative param for sink writes: {@code phase}. */
    public static String phaseParam()
    {
        return PHASE_SEGMENT;
    }

    /** Relative param: {@code phase/limb/&lt;relative&gt;}. */
    public static String phaseLimbParam(String limbPath)
    {
        String relative = limbPathRelative(limbPath);

        if (relative.isEmpty())
        {
            return "";
        }

        return PHASE_SEGMENT + SEPARATOR + SCOPE_LIMB + SEPARATOR + relative;
    }

    /** Relative param: {@code phase/bindings/&lt;bindingId&gt;}. */
    public static String phaseBindingParam(String bindingId)
    {
        if (bindingId == null || bindingId.isEmpty())
        {
            return "";
        }

        return PHASE_SEGMENT + SEPARATOR + BINDINGS_SEGMENT + SEPARATOR + bindingId;
    }

    /** Relative param: {@code phase/bindings/&lt;bindingId&gt;/bones/&lt;bone&gt;}. */
    public static String phaseBindingBoneParam(String bindingId, String boneName)
    {
        if (bindingId == null || bindingId.isEmpty() || boneName == null || boneName.isEmpty())
        {
            return "";
        }

        return PHASE_SEGMENT + SEPARATOR + BINDINGS_SEGMENT + SEPARATOR + bindingId
            + SEPARATOR + BONES_SEGMENT + SEPARATOR + boneName;
    }

    public static boolean isPhasePath(String path)
    {
        String param = extractParamId(path);

        return PHASE_SEGMENT.equals(param) || param.startsWith(PHASE_SEGMENT + SEPARATOR);
    }

    public static boolean isGeneralPhasePath(String path)
    {
        return PHASE_SEGMENT.equals(extractParamId(path));
    }

    /** Nested {@code phase/…} extras (limb / bindings), not the general {@code phase} param. */
    public static boolean isPhaseExtraPath(String path)
    {
        String param = extractParamId(path);

        return param.startsWith(PHASE_SEGMENT + SEPARATOR);
    }

    public static boolean isPhaseLimbPath(String path)
    {
        String param = extractParamId(path);

        return param.startsWith(PHASE_SEGMENT + SEPARATOR + SCOPE_LIMB + SEPARATOR);
    }

    public static boolean isPhaseBindingPath(String path)
    {
        String param = extractParamId(path);

        return param.startsWith(PHASE_SEGMENT + SEPARATOR + BINDINGS_SEGMENT + SEPARATOR);
    }

    public static boolean isPhaseBindingBonePath(String path)
    {
        if (!isPhaseBindingPath(path))
        {
            return false;
        }

        return !extractPhaseBindingBone(path).isEmpty();
    }

    /**
     * Canonical limb id ({@code limb/head}, {@code limb/rightArm/bp/0}) for a
     * {@code phase/limb/…} channel, or empty when not a limb phase path.
     */
    public static String extractPhaseLimbPath(String path)
    {
        String param = extractParamId(path);
        String prefix = PHASE_SEGMENT + SEPARATOR + SCOPE_LIMB + SEPARATOR;

        if (!param.startsWith(prefix))
        {
            return "";
        }

        String relative = param.substring(prefix.length());

        if (relative.isEmpty())
        {
            return "";
        }

        return LIMB_PATH_PREFIX + relative;
    }

    public static String extractPhaseBindingId(String path)
    {
        String param = extractParamId(path);
        String prefix = PHASE_SEGMENT + SEPARATOR + BINDINGS_SEGMENT + SEPARATOR;

        if (!param.startsWith(prefix))
        {
            return "";
        }

        String rest = param.substring(prefix.length());
        int slash = rest.indexOf('/');

        return slash == -1 ? rest : rest.substring(0, slash);
    }

    /**
     * Bone name after {@code phase/bindings/&lt;id&gt;/bones/}, or empty when absent.
     */
    public static String extractPhaseBindingBone(String path)
    {
        String param = extractParamId(path);
        String prefix = PHASE_SEGMENT + SEPARATOR + BINDINGS_SEGMENT + SEPARATOR;

        if (!param.startsWith(prefix))
        {
            return "";
        }

        String rest = param.substring(prefix.length());
        int first = rest.indexOf('/');

        if (first == -1)
        {
            return "";
        }

        String afterBinding = rest.substring(first + 1);
        String bonesPrefix = BONES_SEGMENT + SEPARATOR;

        if (!afterBinding.startsWith(bonesPrefix))
        {
            return "";
        }

        return afterBinding.substring(bonesPrefix.length());
    }

    private static String limbPathRelative(String limbPath)
    {
        if (limbPath == null || limbPath.isEmpty())
        {
            return "";
        }

        if (limbPath.startsWith(LIMB_PATH_PREFIX))
        {
            return limbPath.substring(LIMB_PATH_PREFIX.length());
        }

        return limbPath;
    }

    private static String replayLeafPath(
        String instanceId,
        ModifierKeyframeBank bank,
        String bindingId,
        String leafSegment,
        String leafId
    )
    {
        if (instanceId == null || instanceId.isEmpty() || bank == null
            || bindingId == null || bindingId.isEmpty()
            || leafSegment == null || leafSegment.isEmpty()
            || leafId == null || leafId.isEmpty())
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR + bank.pathSegment
            + SEPARATOR + REPLAY_SEGMENT + SEPARATOR + bindingId
            + SEPARATOR + leafSegment + SEPARATOR + leafId;
    }

    private static String afterInstanceId(String path)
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
