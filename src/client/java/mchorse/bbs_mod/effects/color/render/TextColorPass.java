package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.IrisTextProgram;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import org.slf4j.LoggerFactory;

/**
 * The colour modifiers on the text of a Label form: the executor of the text layers of vanilla. Their glyph quads carry
 * no normal or overlay, so every program of the passes (the draw itself, the glow capture and the emission redraws) has
 * a text variant, chosen through {@link ColorShaders#TEXT}.
 */
public final class TextColorPass
{
    /** A thin slab around the flat text, so a FORM mask has a depth to measure against. */
    private static final double SLAB = 0.01D;

    private TextColorPass()
    {}

    /** @return whether the text program of the pack was patched to take the color effects and their masks (so the effects of the text run in it, as the ones of an entity) */
    private static boolean packTakesEffects()
    {
        if (!VanillaFormColorPass.usesPack())
        {
            return false;
        }

        ShaderProgram program = IrisTextProgram.get();

        return program != null && ColorMaskUniformScope.supports(program.getGlRef());
    }

    /* TEMP-DIAG text-pack: why the shader effects of a label do not show under a pack (remove when fixed) */
    private static long diagTime;
    private static String diagSignature = "";
    private static final java.util.Set<String> diagSeen = new java.util.HashSet<>();

    private static void diag(ColorPassPlan formPlan, ColorPassPlan plan)
    {
        long now = System.currentTimeMillis();

        String signature = formPlan.steps().stream().map((step) -> step.kind() + "/" + step.masks().size()).toList() + "->" + plan.steps().stream().map((step) -> step.kind().toString()).toList();

        /* Every distinct combination once (several labels draw in a frame): a plan of steps with their values */
        String values = plan.steps().stream().map((step) -> step.kind() + ":" + step.a() + "," + step.b() + "," + step.c() + "," + step.d() + "/" + step.masks().size()).toList().toString();

        if (!VanillaFormColorPass.usesPack() || diagSeen.size() > 60 || !diagSeen.add(signature + values))
        {
            return;
        }

        diagTime = now;
        diagSignature = signature;

        ShaderProgram program = IrisTextProgram.get();
        int ref = program == null ? -1 : program.getGlRef();

        LoggerFactory.getLogger("BBS/DiagText").info("usesPack=true program={} ref={} maskSupports={} layerSupports={} formSteps={} formShaderSteps={} drawnSteps={} drawnShader={} takes={}",
            program == null ? "null" : program.getName(), ref, program != null && ColorMaskUniformScope.supports(ref), program != null && ColorLayerUniformScope.supports(ref),
            formPlan.steps().size(), formPlan.shaderSteps().steps().size(), plan.steps().size(), plan.shaderSteps().steps().size(), packTakesEffects());

        for (ColorPassPlan.Step step : plan.steps())
        {
            LoggerFactory.getLogger("BBS/DiagText").info("step kind={} a={} b={} c={} d={} e={} mode={} masks={} limbs={}", step.kind(), step.a(), step.b(), step.c(), step.d(), step.e(), step.mode(), step.masks().size(), step.limbs());
        }
    }

    /**
     * @param scale the size of a text pixel in blocks
     * @return the box of the text in the space the form is placed in (before the pixels are scaled, so in blocks): the
     *         text grows down in pixels, which is up in blocks
     */
    public static ColorBounds bounds(float scale, int x, int y, int w, int h)
    {
        return new ColorBounds(x * scale, -(y + h) * scale, -SLAB, (x + w) * scale, -y * scale, SLAB);
    }

    /**
     * Draws the text with the effects of the plan.
     *
     * @param root the stack of the form where the bounds are measured, before the pixels are scaled
     * @param draw draws the text with the given shader ({@link VanillaFormColorPass#PLAIN} when it keeps the one of vanilla)
     */
    public static void run(ColorPassPlan formPlan, ColorBounds bounds, MatrixStack root, Color color, int light, ModelSurfaceColorPass.Draw draw)
    {
        ColorPassPlan plan = packTakesEffects() ? formPlan.forLimb(null).visibleIn(bounds).withoutLuminous() : VanillaFormColorPass.glowEffectsOf(formPlan, bounds);

        diag(formPlan, plan);

        if (plan.isEmpty())
        {
            draw.render(VanillaFormColorPass.PLAIN, color, light);

            return;
        }

        ModelSurfaceColorPass.render(plan, bounds, false, root, VanillaFormColorPass.PLAIN, ColorShaders.TEXT, color, light, draw);
    }
}
