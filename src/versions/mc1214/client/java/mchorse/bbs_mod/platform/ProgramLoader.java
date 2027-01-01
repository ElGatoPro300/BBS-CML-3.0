package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.modifiers.color.ColorLimits;

import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.ShaderProgram;

import com.mojang.blaze3d.vertex.VertexFormat;

import java.io.IOException;

/** Loads the programs of BBS. The game keeps them, and takes them away when it loads its resources again. */
public final class ProgramLoader
{
    public GpuProgram load(String name, VertexFormat format) throws IOException
    {
        return Programs.get(key(name, format, ShaderDefines.EMPTY));
    }

    /** One with the code of the color effects, which has the sizes of {@link ColorLimits#compiled()} written in it. */
    public GpuProgram loadColor(String name, VertexFormat format) throws IOException
    {
        ColorLimits limits = ColorLimits.compiled();

        return Programs.get(key(name, format, ShaderDefines.builder()
            .define("BBS_FX_DEF", String.valueOf(limits.shaderEffects()))
            .define("BBS_FX_MASKS_DEF", String.valueOf(limits.masksPerEffect()))
            .build()));
    }

    public void close()
    {}

    private static ShaderProgram key(String name, VertexFormat format, ShaderDefines defines)
    {
        return new ShaderProgram(Ids.of(BBSMod.MOD_ID, "core/" + name), format, defines);
    }
}
