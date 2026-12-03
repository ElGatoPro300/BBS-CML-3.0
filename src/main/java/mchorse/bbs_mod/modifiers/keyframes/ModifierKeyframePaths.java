package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.ModifierProfiler;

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
 *   <li>{@code instances/<instanceId>/<bank>/phase/limb/&lt;targetId&gt;} — Limb extra ({@code targetId} is a canonical {@code LimbTarget} id)</li>
 *   <li>{@code instances/<instanceId>/<bank>/phase/bindings/&lt;id&gt;[/bones/&lt;bone&gt;]} — Replay extra</li>
 *   <li>{@code instances/<instanceId>/<bank>/pose/&lt;targetId&gt;} — track of an Pose Overlay ({@code targetId} is a canonical
 *       {@code LimbTarget} id: a bone, or {@code self} for the whole pose of a form)</li>
 *   <li>{@code instances/<instanceId>/<bank>/texture/&lt;trackId&gt;} — track of a Texture Overlay ({@code trackId} is the
 *       {@code self} id of a form, followed by the key of a material for the texture of one)</li>
 *   <li>{@code instances/<instanceId>/<bank>/<param>/limb/…} and {@code …/<param>/bindings/…} — the same
 *       per-target tracks for any param the type declares (see {@code IModifierType#getPerTargetParams});
 *       {@code phase} is the Shake case</li>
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
    private static final String VAR_SEGMENT = "var";
    private static final String POSE_SEGMENT = "pose";
    private static final String BLOCK_SEGMENT = "block";
    private static final String TEXTURE_SEGMENT = "texture";
    public static final String SCOPE_FORM = "form";
    public static final String SCOPE_LIMB = "limb";
    public static final String SCOPE_REPLAY = "replay";

    private ModifierKeyframePaths()
    {
        /* Utility class — do not instantiate */
    }

    public static String path(String instanceId, ModifierKeyframeBank bank, String paramId)
    {
        ModifierProfiler.count(ModifierProfiler.Section.PATH_BUILD);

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

    /**
     * Whether {@code path} is the track of a choice whose first key holds: the way a Texture Transition goes and the format of its
     * maps. Between two of their keys the choices blend, which is only wanted when it is asked for.
     */
    public static boolean isHeldChoicePath(String path)
    {
        String param = extractParamId(path);

        return param.equals("mode") || param.equals("pbr_format");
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
     * Per-target limb track of {@code param}: {@code …/<param>/limb/&lt;targetId&gt;}
     * where {@code limbPath} is a canonical {@code LimbTarget} id (e.g.
     * {@code limb/head}, {@code bp/0/self}).
     */
    public static String perTargetLimbPath(String instanceId, ModifierKeyframeBank bank, String param, String limbPath)
    {
        if (instanceId == null || instanceId.isEmpty() || bank == null || isInvalidParam(param)
            || limbPath == null || limbPath.isEmpty())
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR + bank.pathSegment
            + SEPARATOR + param + SEPARATOR + SCOPE_LIMB + SEPARATOR + limbPath;
    }

    /** Per-target Replay binding track: {@code …/<param>/bindings/&lt;bindingId&gt;}. */
    public static String perTargetBindingPath(String instanceId, ModifierKeyframeBank bank, String param, String bindingId)
    {
        if (instanceId == null || instanceId.isEmpty() || bank == null || isInvalidParam(param)
            || bindingId == null || bindingId.isEmpty())
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR + bank.pathSegment
            + SEPARATOR + param + SEPARATOR + BINDINGS_SEGMENT + SEPARATOR + bindingId;
    }

    /** Per-target pose bone track: {@code …/<param>/bindings/&lt;bindingId&gt;/bones/&lt;bone&gt;}. */
    public static String perTargetBindingBonePath(
        String instanceId,
        ModifierKeyframeBank bank,
        String param,
        String bindingId,
        String boneName
    )
    {
        if (instanceId == null || instanceId.isEmpty() || bank == null || isInvalidParam(param)
            || bindingId == null || bindingId.isEmpty()
            || boneName == null || boneName.isEmpty())
        {
            return "";
        }

        return INSTANCES_PREFIX + instanceId + SEPARATOR + bank.pathSegment
            + SEPARATOR + param + SEPARATOR + BINDINGS_SEGMENT + SEPARATOR + bindingId
            + SEPARATOR + BONES_SEGMENT + SEPARATOR + boneName;
    }

    /** Relative param: {@code <param>/limb/&lt;targetId&gt;}. */
    public static String perTargetLimbParam(String param, String limbPath)
    {
        if (isInvalidParam(param) || limbPath == null || limbPath.isEmpty())
        {
            return "";
        }

        return param + SEPARATOR + SCOPE_LIMB + SEPARATOR + limbPath;
    }

    /** Relative param: {@code <param>/bindings/&lt;bindingId&gt;}. */
    public static String perTargetBindingParam(String param, String bindingId)
    {
        if (isInvalidParam(param) || bindingId == null || bindingId.isEmpty())
        {
            return "";
        }

        return param + SEPARATOR + BINDINGS_SEGMENT + SEPARATOR + bindingId;
    }

    /** Relative param: {@code <param>/bindings/&lt;bindingId&gt;/bones/&lt;bone&gt;}. */
    public static String perTargetBindingBoneParam(String param, String bindingId, String boneName)
    {
        if (isInvalidParam(param) || bindingId == null || bindingId.isEmpty()
            || boneName == null || boneName.isEmpty())
        {
            return "";
        }

        return param + SEPARATOR + BINDINGS_SEGMENT + SEPARATOR + bindingId
            + SEPARATOR + BONES_SEGMENT + SEPARATOR + boneName;
    }

    /**
     * Whether {@code param} can name a per-target namespace: not empty, no
     * slash, and not one of the reserved first segments ({@code mask},
     * {@code scope}, {@code targets}, {@code replay}).
     */
    public static boolean isInvalidParam(String param)
    {
        return param == null || param.isEmpty() || param.contains(SEPARATOR) || isReservedSegment(param);
    }

    private static boolean isReservedSegment(String segment)
    {
        return MASK_SEGMENT.equals(segment) || SCOPE_SEGMENT.equals(segment)
            || TARGETS_SEGMENT.equals(segment) || REPLAY_SEGMENT.equals(segment)
            || VAR_SEGMENT.equals(segment) || POSE_SEGMENT.equals(segment) || TEXTURE_SEGMENT.equals(segment)
            || BLOCK_SEGMENT.equals(segment);
    }

    /**
     * Track of an Pose Overlay: {@code …/pose/&lt;targetId&gt;} where {@code targetId} is a canonical {@code LimbTarget} id
     * (e.g. {@code limb/head}, {@code bp/3/limb/arm}, {@code self}).
     */
    public static String poseTrackPath(String instanceId, ModifierKeyframeBank bank, String limbPath)
    {
        if (limbPath == null || limbPath.isEmpty())
        {
            return "";
        }

        return path(instanceId, bank, POSE_SEGMENT + SEPARATOR + limbPath);
    }

    /** Relative param: {@code pose/&lt;targetId&gt;}. */
    public static String poseTrackParam(String limbPath)
    {
        return limbPath == null || limbPath.isEmpty() ? "" : POSE_SEGMENT + SEPARATOR + limbPath;
    }

    public static boolean isPoseTrackPath(String path)
    {
        String relative = extractParamId(path);

        return relative.startsWith(POSE_SEGMENT + SEPARATOR) && relative.length() > POSE_SEGMENT.length() + 1;
    }

    /** Canonical target id of a {@code pose/<targetId>} channel, or an empty string. */
    public static String extractPoseTrackTarget(String path)
    {
        return isPoseTrackPath(path) ? extractParamId(path).substring(POSE_SEGMENT.length() + 1) : "";
    }

    /** Track of a Texture Overlay: {@code …/texture/&lt;trackId&gt;} (see {@code OverlayTextureTracks}). */
    public static String textureTrackPath(String instanceId, ModifierKeyframeBank bank, String trackId)
    {
        if (trackId == null || trackId.isEmpty())
        {
            return "";
        }

        return path(instanceId, bank, TEXTURE_SEGMENT + SEPARATOR + trackId);
    }

    /** Relative param: {@code texture/&lt;trackId&gt;}. */
    public static String textureTrackParam(String trackId)
    {
        return trackId == null || trackId.isEmpty() ? "" : TEXTURE_SEGMENT + SEPARATOR + trackId;
    }

    public static boolean isTextureTrackPath(String path)
    {
        String relative = extractParamId(path);

        return relative.startsWith(TEXTURE_SEGMENT + SEPARATOR) && relative.length() > TEXTURE_SEGMENT.length() + 1;
    }

    /** Track id of a {@code texture/<trackId>} channel, or an empty string. */
    public static String extractTextureTrackTarget(String path)
    {
        return isTextureTrackPath(path) ? extractParamId(path).substring(TEXTURE_SEGMENT.length() + 1) : "";
    }

    /** The pixel block of one form of a Texture Transition: {@code …/block/&lt;formId&gt;}. */
    public static String blockTrackPath(String instanceId, ModifierKeyframeBank bank, String formId)
    {
        return formId == null || formId.isEmpty() ? "" : path(instanceId, bank, BLOCK_SEGMENT + SEPARATOR + formId);
    }

    public static boolean isBlockTrackPath(String path)
    {
        String relative = extractParamId(path);

        return relative.startsWith(BLOCK_SEGMENT + SEPARATOR) && relative.length() > BLOCK_SEGMENT.length() + 1;
    }

    /** Form id of a {@code block/<formId>} channel, or an empty string. */
    public static String extractBlockTrackTarget(String path)
    {
        return isBlockTrackPath(path) ? extractParamId(path).substring(BLOCK_SEGMENT.length() + 1) : "";
    }

    /**
     * A track of its own under an Overlay (a pose, a texture or a block track): edited with the plain editor of its factory, and not
     * part of the column of the package row.
     */
    public static boolean isOverlayTrackPath(String path)
    {
        return isPoseTrackPath(path) || isTextureTrackPath(path) || isBlockTrackPath(path);
    }

    /**
     * Channel of a variable declared by a Variables modifier:
     * {@code …/var/&lt;uid&gt;} (the uid is the variable's stable identity).
     */
    public static String variablePath(String instanceId, ModifierKeyframeBank bank, String uid)
    {
        if (uid == null || uid.isEmpty())
        {
            return "";
        }

        return path(instanceId, bank, VAR_SEGMENT + SEPARATOR + uid);
    }

    /** Relative param: {@code var/&lt;uid&gt;}. */
    public static String variableParam(String uid)
    {
        return uid == null || uid.isEmpty() ? "" : VAR_SEGMENT + SEPARATOR + uid;
    }

    public static boolean isVariableParam(String relative)
    {
        return relative != null && relative.startsWith(VAR_SEGMENT + SEPARATOR)
            && relative.length() > VAR_SEGMENT.length() + 1;
    }

    public static boolean isVariablePath(String path)
    {
        return isVariableParam(extractParamId(path));
    }

    /** Uid of a {@code var/<uid>} channel, or an empty string. */
    public static String extractVariableUid(String path)
    {
        String relative = extractParamId(path);

        return isVariableParam(relative) ? relative.substring(VAR_SEGMENT.length() + 1) : "";
    }

    /**
     * Float channels that live beside the dope tracks and are edited with the
     * plain value factory: per-target tracks and declared variables.
     */
    public static boolean isFloatCompanionPath(String path)
    {
        return isPerTargetPath(path) || isVariablePath(path);
    }

    public static boolean isFloatCompanionParam(String relative)
    {
        return isPerTargetParam(relative) || isVariableParam(relative);
    }

    /**
     * Param that owns a per-target channel ({@code phase} for
     * {@code phase/limb/…}), or an empty string when {@code path} is not one.
     */
    public static String perTargetParamOf(String path)
    {
        return perTargetParamOfRelative(extractParamId(path));
    }

    /** Whether a relative param id ({@code sway/limb/…}) is a per-target channel. */
    public static boolean isPerTargetParam(String relative)
    {
        return !perTargetParamOfRelative(relative).isEmpty();
    }

    /** Param owning a relative per-target id, or an empty string. */
    public static String perTargetParamOfRelative(String relative)
    {
        if (relative == null)
        {
            return "";
        }

        int slash = relative.indexOf('/');

        if (slash <= 0)
        {
            return "";
        }

        String segment = relative.substring(0, slash);
        String rest = relative.substring(slash + 1);

        if (isReservedSegment(segment))
        {
            return "";
        }

        return rest.startsWith(SCOPE_LIMB + SEPARATOR) || rest.startsWith(BINDINGS_SEGMENT + SEPARATOR) ? segment : "";
    }

    public static boolean isPerTargetPath(String path)
    {
        return !perTargetParamOf(path).isEmpty();
    }

    public static boolean isPerTargetLimbPath(String path, String param)
    {
        return !isInvalidParam(param)
            && extractParamId(path).startsWith(param + SEPARATOR + SCOPE_LIMB + SEPARATOR);
    }

    public static boolean isPerTargetBindingPath(String path, String param)
    {
        return !isInvalidParam(param)
            && extractParamId(path).startsWith(param + SEPARATOR + BINDINGS_SEGMENT + SEPARATOR);
    }

    public static boolean isPerTargetBindingBonePath(String path, String param)
    {
        return isPerTargetBindingPath(path, param) && !extractPerTargetBindingBone(path, param).isEmpty();
    }

    /**
     * Binding id of a per-target binding channel of <em>any</em> param, or an
     * empty string (limb channels and other paths).
     */
    public static String extractPerTargetBindingIdAny(String path)
    {
        String param = perTargetParamOf(path);

        return param.isEmpty() ? "" : extractPerTargetBindingId(path, param);
    }

    /** Canonical target id of a {@code <param>/limb/…} channel, or empty. */
    public static String extractPerTargetLimbId(String path, String param)
    {
        if (!isPerTargetLimbPath(path, param))
        {
            return "";
        }

        return extractParamId(path).substring((param + SEPARATOR + SCOPE_LIMB + SEPARATOR).length());
    }

    public static String extractPerTargetBindingId(String path, String param)
    {
        if (!isPerTargetBindingPath(path, param))
        {
            return "";
        }

        String rest = extractParamId(path).substring((param + SEPARATOR + BINDINGS_SEGMENT + SEPARATOR).length());
        int slash = rest.indexOf('/');

        return slash == -1 ? rest : rest.substring(0, slash);
    }

    /** Bone name after {@code <param>/bindings/<id>/bones/}, or empty when absent. */
    public static String extractPerTargetBindingBone(String path, String param)
    {
        if (!isPerTargetBindingPath(path, param))
        {
            return "";
        }

        String rest = extractParamId(path).substring((param + SEPARATOR + BINDINGS_SEGMENT + SEPARATOR).length());
        int first = rest.indexOf('/');

        if (first == -1)
        {
            return "";
        }

        String afterBinding = rest.substring(first + 1);
        String bonesPrefix = BONES_SEGMENT + SEPARATOR;

        return afterBinding.startsWith(bonesPrefix) ? afterBinding.substring(bonesPrefix.length()) : "";
    }

    /** Replay binding phase: {@code …/phase/bindings/&lt;bindingId&gt;}. */
    public static String phaseBindingPath(String instanceId, ModifierKeyframeBank bank, String bindingId)
    {
        return perTargetBindingPath(instanceId, bank, PHASE_SEGMENT, bindingId);
    }

    /** Replay pose bone phase: {@code …/phase/bindings/&lt;bindingId&gt;/bones/&lt;bone&gt;}. */
    public static String phaseBindingBonePath(
        String instanceId,
        ModifierKeyframeBank bank,
        String bindingId,
        String boneName
    )
    {
        return perTargetBindingBonePath(instanceId, bank, PHASE_SEGMENT, bindingId, boneName);
    }

    /** Relative param: {@code phase/limb/&lt;targetId&gt;}. */
    public static String phaseLimbParam(String limbPath)
    {
        return perTargetLimbParam(PHASE_SEGMENT, limbPath);
    }

    /** Relative param: {@code phase/bindings/&lt;bindingId&gt;}. */
    public static String phaseBindingParam(String bindingId)
    {
        return perTargetBindingParam(PHASE_SEGMENT, bindingId);
    }

    /** Relative param: {@code phase/bindings/&lt;bindingId&gt;/bones/&lt;bone&gt;}. */
    public static String phaseBindingBoneParam(String bindingId, String boneName)
    {
        return perTargetBindingBoneParam(PHASE_SEGMENT, bindingId, boneName);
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
