package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.GpuUniform;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.function.Supplier;

/**
 * The programs of the game and the one that draws now. Since 1.21.5 the game has no program of its own outside of a render pass: each one is
 * taken from the pipeline it belongs to, and the one that draws is kept here.
 */
public final class Programs
{
    private static GpuProgram current;

    private Programs()
    {}

    public static GpuProgram of(GlProgram program)
    {
        return (GpuProgram) (Object) program;
    }

    public static GlProgram vanilla(GpuProgram program)
    {
        return (GlProgram) (Object) program;
    }

    public static GpuProgram current()
    {
        return current;
    }

    /** The program of a pipeline, or the one the shader pack draws it with. */
    public static GpuProgram get(RenderPipeline pipeline)
    {
        return of(BBSShaders.program(pipeline));
    }

    /** The program of a pipeline, whatever the shader pack does. */
    public static GpuProgram own(RenderPipeline pipeline)
    {
        return of(BBSShaders.getProgram(pipeline));
    }

    public static Supplier<GpuProgram> lazy(RenderPipeline pipeline)
    {
        return () -> get(pipeline);
    }

    public static RenderPipeline pipeline(GpuProgram program)
    {
        return BBSShaders.pipelineOf(vanilla(program));
    }

    public static void use(GpuProgram program)
    {
        current = program;
    }

    public static void use(Supplier<GpuProgram> program)
    {
        use(program.get());
    }

    public static VertexFormat format(GpuProgram program)
    {
        return BBSShaders.formatOf(vanilla(program));
    }

    public static boolean isPositionTexture(GpuProgram program)
    {
        return BBSShaders.isPositionTextureProgram(vanilla(program));
    }

    public static GpuProgram positionColor()
    {
        return get(Draw.getPositionColorLayer().pipeline());
    }

    public static GpuProgram positionTexColor()
    {
        return get(RenderPipelines.GUI_TEXTURED);
    }

    public static GpuProgram text()
    {
        return get(RenderPipelines.TEXT);
    }

    public static GpuProgram lines()
    {
        return get(RenderPipelines.LINES);
    }

    public static GpuProgram leash()
    {
        return get(RenderPipelines.LEASH);
    }

    public static GpuProgram entityCutout()
    {
        return get(RenderPipelines.ENTITY_CUTOUT);
    }

    public static GpuProgram entityTranslucent()
    {
        return get(RenderPipelines.ENTITY_TRANSLUCENT);
    }

    public static GpuProgram entityTranslucentCull()
    {
        return get(RenderPipelines.ITEM_ENTITY_TRANSLUCENT_CULL);
    }

    /** The same for a closed surface, whose far side is not drawn: here the state says it. */
    public static GpuProgram closed(GpuProgram program)
    {
        return program;
    }

    public static GpuProgram itemEntityTranslucentCull()
    {
        return get(RenderPipelines.ITEM_ENTITY_TRANSLUCENT_CULL);
    }

    public static GpuProgram armorCutoutNoCull()
    {
        return get(RenderPipelines.ARMOR_CUTOUT_NO_CULL);
    }

    public static GpuProgram glint()
    {
        return get(RenderPipelines.GLINT);
    }

    /** In this version the armor and the items share their glint. */
    public static GpuProgram armorEntityGlint()
    {
        return get(RenderPipelines.GLINT);
    }

    public static GpuProgram particle()
    {
        return get(RenderPipelines.TRANSLUCENT_PARTICLE);
    }

    public static GpuProgram positionTex()
    {
        return get(RenderPipelines.GUI_TEXTURED);
    }

    /** The one a shader pack draws the models of the forms with. */
    public static GpuProgram packModel()
    {
        return BBSRendering.getEntityTranslucentProgram();
    }

    /** The one a layer that starts to draw has. */
    public static GpuProgram ofLayer(RenderType layer)
    {
        if (BBSRendering.isIrisWorldShadersEnabled() && !BBSRendering.isRenderingIsolatedContent())
        {
            /* A shader pack draws the layers of the game with its own programs, each one with the one of its pipeline */
            GpuProgram pack = IrisUtils.getProgram(layer.pipeline());

            if (pack != null)
            {
                return pack;
            }
        }

        return BBSRendering.getImmediateProgram(layer.pipeline());
    }

    /** The one the strips of a movement are drawn with. */
    public static GpuProgram strip()
    {
        return BBSRendering.getEntityTranslucentProgram();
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
        return true;
    }
}
