package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.OverlayTexture;

import com.mojang.blaze3d.systems.RenderSystem;

/** The holes of one draw: the picture, which all the copies of a form share, and how many of its blocks are gone. Render thread only. */
public final class Holes
{
    private final HoleTexture texture;
    private final float amount;
    /** The program that has them now, or {@code null}. */
    private HoleScope scope;

    /** Whether all the programs that blocks are drawn with leave the holes out. One of a shader pack or of a resource pack may not have taken them. */
    public static boolean areSupportedByBlocks()
    {
        return HoleScope.supports(GameRenderer.getRenderTypeEntityCutoutProgram())
            && HoleScope.supports(GameRenderer.getRenderTypeEntityTranslucentCullProgram())
            && (BBSRendering.isIrisShadersEnabled() || HoleScope.supports(BBSShaders.getModel()));
    }

    public Holes(HoleTexture texture, float amount)
    {
        this.texture = texture;
        this.amount = amount;
    }

    /** Gives them to the program that is about to draw; it goes after the state of its layer, and {@link #finish} after the last one. */
    public void begin()
    {
        this.finish();

        ShaderProgram program = RenderSystem.getShader();

        this.scope = HoleScope.supports(program) ? new HoleScope(program, this.texture.id(), this.amount, OverlayTexture.DEFAULT_UV) : null;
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
