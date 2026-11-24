package mchorse.bbs_mod.modifiers.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Parsed Limb-scope target path (domain-pure, immutable).
 *
 * <pre>
 * [bp/&lt;partId&gt;/]* limb/&lt;bone&gt;   bone of the form at the end of the chain
 * [bp/&lt;partId&gt;/]* self           base transform of the form at the end of the chain
 * </pre>
 *
 * The chain lists {@code BodyPart#getUid()} values from the owner form down to the
 * target form; an empty chain means the owner form itself.
 */
public final class LimbTarget
{
    public static final String BODY_PART_SEGMENT = "bp";
    public static final String LIMB_SEGMENT = "limb";
    public static final String SELF_SEGMENT = "self";

    private static final String SEPARATOR = "/";

    private final List<String> chain;
    /* Empty for the "self" pseudo-bone. */
    private final String bone;

    private LimbTarget(List<String> chain, String bone)
    {
        this.chain = Collections.unmodifiableList(new ArrayList<>(chain));
        this.bone = bone;
    }

    /**
     * @return {@code null} when the bone name or any chain id is empty or contains a slash
     */
    public static LimbTarget ofBone(List<String> chain, String bone)
    {
        if (bone == null || bone.isEmpty() || !isValidChain(chain))
        {
            return null;
        }

        return new LimbTarget(chain, bone);
    }

    /**
     * @return {@code null} when any chain id is empty or contains a slash
     */
    public static LimbTarget ofSelf(List<String> chain)
    {
        if (!isValidChain(chain))
        {
            return null;
        }

        return new LimbTarget(chain, "");
    }

    /**
     * @return {@code null} when {@code path} does not follow the grammar
     */
    public static LimbTarget parse(String path)
    {
        if (path == null || path.isEmpty())
        {
            return null;
        }

        String[] parts = path.split(SEPARATOR, -1);
        List<String> chain = new ArrayList<>();
        int i = 0;

        while (i + 1 < parts.length && BODY_PART_SEGMENT.equals(parts[i]))
        {
            chain.add(parts[i + 1]);
            i += 2;
        }

        if (i >= parts.length)
        {
            return null;
        }

        if (SELF_SEGMENT.equals(parts[i]))
        {
            return i == parts.length - 1 ? ofSelf(chain) : null;
        }

        if (LIMB_SEGMENT.equals(parts[i]) && i + 1 < parts.length)
        {
            /* Bone names may contain slashes; everything after "limb/" is the bone. */
            String bone = String.join(SEPARATOR, List.of(parts).subList(i + 1, parts.length));

            return ofBone(chain, bone);
        }

        return null;
    }

    /**
     * Chain prefix of the body part {@code partId} below {@code parentPrefix}
     * (e.g. {@code "" + 3 -> "bp/3/"}); a target id is a prefix plus
     * {@code limb/<bone>} or {@code self}.
     */
    public static String childPrefix(String parentPrefix, String partId)
    {
        return parentPrefix + BODY_PART_SEGMENT + SEPARATOR + partId + SEPARATOR;
    }

    /**
     * Persistent-id path of a chain prefix (the stable form-property path
     * prefix): {@code bp/a/bp/b/} becomes {@code a/b/}.
     */
    public static String chainPath(String prefix)
    {
        if (prefix == null || prefix.isEmpty())
        {
            return "";
        }

        String[] segments = prefix.split(SEPARATOR);
        StringBuilder out = new StringBuilder();

        for (int i = 1; i < segments.length; i += 2)
        {
            out.append(segments[i]).append(SEPARATOR);
        }

        return out.toString();
    }

    /**
     * Canonical id of a bone of the owner form: the text of
     * {@code ofBone(List.of(), bone).format()} without the allocation, for
     * per-frame playback.
     *
     * @return an empty string when {@code bone} is empty
     */
    public static String boneId(String bone)
    {
        return bone == null || bone.isEmpty() ? "" : LIMB_SEGMENT + SEPARATOR + bone;
    }

    /**
     * Canonical id of the base transform of the body part {@code partId} of the
     * owner form (allocation-free, for per-frame playback).
     *
     * @return an empty string when {@code partId} is empty
     */
    public static String bodyPartSelfId(String partId)
    {
        if (partId == null || partId.isEmpty())
        {
            return "";
        }

        return BODY_PART_SEGMENT + SEPARATOR + partId + SEPARATOR + SELF_SEGMENT;
    }

    /**
     * Whether {@code path} names a bone of the owner form (no body-part chain,
     * not {@code self}).
     */
    public static boolean isOwnerBone(String path)
    {
        LimbTarget target = parse(path);

        return target != null && target.isOwnerLevel() && !target.isSelf();
    }

    public List<String> getChain()
    {
        return this.chain;
    }

    public boolean isSelf()
    {
        return this.bone.isEmpty();
    }

    /**
     * @return the bone name, or an empty string for {@code self}
     */
    public String getBone()
    {
        return this.bone;
    }

    /**
     * Whether this target addresses the owner form itself (empty chain).
     */
    public boolean isOwnerLevel()
    {
        return this.chain.isEmpty();
    }

    /**
     * Re-expresses this target relative to the nested form reached through
     * {@code partId}.
     *
     * @return {@code null} when the chain does not start with {@code partId}
     */
    public LimbTarget descendInto(String partId)
    {
        if (this.chain.isEmpty() || !this.chain.get(0).equals(partId))
        {
            return null;
        }

        return new LimbTarget(this.chain.subList(1, this.chain.size()), this.bone);
    }

    public String format()
    {
        StringBuilder builder = new StringBuilder();

        for (String id : this.chain)
        {
            builder.append(BODY_PART_SEGMENT).append(SEPARATOR).append(id).append(SEPARATOR);
        }

        if (this.isSelf())
        {
            return builder.append(SELF_SEGMENT).toString();
        }

        return builder.append(LIMB_SEGMENT).append(SEPARATOR).append(this.bone).toString();
    }

    private static boolean isValidChain(List<String> chain)
    {
        if (chain == null)
        {
            return false;
        }

        for (String id : chain)
        {
            if (id == null || id.isEmpty() || id.contains(SEPARATOR))
            {
                return false;
            }
        }

        return true;
    }

    @Override
    public boolean equals(Object object)
    {
        if (this == object)
        {
            return true;
        }

        if (!(object instanceof LimbTarget other))
        {
            return false;
        }

        return this.chain.equals(other.chain) && this.bone.equals(other.bone);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(this.chain, this.bone);
    }

    @Override
    public String toString()
    {
        return this.format();
    }
}
