package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;

public class PerLimbService
{
    public static final String POSE_BONES = "pose.bones.";

    public static record PoseBonePath(String formPath, String pose, String bone)
    {
        public PoseBonePath(String formPath, String bone)
        {
            this(formPath, "pose", bone);
        }

        public String propertyKey()
        {
            return this.formPath.isEmpty() ? this.pose : this.formPath + FormUtils.PATH_SEPARATOR + this.pose;
        }
    }

    public static boolean isPoseName(String name)
    {
        if (name == null)
        {
            return false;
        }
        return name.equals("pose") || name.equals("pose_overlay")
            || name.startsWith("pose_overlay") && name.length() > 12
                && name.substring(12).chars().allMatch(character -> character >= '0' && character <= '9');
    }

    public static boolean isPoseBoneChannel(String id)
    {
        return parsePoseBonePath(id) != null;
    }

    public static PoseBonePath parsePoseBonePath(String id)
    {
        if (id == null)
        {
            return null;
        }
        int marker = id.indexOf(".bones.");
        if (marker < 0 || marker + 7 >= id.length())
        {
            return null;
        }
        int slash = id.lastIndexOf(FormUtils.PATH_SEPARATOR, marker);
        String pose = id.substring(slash + 1, marker);
        if (!isPoseName(pose))
        {
            return null;
        }
        return new PoseBonePath(slash < 0 ? "" : id.substring(0, slash), pose, id.substring(marker + 7));
    }

    public static String toPoseBoneKey(String formPath, String bone)
    {
        return toPoseBoneKey(formPath, "pose", bone);
    }

    public static String toPoseBoneKey(String formPath, String pose, String bone)
    {
        if (!isPoseName(pose))
        {
            throw new IllegalArgumentException(pose);
        }
        String key = pose + ".bones." + bone;
        return formPath == null || formPath.isEmpty() ? key : formPath + FormUtils.PATH_SEPARATOR + key;
    }

    /**
     * Resolves the keyframe whose interpolation/extras a new keyframe at {@code tick} should inherit
     * before insertion: the enclosing segment in {@code channel}, or for an empty pose-bone track
     * its parent pose channel's segment at {@code tick}.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Keyframe findExtraSource(KeyframeChannel channel, float tick)
    {
        KeyframeSegment segment = channel.find(tick);

        if (segment != null)
        {
            return segment.a;
        }

        PoseBonePath path = parsePoseBonePath(channel.getId());

        if (path != null && channel.getParent() instanceof ValueGroup group
            && group.get(path.propertyKey()) instanceof KeyframeChannel parentChannel)
        {
            KeyframeSegment parentSegment = parentChannel.find(tick);

            if (parentSegment != null)
            {
                return parentSegment.a;
            }
        }

        return null;
    }
}
