package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.forms.FormUtils;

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
}
