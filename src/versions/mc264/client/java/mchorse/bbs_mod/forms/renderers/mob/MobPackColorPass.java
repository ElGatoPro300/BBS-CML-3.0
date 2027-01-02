package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFade;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.render.ColorLayerUniformScope;
import mchorse.bbs_mod.effects.color.render.ColorMaskUniformScope;
import mchorse.bbs_mod.effects.color.render.ColorWorldView;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.effects.color.render.SurfaceBlend;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintLayers;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.DrawLook;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.renderer.rendertype.RenderType;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The effects of the colour modifiers over a mob drawn with a shader pack. The pack draws each layer of the mob with a program of its own
 * (the entity programs, patched to take the colour layers), which is only known when the layer starts to draw: {@link #layer} puts the
 * layers of the plan in that program, once per program, and {@link #close()} puts them back.
 */
public final class MobPackColorPass implements AutoCloseable
{
    /** How the redraw in progress goes over the mob. */
    private static SurfaceBlend redrawingBlend;

    private final ColorPassPlan plan;
    private final ColorBounds bounds;
    private final Matrix4f rootView;
    private final ColorEffects effects;
    private final SurfaceColor surface;
    private final int mode;
    private final BlendFactor blendSource;
    private final BlendFactor blendDestination;
    private final boolean redraw;
    private final float gain;
    private final SoftFade fade = BBSModClient.getSoftTransparency().getFade();
    /** The fade there was before a redraw opened its own. */
    private float previousFade;
    /** How the redraw there was before this one goes over the mob. */
    private SurfaceBlend previousBlend;
    private boolean applied;
    private final List<ColorMaskUniformScope> masks = new ArrayList<>();
    private final List<ColorLayerUniformScope> layers = new ArrayList<>();
    private final List<PackEmission> boosts = new ArrayList<>();
    private float emission;

    /** @return the brightness of a colour above 1, which the colour of a vertex (a byte a channel) cannot hold; the program multiplies it back */
    public static float gainOf(Color color)
    {
        return Math.max(1F, Math.max(color.r, Math.max(color.g, color.b)));
    }

    /** @return the colour with the brightness of {@link #gainOf} taken out, as a vertex can hold it */
    public static Color unitOf(Color color, float gain)
    {
        return new Color().set(color.r / gain, color.g / gain, color.b / gain, color.a);
    }

    /** @return whether the mob is drawn into the world with a shader pack, whose programs take the effects instead of the ones of BBS */
    public static boolean isActive()
    {
        return VanillaFormColorPass.usesPack() && !BBSRendering.isIrisShadowPass();
    }

    /** @return how the redraw in progress goes over the form, for the versions where the blend of a layer is in its pipeline: the one of the pass, or the one of a flat form or a text */
    public static SurfaceBlend redrawingBlend()
    {
        return redrawingBlend == null ? ModelSurfaceColorPass.redrawingBlend() : redrawingBlend;
    }

    private MobPackColorPass(ColorPassPlan plan, ColorBounds bounds, PoseStack root, ColorEffects effects, SurfaceColor surface, int mode, boolean redraw, BlendFactor blendSource, BlendFactor blendDestination, float gain)
    {
        this.plan = plan;
        this.bounds = bounds;
        this.rootView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(root.last().pose());
        this.effects = effects;
        this.surface = surface;
        this.mode = mode;
        this.redraw = redraw;
        this.blendSource = blendSource;
        this.blendDestination = blendDestination;
        this.gain = gain;
    }

    /**
     * The pass of the effects the shader runs before lighting (tint, paint, grade); with an empty plan the layers keep the program as it is.
     *
     * @param root the stack of the form, where the bounds of the plan are measured
     */
    public static MobPackColorPass shaderSteps(ColorPassPlan plan, ColorBounds bounds, PoseStack root)
    {
        return new MobPackColorPass(plan, bounds, root, ColorEffects.DEFAULT, SurfaceColor.DISABLED, 0, false, BlendFactor.ONE, BlendFactor.ZERO, 1F);
    }

    /**
     * A redraw over the mob for a glow (mode 2) or a luminous paint (mode 3): the surface in the program of each layer, drawn over what is
     * there with the blend given and no depth written.
     *
     * @param layers the effect alone, with the masks that restrict it
     * @param gain   the brightness the colour of the layers is multiplied by, which the colour of a vertex cannot hold (see {@link #gainOf})
     */
    /** @param blendSource the number OpenGL gives to the factor */
    public static MobPackColorPass redraw(SurfaceColor surface, int mode, ColorPassPlan layers, ColorBounds bounds, PoseStack root, int blendSource, int blendDestination, float gain)
    {
        return redraw(surface, mode, layers, bounds, root, GlState.factor(blendSource), GlState.factor(blendDestination), gain);
    }

    public static MobPackColorPass redraw(SurfaceColor surface, int mode, ColorPassPlan layers, ColorBounds bounds, PoseStack root, BlendFactor blendSource, BlendFactor blendDestination, float gain)
    {
        MobPackColorPass pass = new MobPackColorPass(layers, bounds, root, new ColorEffects(0F, 1F, 0F, 1F, surface.mask()), surface, mode, true, blendSource, blendDestination, gain);

        pass.previousFade = pass.fade.open(surface.intensity());
        pass.previousBlend = redrawingBlend;
        redrawingBlend = mode == 3 ? SurfaceBlend.COVER : surface.intensity() > 0F ? SurfaceBlend.ADD : SurfaceBlend.DARKEN;

        return pass;
    }

    /**
     * Gives the layers of the pass the emission boost of the pack, so what they draw is not shaded again (a luminous paint): the programs that take it get it once, and it is taken off when the
     * pass closes.
     */
    public MobPackColorPass emitting(float value)
    {
        this.emission = value;

        return this;
    }

    /** Called when a layer of the mob starts to draw, with its program already set. */
    public void layer(RenderType layer)
    {
        RenderPipeline shader = BBSShaders.program(RenderPipelineUtils.pipeline(layer));

        if (this.redraw)
        {
            /* Here and not when the pass is made: the state that is kept around the redraw would keep it too, and leave the next forms with no depth */
            GlState.depthMask(false);
        }

        if (shader == null || GlintLayers.isVanillaGlint(layer) || GlintLayers.isNotGeometry(layer))
        {
            return;
        }

        applyGain(this.gain);

        if (this.redraw)
        {
            /* The layer set its own state when it started: the redraw is added over the mob, not drawn into it */
            GlState.enableBlend();
            GlState.blendFuncSeparate(this.blendSource, this.blendDestination, BlendFactor.ONE, BlendFactor.ZERO);
            DepthConvention.depthCloserOrEqual();
        }

        if (this.plan.isEmpty() && !this.redraw)
        {
            return;
        }

        if (this.applied || !ColorMaskUniformScope.supports(shader)
            || (!this.plan.isEmpty() && !ColorLayerUniformScope.supports(shader))
            || (this.mode != 0 && !BBSUniforms.hasField(Programs.vanilla(shader), "bbsSurfaceMode")))
        {
            return;
        }

        this.applied = true;
        this.masks.add(new ColorMaskUniformScope(this.effects, this.rootView, this.surface, this.mode));

        if (this.emission > 0F && PackEmission.supports(shader))
        {
            this.boosts.add(new PackEmission(this.emission));
        }

        if (!this.plan.isEmpty())
        {
            this.layers.add(new ColorLayerUniformScope(this.plan, this.bounds, this.rootView, ColorWorldView::current));
        }
    }

    /** @return whether the pass is a redraw over the mob, which brings its own blend */
    public boolean isRedraw()
    {
        return this.redraw;
    }

    /** Puts the brightness in the colour the programs multiply by; the layer of the pack does not reset it. */
    public static void applyGain(float gain)
    {
        if (gain != 1F)
        {
            DrawLook.setColor(gain, gain, gain, 1F);
        }
    }

    @Override
    public void close()
    {
        if (this.redraw)
        {
            this.fade.close(this.previousFade);
            redrawingBlend = this.previousBlend;
        }

        if (this.gain != 1F)
        {
            DrawLook.setColor(1F, 1F, 1F, 1F);
        }

        for (int i = this.boosts.size() - 1; i >= 0; i--)
        {
            this.boosts.get(i).close();
        }

        for (int i = this.layers.size() - 1; i >= 0; i--)
        {
            this.layers.get(i).close();
        }

        for (int i = this.masks.size() - 1; i >= 0; i--)
        {
            this.masks.get(i).close();
        }
    }
}
