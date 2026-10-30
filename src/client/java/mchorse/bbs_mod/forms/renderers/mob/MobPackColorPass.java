package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.render.ColorLayerUniformScope;
import mchorse.bbs_mod.effects.color.render.ColorMaskUniformScope;
import mchorse.bbs_mod.effects.color.render.ColorWorldView;
import mchorse.bbs_mod.effects.glint.render.GlintLayers;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The effects of the colour modifiers over a mob drawn with a shader pack. The pack draws each layer of the mob with a program of its own
 * (the entity programs, patched to take the colour layers), which is only known when the layer starts to draw: {@link #layer} puts the
 * layers of the plan in that program, once per program, and {@link #close()} puts them back.
 */
public final class MobPackColorPass implements AutoCloseable
{
    private final ColorPassPlan plan;
    private final ColorBounds bounds;
    private final Matrix4f rootView;
    private final Set<Integer> programs = new HashSet<>();
    private final List<ColorMaskUniformScope> masks = new ArrayList<>();
    private final List<ColorLayerUniformScope> layers = new ArrayList<>();

    /** @return whether the mob is drawn into the world with a shader pack, whose programs take the effects instead of the ones of BBS */
    public static boolean isActive()
    {
        return BBSRendering.isIrisShadersEnabled() && BBSRendering.isRenderingWorld() && !BBSRendering.isIrisShadowPass();
    }

    /** @param root the stack of the form, where the bounds of the plan are measured */
    public MobPackColorPass(ColorPassPlan plan, ColorBounds bounds, MatrixStack root)
    {
        this.plan = plan;
        this.bounds = bounds;
        this.rootView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(root.peek().getPositionMatrix());
    }

    /** Called when a layer of the mob starts to draw, with its program already set. */
    public void layer(RenderLayer layer)
    {
        ShaderProgram shader = RenderSystem.getShader();

        if (shader == null || GlintLayers.isVanillaGlint(layer) || GlintLayers.isNotGeometry(layer))
        {
            return;
        }

        int program = shader.getGlRef();

        if (!this.programs.add(program) || !ColorMaskUniformScope.supports(program) || !ColorLayerUniformScope.supports(program))
        {
            return;
        }

        this.masks.add(new ColorMaskUniformScope(program, ColorEffects.DEFAULT, this.rootView, SurfaceColor.DISABLED, 0));
        this.layers.add(new ColorLayerUniformScope(program, this.plan, this.bounds, this.rootView, ColorWorldView::current));
    }

    @Override
    public void close()
    {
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
