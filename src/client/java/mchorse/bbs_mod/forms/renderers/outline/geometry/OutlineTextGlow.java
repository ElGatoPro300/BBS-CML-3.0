package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.effects.color.render.ColorShaders;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** The glow of the outline of a label (see {@link OutlineTextPass}): kept apart from the pass because it needs the game's types, which the pass leaves out so it can be checked as plain Java. */
public final class OutlineTextGlow
{
    /**
     * Draws a redraw of the copies of a glow: the program of the effect, the color that carries the brightness, and what draws the copies and flushes them.
     *
     * @param restricted whether the glow is one of a color modifier that a mask or a limb restricts: its brightness cannot be baked into the color of the layers (it is not the same
     *                   everywhere), so it is a redraw with the program of the effect, which holds the masks
     */
    @FunctionalInterface
    public interface Redraw
    {
        void run(Supplier<ShaderProgram> program, Color tint, boolean restricted, Copies copies);
    }

    /** Draws the copies of the layers and flushes them, with the factor each channel of their color is multiplied by (the brightness is in the color of the program, or in the emission of a pack). */
    @FunctionalInterface
    public interface Copies
    {
        void run(float r, float g, float b);
    }

    /** How much nearer than the copies of the layer the copies of its glow are drawn, so they win the strict depth test once where they overlap. */
    private static final float GLOW_NEAR = 0.05F;

    /** How much nearer each redraw of a glow with a mask is drawn than the one before it: less than the distance between layers ({@link OutlineTextPass#LAYER}), so none passes in front of the next layer. */
    private static final float REDRAW_NEAR = 0.02F;

    private OutlineTextGlow()
    {}

    /**
     * The glow of the outline of a label: every distinct intensity, radius and tint some layer asks for (its own glow plus the glow of a color modifier that
     * reaches the whole form) is one pass of the glow of the mod, the halo and the redraw of the copies of the layers that ask for it, in the color of the
     * layer times the tint, with the brightness in the color of the program ({@link Redraw}). A darkening glow of the layers is left out. The glows that a mask or a limb
     * restricts and the luminous paints of a color modifier are redraws of every layer with the program of the effect.
     *
     * @param bounds the box of the text grown by the widest layer, where the masks and the halo are measured
     * @param root   the stack of the form where the bounds are measured
     */
    public static void glow(Form form, ColorPassPlan formPlan, float opacity, boolean inert, ColorBounds bounds, MatrixStack root, OutlineTextPass.Copy copy, Redraw redraw, OutlineTextPass.Flush flush, boolean byGeometry)
    {
        List<OutlineGeometryLayer> layers = OutlineFlatPass.withFormGlow(OutlineImmediateLayers.layersOf(form, inert), formPlan);
        Set<List<Object>> keys = new LinkedHashSet<>();

        for (OutlineGeometryLayer layer : layers)
        {
            OutlineGeometryStyle style = layer.style();

            if (style.glow() != 0F && layer.inflate() > 0F && !(byGeometry && OutlineTextGeometry.eligible(layer)))
            {
                keys.add(List.of(style.glow(), style.glowRadius(), style.glowTint()));
            }
        }

        int budget = Math.max(8, OutlineTextPass.MAX_COPIES / Math.max(1, layers.size()));

        for (List<Object> key : keys)
        {
            float intensity = (Float) key.get(0);
            float radius = (Float) key.get(1);
            int tint = (Integer) key.get(2);
            ColorPassPlan.Step step = new ColorPassPlan.Step(ColorPassPlan.Kind.GLOW, 1F, 1F, 1F, intensity, radius, ColorPassPlan.TintMode.MULTIPLY, List.of());

            ModelSurfaceColorPass.renderAddedPasses(ColorPassPlan.of(step), bounds, root, VanillaFormColorPass.PLAIN, ColorShaders.TEXT, new Color().set(1F, 1F, 1F, 1F), (program, shade, light) ->
                redraw.run(program, shade, false, (scaleR, scaleG, scaleB) ->
                    copies(layers, (layer) -> layer.style().glow() == intensity && layer.style().glowRadius() == radius && layer.style().glowTint() == tint && !(byGeometry && OutlineTextGeometry.eligible(layer)), tint, opacity, budget, scaleR, scaleG, scaleB, copy, flush, 0F)));
        }

        /* The glows of a color modifier that a mask or a limb restricts, and its luminous paints: each is a redraw of the layers with the program of the effect (which holds its
         * masks), over every layer. The plan of a draw under a pack has no luminous paint (the text leaves it out too: the pack would light it again) */
        /* Each of them is drawn nearer than the glow of the layers and than the ones before it: they add their light over it, and at the same depth the strict test between
         * their copies and the ones of the glow of the layers (the first drawn wins where the depth is equal) fought inside the area of a mask */
        int redraws = 0;

        for (ColorPassPlan.Step step : formPlan == null ? List.<ColorPassPlan.Step>of() : formPlan.steps())
        {
            boolean glow = step.kind() == ColorPassPlan.Kind.GLOW && !(step.d() > 0F && step.masks().isEmpty() && step.limbs().isEmpty());

            if (!(glow || step.kind() == ColorPassPlan.Kind.LUMINOUS) || !step.reaches(null) || step.d() == 0F)
            {
                continue;
            }

            float nearer = REDRAW_NEAR * ++redraws;

            ModelSurfaceColorPass.renderAddedPasses(ColorPassPlan.of(step), bounds, root, VanillaFormColorPass.PLAIN, ColorShaders.TEXT, new Color().set(1F, 1F, 1F, 1F), (program, shade, light) ->
                redraw.run(program, shade, true, (scaleR, scaleG, scaleB) ->
                    copies(layers, (layer) -> !byGeometry || !OutlineTextGeometry.eligible(layer), 0xFFFFFF, opacity, budget, scaleR, scaleG, scaleB, copy, flush, nearer)));
        }
    }

    /** Draws the copies of the layers the filter picks, in the color of each times the tint and the factor, and flushes each layer apart (at the depth of the glow of that layer, {@code nearer} in front of it). */
    private static void copies(List<OutlineGeometryLayer> layers, Predicate<OutlineGeometryLayer> pick, int tint, float opacity, int budget, float scaleR, float scaleG, float scaleB, OutlineTextPass.Copy copy, OutlineTextPass.Flush flush, float nearer)
    {
        for (int i = 0; i < layers.size(); i++)
        {
            OutlineGeometryStyle style = layers.get(i).style();
            float[] color = OutlineGeometryPaint.flat(style, opacity);

            if (color == null || layers.get(i).inflate() <= 0F || !pick.test(layers.get(i)))
            {
                continue;
            }

            int argb = ((int) (color[3] * 255F + 0.5F) << 24) | ((int) (color[0] * scaleR * (tint >> 16 & 255) + 0.5F) << 16) | ((int) (color[1] * scaleG * (tint >> 8 & 255) + 0.5F) << 8) | (int) (color[2] * scaleB * (tint & 255) + 0.5F);
            float depth = OutlineTextPass.BEHIND + OutlineTextPass.LAYER * (layers.size() - 1 - i) - GLOW_NEAR - nearer;

            for (float[] point : OutlineTextPass.points(layers.get(i).inflate(), budget))
            {
                copy.draw(point[0], point[1], depth, argb, LightmapTextureManager.MAX_LIGHT_COORDINATE);
            }

            flush.run(0F, depth);
        }
    }
}
