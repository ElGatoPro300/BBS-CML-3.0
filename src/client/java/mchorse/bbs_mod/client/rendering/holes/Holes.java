package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleAmounts;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.OverlayTexture;

import com.mojang.blaze3d.systems.RenderSystem;

/** The holes of one draw: the picture, which all the copies of a form share, and how many of its blocks are gone in it. Render thread only. */
public final class Holes
{
    private final HoleTexture texture;
    private final HoleAmounts amounts;
    /** The program that has them now, or {@code null}. */
    private HoleScope scope;

    /** Whether all the programs that blocks are drawn with leave the holes out. One of a shader pack or of a resource pack may not have taken them. */
    public static boolean areSupportedByBlocks()
    {
        return HoleScope.supports(GameRenderer.getRenderTypeEntityCutoutProgram())
            && HoleScope.supports(GameRenderer.getRenderTypeEntityTranslucentCullProgram())
            && (BBSRendering.isIrisShadersEnabled() || HoleScope.supports(BBSShaders.getModel()));
    }

    /** Whether nothing asks for the vertices as they are written: what fills a framebuffer or takes an outline draws them again with programs of its own. */
    public static boolean isPlainDraw()
    {
        return !FramebufferEmission.filling() && !ModelOutlineRenderer.get().isActive();
    }

    public Holes(HoleTexture texture, HoleAmounts amounts)
    {
        this.texture = texture;
        this.amounts = amounts;
    }

    /** Gives them to the program that is about to draw; it goes after the state of its layer, and {@link #finish} after the last one. */
    public void begin()
    {
        this.begin(RenderSystem.getShader(), OverlayTexture.DEFAULT_UV);
    }

    /** @param overlay the one of the draw, whose place in the vertices is taken */
    public void begin(ShaderProgram program, int overlay)
    {
        this.finish();
        this.scope = HoleScope.supports(program) ? new HoleScope(program, this.texture.id(), this.amounts, overlay) : null;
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
