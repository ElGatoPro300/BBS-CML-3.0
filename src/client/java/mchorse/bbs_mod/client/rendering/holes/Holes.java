package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.structure.BakedStructure;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleAmounts;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import org.slf4j.LoggerFactory;

import java.util.List;

/** The holes of one draw: the picture, which all the copies of a form share, and how many of its blocks are gone in it. A draw of several limbs has it for each one ({@link HoleBatch}). Render thread only. */
public final class Holes
{
    private static boolean warned;

    private final HoleTexture texture;
    private final List<HoleAmounts> amounts;
    /** The overlay of each group, or {@code null} when it is all one and the draw says it. */
    private final int[] overlays;
    /** What gives them to the draws now, or {@code null}. */
    private HoleScope scope;
    private RenderPipeline pipeline;

    /** Whether all the programs that blocks are drawn with leave the holes out. One of a shader pack or of a resource pack may not have taken them. */
    public static boolean areSupportedByBlocks()
    {
        boolean supported = areSupportedBy(RenderPipelineUtils.pipeline(BakedStructure.getEntityLayer(false))) && areSupportedBy(RenderPipelineUtils.pipeline(BakedStructure.getEntityLayer(true)))
            && (BBSRendering.isIrisShadersEnabled() || areSupportedBy(BBSShaders.modelPipeline));

        if (!supported && !warned)
        {
            warned = true;
            LoggerFactory.getLogger("BBS/Holes").warn("The programs were loaded without the holes of a dissolve: what dissolves is cut into its blocks, which is slower");
        }

        return supported;
    }

    /** Whether what is drawn with a pipeline leaves out what falls on the holes. One whose vertices have no room for their place has to be drawn with {@link PlacedLayer#withRoom}. */
    public static boolean areSupportedBy(RenderPipeline pipeline)
    {
        return HoleSources.slotOf(PlacedLayer.withRoom(pipeline)) != null;
    }

    /** Whether the vertices give the place in the light with a pipeline, and not in the overlay. */
    public static boolean areInLight(RenderPipeline pipeline)
    {
        return HoleSources.LIGHT.equals(HoleSources.slotOf(PlacedLayer.withRoom(pipeline)));
    }

    /** Whether nothing asks for the vertices as they are written: what fills a framebuffer or takes an outline draws them again with programs of its own, and cannot do it with the ones that stay in the graphics card. */
    public static boolean isPlainDraw()
    {
        return !FramebufferEmission.filling() && !ModelOutlineRenderer.get().isActive();
    }

    public Holes(HoleTexture texture, HoleAmounts amounts)
    {
        this(texture, List.of(amounts), null);
    }

    /** The holes of several groups, which the vertices tell apart. */
    public Holes(HoleTexture texture, List<HoleAmounts> amounts, int[] overlays)
    {
        this.texture = texture;
        this.amounts = amounts;
        this.overlays = overlays;
    }

    /**
     * Gives them to what is about to be drawn with a pipeline; {@link #finish} goes after the last draw.
     *
     * @param overlay the one of the draw, whose place in the vertices is taken, when its groups do not have their own
     */
    public void begin(RenderPipeline pipeline, int overlay)
    {
        this.finish();
        this.pipeline = pipeline;
        this.scope = areSupportedBy(pipeline) ? new HoleScope(this.texture, this.amounts, this.overlays == null ? new int[] {overlay} : this.overlays, this.overlays != null) : null;
    }

    /** @return the same ones, for another draw while these are still in one */
    public Holes again()
    {
        return new Holes(this.texture, this.amounts, this.overlays);
    }

    /** @return what they were given to, while they are, or {@code null} */
    public RenderPipeline pipeline()
    {
        return this.scope == null ? null : this.pipeline;
    }

    /** Whether what is drawn now has them. */
    public boolean areDrawn()
    {
        return this.scope != null && this.scope.isCurrent();
    }

    public void finish()
    {
        if (this.scope != null)
        {
            this.scope.close();
            this.scope = null;
        }
    }
}
