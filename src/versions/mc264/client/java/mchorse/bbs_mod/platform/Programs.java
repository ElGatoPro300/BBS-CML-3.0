package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.BbsRenderPipelines;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.function.Supplier;

/** The programs of the game and the one that draws now. In this version a program is its pipeline, which also says how it is drawn. */
public final class Programs
{
    private static GpuProgram current;

    private Programs()
    {}

    public static GpuProgram current()
    {
        return current;
    }

    /** The program of a pipeline, or the one the shader pack draws it with. */
    public static GpuProgram get(RenderPipeline pipeline)
    {
        return BBSShaders.program(pipeline);
    }

    /** The program of a pipeline, whatever the shader pack does. */
    public static GpuProgram own(RenderPipeline pipeline)
    {
        return pipeline;
    }

    public static Supplier<GpuProgram> lazy(RenderPipeline pipeline)
    {
        return () -> get(pipeline);
    }

    public static RenderPipeline pipeline(GpuProgram program)
    {
        return BBSShaders.pipelineOf(program);
    }

    /** The one of the game, which is the same here. */
    public static RenderPipeline vanilla(GpuProgram program)
    {
        return program;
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
        return BBSShaders.formatOf(program);
    }

    public static boolean isPositionTexture(GpuProgram program)
    {
        return BBSShaders.isPositionTexture(program);
    }

    public static GpuProgram positionColor()
    {
        return get(RenderPipelineUtils.pipeline(Draw.getPositionColorLayer()));
    }

    public static GpuProgram positionTexColor()
    {
        return get(BbsRenderPipelines.GUI_TEXTURED.pipeline());
    }

    public static GpuProgram text()
    {
        return get(BbsRenderPipelines.TEXT);
    }

    public static GpuProgram lines()
    {
        return get(BbsRenderPipelines.LINES);
    }

    public static GpuProgram leash()
    {
        return get(RenderPipelines.LEASH);
    }

    public static GpuProgram entityCutout()
    {
        return get(BbsRenderPipelines.ENTITY_CUTOUT_CULL);
    }

    public static GpuProgram entityTranslucent()
    {
        return get(BbsRenderPipelines.ENTITY_TRANSLUCENT);
    }

    public static GpuProgram entityTranslucentCull()
    {
        return get(BbsRenderPipelines.ENTITY_TRANSLUCENT_CULL);
    }

    /** The same for a closed surface, whose far side is not drawn: a pipeline that draws both sides does not listen to the state. */
    public static GpuProgram closed(GpuProgram program)
    {
        return program == BbsRenderPipelines.ENTITY_TRANSLUCENT ? BbsRenderPipelines.ENTITY_TRANSLUCENT_CULL : program;
    }

    public static GpuProgram itemEntityTranslucentCull()
    {
        return get(BbsRenderPipelines.ITEM_TRANSLUCENT);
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

    public static GpuProgram positionTex()
    {
        return get(BbsRenderPipelines.GUI_TEXTURED.pipeline());
    }

    /** The one a shader pack draws the models of the forms with. */
    public static GpuProgram packModel()
    {
        return BBSRendering.getEntityTranslucentProgram();
    }

    /** The one a layer that starts to draw has. */
    public static GpuProgram ofLayer(RenderType layer)
    {
        return BBSRendering.resolveImmediatePipeline(RenderPipelineUtils.pipeline(layer));
    }

    /** The one the strips of a movement are drawn with. */
    public static GpuProgram strip()
    {
        return BBSRendering.getEntityTranslucentProgram();
    }

    /** @return the name of the value that says how a program uses the mask of the body, or {@code null} when it does not read it */
    public static String bodyMask(GpuProgram program)
    {
        return BBSShaders.bodyMaskUniform(program);
    }

    /** Nothing to do: each draw takes the values that were set. */
    public static void send(GpuProgram program)
    {}

    /** Whether the shells over an opaque body need its mask under a shader pack: its own pass does not hide every fragment, like the ones of a skin with a cutout layer. */
    public static boolean masksOpaqueBodies()
    {
        return true;
    }
}
