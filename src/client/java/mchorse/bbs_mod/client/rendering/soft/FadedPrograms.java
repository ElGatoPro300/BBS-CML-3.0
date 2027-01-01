package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.glint.render.GlintLayers;
import mchorse.bbs_mod.graphics.PipelineVariants;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Programs for what fades with no shader pack: some of the game test the alpha of the texture times the opacity, and these test the texture
 * alone. With a pack the pipelines of the game are kept, since the pack takes their place (its limit is lowered by {@link SoftFade}).
 */
public final class FadedPrograms
{
    private static final Identifier TEXT = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_soft");
    private static final Identifier ITEM = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/faded_item");
    private static final Identifier ENTITY = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/faded_entity");
    private static final Identifier GAME_ITEM = Identifier.withDefaultNamespace("core/item");
    private static final Identifier GAME_ENTITY = Identifier.withDefaultNamespace("core/entity");
    private static final Map<RenderPipeline, RenderPipeline> FADED = new IdentityHashMap<>();

    private FadedPrograms()
    {}

    /** @return the pipeline to draw with in place of one of the game, if it would leave out what is being faded now */
    public static RenderPipeline of(RenderPipeline source)
    {
        Identifier fragment = fragmentOf(source);

        if (fragment == null || !isFading(source) || BBSRendering.isIrisWorldShadersEnabled())
        {
            return source;
        }

        return FADED.computeIfAbsent(source, (key) -> build(key, fragment));
    }

    /** @return whether a pipeline of the game draws the glint along with what it covers, and not as light that is added in a draw of its own */
    public static boolean hasGlint(RenderPipeline source)
    {
        return source.getShaderDefines().flags().contains("GLINT");
    }

    private static boolean isFading(RenderPipeline source)
    {
        return BBSModClient.getSoftTransparency().getFade().isFading() || hasGlint(source) && GlintLayers.isFading();
    }

    /** Only the fragment program changes: it reads the same that the vertex program of the game gives to its own. The one of the items tests the texture alone already, but with the glint in it never gets fainter than the glint. */
    private static Identifier fragmentOf(RenderPipeline source)
    {
        if (source == RenderPipelines.TEXT || source == RenderPipelines.TEXT_POLYGON_OFFSET)
        {
            return TEXT;
        }

        if (hasGlint(source))
        {
            Identifier fragment = source.getShaders().get(ShaderType.FRAGMENT);

            return GAME_ITEM.equals(fragment) ? ITEM : GAME_ENTITY.equals(fragment) ? ENTITY : null;
        }

        return null;
    }

    private static RenderPipeline build(RenderPipeline source, Identifier fragment)
    {
        RenderPipeline pipeline = RenderPipelines.register(PipelineVariants.copy(source, Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/faded_" + FADED.size()))
            .withFragmentShader(fragment).build());

        if (BBSRendering.isIrisLoaded())
        {
            IrisFormPipelines.register(pipeline, source, source.getDepthStencilState() != null && source.getDepthStencilState().writeDepth());
        }

        return pipeline;
    }
}
