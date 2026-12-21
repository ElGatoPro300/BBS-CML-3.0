package mchorse.bbs_mod.graphics.texture;

import com.mojang.renderpearl.api.GpuFormat;

public enum TextureFormat
{
    RGBA_U8(GpuFormat.RGBA8_UNORM),
    /* Vulkan GPUs widely reject 3-channel RGB8 textures; Texture expands RGB uploads to RGBA8_UNORM. */
    RGB_U8(GpuFormat.RGBA8_UNORM),
    RGBA_F16(GpuFormat.RGBA16_FLOAT),
    RGBA_F32(GpuFormat.RGBA32_FLOAT),
    DEPTH_F24(GpuFormat.D32_FLOAT);

    public final GpuFormat gpuFormat;

    public static TextureFormat getByName(String name)
    {
        try
        {
            return valueOf(name.toUpperCase());
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        return RGBA_U8;
    }

    private TextureFormat(GpuFormat gpuFormat)
    {
        this.gpuFormat = gpuFormat;
    }

    public boolean isDepth()
    {
        return this == DEPTH_F24;
    }

    public boolean isColor()
    {
        return this != DEPTH_F24;
    }
}
