package mchorse.bbs_mod.textures;

/** Workspace-owned image clipboard. Independent documents never share mutable pixel arrays. */
public final class TextureClipboard
{
    private int width;
    private int height;
    private int[] pixels;

    public void set(int width, int height, int[] pixels)
    {
        this.width = width;
        this.height = height;
        this.pixels = pixels.clone();
    }

    public int width()
    {
        return this.width;
    }

    public int height()
    {
        return this.height;
    }

    public int[] pixels()
    {
        return this.pixels == null ? null : this.pixels.clone();
    }

    public boolean hasImage()
    {
        return this.pixels != null;
    }
}
