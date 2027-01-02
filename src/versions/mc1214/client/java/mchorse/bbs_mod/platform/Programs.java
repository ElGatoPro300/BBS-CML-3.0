package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.GpuUniform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.CoreShaders;
import net.minecraft.client.renderer.ShaderProgram;
import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.function.Supplier;

/** The programs of the game, and the one the draws go with. */
public final class Programs
{
    private Programs()
    {}

    /** @return the program of the game as the shared code knows it */
    public static GpuProgram of(CompiledShaderProgram program)
    {
        return (GpuProgram) (Object) program;
    }

    /** @return the program as the game knows it */
    public static CompiledShaderProgram vanilla(GpuProgram program)
    {
        return (CompiledShaderProgram) (Object) program;
    }

    /** @return the one the next draw goes with, or {@code null} */
    public static GpuProgram current()
    {
        return of(RenderSystem.getShader());
    }

    public static GpuProgram get(ShaderProgram key)
    {
        return of(Minecraft.getInstance().getShaderManager().getProgram(key));
    }

    public static void use(GpuProgram program)
    {
        RenderSystem.setShader(vanilla(program));
    }

    public static void use(Supplier<GpuProgram> program)
    {
        use(program.get());
    }

    /** @return the vertices the program takes: the game does not keep it with the program, so it is known by which one it is */
    public static VertexFormat format(GpuProgram program)
    {
        if (program != null && program == BBSPrograms.getPickerBillboardNoShadingProgram())
        {
            return DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR;
        }

        if (isPositionTexture(program))
        {
            return DefaultVertexFormat.POSITION_TEX;
        }

        if (program != null && program == BBSPrograms.getFadedParticle())
        {
            return DefaultVertexFormat.PARTICLE;
        }

        if (program != null && program == BBSPrograms.getFadedImage() || program == positionTexColor())
        {
            return DefaultVertexFormat.POSITION_TEX_COLOR;
        }

        return DefaultVertexFormat.ENTITY;
    }

    /** Whether it takes vertices with a position and a texture, and no more (the glint of the game). */
    public static boolean isPositionTexture(GpuProgram program)
    {
        if (program == null)
        {
            return false;
        }

        /* Iris gives the same program of entities for the glint and for the entities in the pass of the shadows */
        boolean glint = !BBSRendering.isIrisShadowPass()
            && (program == glint() || program == armorEntityGlint() || program == get(CoreShaders.RENDERTYPE_GLINT_TRANSLUCENT));

        return glint || program == positionTex();
    }

    public static GpuProgram positionColor()
    {
        return get(CoreShaders.POSITION_COLOR);
    }

    public static GpuProgram positionTex()
    {
        return get(CoreShaders.POSITION_TEX);
    }

    public static GpuProgram positionTexColor()
    {
        return get(CoreShaders.POSITION_TEX_COLOR);
    }

    public static GpuProgram particle()
    {
        return get(CoreShaders.PARTICLE);
    }

    public static GpuProgram text()
    {
        return get(CoreShaders.RENDERTYPE_TEXT);
    }

    public static GpuProgram lines()
    {
        return get(CoreShaders.RENDERTYPE_LINES);
    }

    public static GpuProgram leash()
    {
        return get(CoreShaders.RENDERTYPE_LEASH);
    }

    public static GpuProgram entityCutout()
    {
        return get(CoreShaders.RENDERTYPE_ENTITY_CUTOUT);
    }

    public static GpuProgram entityTranslucent()
    {
        return get(CoreShaders.RENDERTYPE_ENTITY_TRANSLUCENT);
    }

    /** Under 1.21.4 the game draws with the one of the items what it drew with this. */
    public static GpuProgram entityTranslucentCull()
    {
        return get(CoreShaders.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL);
    }

    /** The same for a closed surface, whose far side is not drawn: here the state says it. */
    public static GpuProgram closed(GpuProgram program)
    {
        return program;
    }

    public static GpuProgram itemEntityTranslucentCull()
    {
        return get(CoreShaders.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL);
    }

    public static GpuProgram armorCutoutNoCull()
    {
        return get(CoreShaders.RENDERTYPE_ARMOR_CUTOUT_NO_CULL);
    }

    public static GpuProgram glint()
    {
        return get(CoreShaders.RENDERTYPE_GLINT);
    }

    public static GpuProgram armorEntityGlint()
    {
        return get(CoreShaders.RENDERTYPE_ARMOR_ENTITY_GLINT);
    }

    /** The one a shader pack draws the models of the forms with. */
    public static GpuProgram packModel()
    {
        return entityTranslucentCull();
    }

    /** The one a layer that starts to draw has. */
    public static GpuProgram ofLayer(RenderType layer)
    {
        return current();
    }

    /** The one the strips of a movement are drawn with. */
    public static GpuProgram strip()
    {
        return entityTranslucent();
    }

    /** @return the name of the value that says how a program uses the mask of the body, or {@code null} when it does not read it */
    public static String bodyMask(GpuProgram program)
    {
        if (GpuUniform.of(program, "UseMask") != null)
        {
            return "UseMask";
        }

        return GpuUniform.of(program, "UseBodyMask") != null ? "UseBodyMask" : null;
    }

    /** Nothing to do: each program already has the values that were set for it. */
    public static void send(GpuProgram program)
    {}

    /** Whether the shells over an opaque body need its mask under a shader pack: its own pass does not hide every fragment, like the ones of a skin with a cutout layer. */
    public static boolean masksOpaqueBodies()
    {
        return false;
    }
}
