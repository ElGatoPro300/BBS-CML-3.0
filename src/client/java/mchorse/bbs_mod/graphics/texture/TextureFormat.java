package mchorse.bbs_mod.graphics.texture;

import com.mojang.renderpearl.api.GpuFormat;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

public enum TextureFormat
{
    RGBA_U8(GL11.GL_RGBA8, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, GL30.GL_COLOR_ATTACHMENT0, GpuFormat.RGBA8_UNORM),
    /* Vulkan GPUs widely reject 3-channel RGB8 textures; Texture expands RGB uploads to RGBA8_UNORM. */
    RGB_U8(GL11.GL_RGB8, GL11.GL_RGB, GL11.GL_UNSIGNED_BYTE, GL30.GL_COLOR_ATTACHMENT0, GpuFormat.RGBA8_UNORM),
    RGBA_F16(GL30.GL_RGBA16F, GL11.GL_RGBA, GL11.GL_FLOAT, GL30.GL_COLOR_ATTACHMENT0, GpuFormat.RGBA16_FLOAT),
    RGBA_F32(GL30.GL_RGBA32F, GL11.GL_RGBA, GL11.GL_FLOAT, GL30.GL_COLOR_ATTACHMENT0, GpuFormat.RGBA32_FLOAT),
    DEPTH_F24(GL30.GL_DEPTH_COMPONENT24, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, GL30.GL_DEPTH_ATTACHMENT, GpuFormat.D32_FLOAT);

    public final int internal;
    public final int format;
    public final int type;
    public final int attachment;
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

    private TextureFormat(int internal, int format, int type, int attachment, GpuFormat gpuFormat)
    {
        this.internal = internal;
        this.format = format;
        this.type = type;
        this.attachment = attachment;
        this.gpuFormat = gpuFormat;
    }

    public boolean isDepth()
    {
        return this.format == GL30.GL_DEPTH_COMPONENT;
    }

    public boolean isColor()
    {
        return this.attachment == GL30.GL_COLOR_ATTACHMENT0;
    }
}
