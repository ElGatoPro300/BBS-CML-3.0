package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.ColorModifierPlans;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryModifiers;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleAmounts;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.OverlayTexture;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.List;

/** The holes of one draw: the picture, which all the copies of a form share, and how many of its blocks are gone in it. A draw of several limbs has it for each one ({@link HoleBatch}). Render thread only. */
public final class Holes
{
    private final HoleTexture texture;
    private final List<HoleAmounts> amounts;
    /** The overlay of each group, or {@code null} when it is all one and the draw says it. */
    private final int[] overlays;
    /** The program that has them now, or {@code null}. */
    private HoleScope scope;

    /** Whether all the programs that blocks are drawn with leave the holes out. One of a shader pack or of a resource pack may not have taken them. */
    public static boolean areSupportedByBlocks()
    {
        return HoleScope.supports(GameRenderer.getRenderTypeEntityCutoutProgram())
            && HoleScope.supports(GameRenderer.getRenderTypeEntityTranslucentCullProgram())
            && (BBSRendering.isIrisShadersEnabled() || HoleScope.supports(BBSShaders.getModel()));
    }

    /** Whether a program leaves out what falls on the holes. */
    public static boolean areSupportedBy(ShaderProgram program)
    {
        return HoleScope.supports(program);
    }

    /** Whether nothing asks for the vertices as they are written: what fills a framebuffer or takes an outline draws them again with programs of its own. */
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
     * Whether what a geometry modifier takes from a form can be left out when it is drawn. What a modifier draws over it (a glint, an outline, an effect of the color) goes by its depth, so it needs
     * the holes in the geometry.
     */
    public static boolean canBeApart(Form form)
    {
        return isPlainDraw() && ColorModifierPlans.planOf(form).isEmpty() && GlintModifierPlans.tableOf(form) == null && OutlineGeometryModifiers.tableOf(form) == null;
    }

    /** Gives them to the program that is about to draw; it goes after the state of its layer, and {@link #finish} after the last one. */
    public void begin()
    {
        this.begin(RenderSystem.getShader(), OverlayTexture.DEFAULT_UV);
    }

    /** @param overlay the one of the draw, whose place in the vertices is taken, when its groups do not have their own */
    public void begin(ShaderProgram program, int overlay)
    {
        this.finish();
        this.scope = HoleScope.supports(program) ? new HoleScope(program, this.texture.id(), this.amounts, this.overlays == null ? new int[] {overlay} : this.overlays, this.overlays != null) : null;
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
