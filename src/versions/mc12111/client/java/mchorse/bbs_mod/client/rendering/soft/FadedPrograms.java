package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.PipelineVariants;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Programs for what fades with no shader pack: some of the game test the alpha of the texture times the opacity, and these test the texture
 * alone. With a pack the pipelines of the game are kept, since the pack takes their place (its limit is lowered by {@link SoftFade}).
 */
public final class FadedPrograms
{
    private static final Identifier TEXT = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_soft");
    private static final Identifier LIT = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/faded_particle");
    private static final Map<RenderPipeline, RenderPipeline> FADED = new IdentityHashMap<>();

    private FadedPrograms()
    {}

    /** @return the pipeline to draw with in place of one of the game, if it would leave out what is being faded now */
    public static RenderPipeline of(RenderPipeline source)
    {
        Identifier fragment = fragmentOf(source);

        if (fragment == null || !BBSModClient.getSoftTransparency().getFade().isFading() || BBSRendering.isIrisWorldShadersEnabled())
        {
            return source;
        }

        return FADED.computeIfAbsent(source, (key) -> build(key, fragment));
    }

    /** Only the fragment program changes: these read the same that the vertex program of the game gives to its own. */
    private static Identifier fragmentOf(RenderPipeline source)
    {
        if (source == RenderPipelines.TEXT || source == RenderPipelines.TEXT_POLYGON_OFFSET)
        {
            return TEXT;
        }

        return source == RenderPipelines.ITEM_ENTITY_TRANSLUCENT_CULL ? LIT : null;
    }

    private static RenderPipeline build(RenderPipeline source, Identifier fragment)
    {
        RenderPipeline pipeline = RenderPipelines.register(PipelineVariants.copy(source, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/faded_" + FADED.size()))
            .withFragmentShader(fragment).build());

        if (BBSRendering.isIrisLoaded())
        {
            IrisFormPipelines.register(pipeline, source, source.isWriteDepth());
        }

        return pipeline;
    }
}
