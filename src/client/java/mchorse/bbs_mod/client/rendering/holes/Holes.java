package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.modifiers.geometry.mesh.HoleAmounts;

import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.CoreShaders;
import net.minecraft.client.renderer.texture.OverlayTexture;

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
    private CompiledShaderProgram program;

    /** Whether all the programs that blocks are drawn with leave the holes out. One of a shader pack or of a resource pack may not have taken them. */
    public static boolean areSupportedByBlocks()
    {
        return HoleScope.supports(BBSShaders.program(CoreShaders.RENDERTYPE_ENTITY_CUTOUT))
            && HoleScope.supports(BBSShaders.program(CoreShaders.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL))
            && (BBSRendering.isIrisShadersEnabled() || HoleScope.supports(BBSShaders.getModel()));
    }

    /** Whether a program leaves out what falls on the holes. */
    public static boolean areSupportedBy(CompiledShaderProgram program)
    {
        return HoleScope.supports(program);
    }

    /** @return the attribute to give the places of the vertices in, for a program that takes the holes */
    public static int slotOf(CompiledShaderProgram program)
    {
        return HoleScope.slotOf(program);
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

    /** Gives them to the program that is about to draw; it goes after the state of its layer, and {@link #finish} after the last one. */
    public void begin()
    {
        this.begin(RenderSystem.getShader(), OverlayTexture.NO_OVERLAY);
    }

    /** @param overlay the one of the draw, whose place in the vertices is taken, when its groups do not have their own */
    public void begin(CompiledShaderProgram program, int overlay)
    {
        this.finish();
        this.program = program;
        this.scope = HoleScope.supports(program) && !HoleScope.isTaken(program) ? new HoleScope(program, this.texture.id(), this.amounts, this.overlays == null ? new int[] {overlay} : this.overlays, this.overlays != null) : null;
    }

    /** @return the same ones, for another draw while these are still in a program */
    public Holes again()
    {
        return new Holes(this.texture, this.amounts, this.overlays);
    }

    /** @return the program that has them now, or {@code null} */
    public CompiledShaderProgram program()
    {
        return this.scope == null ? null : this.program;
    }

    /** Whether a program has them now. */
    public boolean areDrawn()
    {
        return this.scope != null;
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
