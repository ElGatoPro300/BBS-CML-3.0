package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Stable Limb-scope target path grammar for bones and nested body parts.
 *
 * <ul>
 *   <li>{@code limb/&lt;bone&gt;} — a rig bone</li>
 *   <li>{@code limb/&lt;bone&gt;/bp/&lt;partId&gt;} — body part attached to that bone
 *       ({@link BodyPart#getId()} list id)</li>
 * </ul>
 *
 * Legacy bare bone names ({@code head}) still match via {@link #matchesLimbBone}.
 *
 * <p><b>Transitional:</b> {@link LimbTarget} is the unified grammar
 * ({@code [bp/<partId>/]* limb/<bone>} or {@code ... self}). This class keeps the
 * legacy formats only until the consumers migrate (Ph2 of the limb form-tree
 * selector blueprint), then it is deleted.
 */
public final class ModifierLimbPaths
{
    public static final String BACK_ID = "..";
    public static final String LIMB_PREFIX = "limb/";
    public static final String BP_SEGMENT = "/bp/";

    private ModifierLimbPaths()
    {
    }

    public static String limb(String bone)
    {
        if (bone == null || bone.isEmpty())
        {
            return "";
        }

        return LIMB_PREFIX + bone;
    }

    public static String bodyPart(String bone, String partId)
    {
        if (bone == null || bone.isEmpty() || partId == null || partId.isEmpty())
        {
            return "";
        }

        return LIMB_PREFIX + bone + BP_SEGMENT + partId;
    }

    public static boolean isBack(String id)
    {
        return BACK_ID.equals(id);
    }

    public static boolean isLimbPath(String path)
    {
        return path != null && path.startsWith(LIMB_PREFIX) && !path.contains(BP_SEGMENT);
    }

    public static boolean isBodyPartPath(String path)
    {
        return path != null && path.startsWith(LIMB_PREFIX) && path.contains(BP_SEGMENT);
    }

    public static String boneFromLimbPath(String path)
    {
        if (!isLimbPath(path))
        {
            return "";
        }

        return path.substring(LIMB_PREFIX.length());
    }

    public static String boneFromBodyPartPath(String path)
    {
        if (!isBodyPartPath(path))
        {
            return "";
        }

        int bp = path.indexOf(BP_SEGMENT);

        return path.substring(LIMB_PREFIX.length(), bp);
    }

    public static String partIdFromBodyPartPath(String path)
    {
        if (!isBodyPartPath(path))
        {
            return "";
        }

        int bp = path.indexOf(BP_SEGMENT);

        return path.substring(bp + BP_SEGMENT.length());
    }

    public static boolean matchesLimbBone(Set<String> targets, String boneName)
    {
        if (targets == null || boneName == null || boneName.isEmpty())
        {
            return false;
        }

        return targets.contains(boneName) || targets.contains(limb(boneName));
    }

    public static boolean matchesBodyPart(Set<String> targets, BodyPart part)
    {
        if (targets == null || part == null)
        {
            return false;
        }

        String bone = part.bone.get();

        if (bone.isEmpty())
        {
            return false;
        }

        return targets.contains(bodyPart(bone, part.getId()));
    }

    /**
     * Every resolvable limb / body-part path on {@code form} (root model bones
     * plus parts attached by bone name).
     */
    public static Set<String> resolveAll(Form form, Set<String> boneNames)
    {
        if (form == null)
        {
            return Collections.emptySet();
        }

        Set<String> resolved = new HashSet<>();

        if (boneNames != null)
        {
            for (String bone : boneNames)
            {
                String path = limb(bone);

                if (!path.isEmpty())
                {
                    resolved.add(path);
                }
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            String bone = part.bone.get();

            if (bone.isEmpty())
            {
                continue;
            }

            String path = bodyPart(bone, part.getId());

            if (!path.isEmpty())
            {
                resolved.add(path);
            }
        }

        return resolved;
    }
}
