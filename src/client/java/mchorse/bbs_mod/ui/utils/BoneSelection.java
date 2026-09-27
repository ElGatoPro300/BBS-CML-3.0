package mchorse.bbs_mod.ui.utils;

/**
 * The bone the animator is currently working on, owned by the editor that shows it.
 */
public class BoneSelection
{
    private String bone = "";

    public String get()
    {
        return this.bone;
    }

    public void set(String picked)
    {
        this.bone = picked == null ? "" : picked;
    }

    public boolean isEmpty()
    {
        return this.bone.isEmpty();
    }
}
