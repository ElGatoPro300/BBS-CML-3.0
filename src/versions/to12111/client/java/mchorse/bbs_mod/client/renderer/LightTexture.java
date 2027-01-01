package mchorse.bbs_mod.client.renderer;

/** The two lights of a vertex in one number: this class of the game is gone since 26.1. */
public class LightTexture
{
    public static final int FULL_BRIGHT = net.minecraft.client.renderer.LightTexture.FULL_BRIGHT;
    public static final int FULL_SKY = net.minecraft.client.renderer.LightTexture.FULL_SKY;
    public static final int FULL_BLOCK = net.minecraft.client.renderer.LightTexture.pack(15, 0);

    public static int pack(int block, int sky)
    {
        return net.minecraft.client.renderer.LightTexture.pack(block, sky);
    }

    public static int block(int light)
    {
        return net.minecraft.client.renderer.LightTexture.block(light);
    }

    public static int sky(int light)
    {
        return net.minecraft.client.renderer.LightTexture.sky(light);
    }
}
