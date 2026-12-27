package mchorse.bbs_mod.forms.renderers.strip;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The colour effects and glints that reach one thing drawn as a strip (a rope, a bobber, some motion lines) by render
 * layer. It is drawn as a textured strip with the program of the entities, which the effects know how to paint; a rope
 * that nothing reaches keeps a draw of its own.
 */
public final class StripPaint
{
    /** Nothing reaches it. */
    public static final StripPaint NONE = new StripPaint(ColorPassPlan.EMPTY, null, null);

    private final ColorPassPlan plan;
    private final GlintTable glint;
    /** The limb whose own effects reach it too ({@code limb/<bone>}), or {@code null}. */
    private final String limb;

    /**
     * What reaches the strips of an element that leave from the limbs of a form. Most of the limbs share the effects of the whole form, and only the ones some effect names have others.
     *
     * @param named the limbs that have their own
     */
    public record Limbs(ColorPassPlan plan, GlintTable glint, boolean thread, Set<String> named)
    {
        /** @return the limb a bone counts as, or {@code null} when it only takes what reaches the whole form */
        public String of(String bone)
        {
            String limb = LimbTarget.boneId(bone);

            return this.named.contains(limb) ? limb : null;
        }

        /** @param limb one of {@link #of} */
        public StripPaint paint(String limb)
        {
            return StripPaint.of(this.plan, this.glint, this.thread, limb);
        }
    }

    private StripPaint(ColorPassPlan plan, GlintTable glint, String limb)
    {
        this.plan = plan;
        this.glint = glint;
        this.limb = limb;
    }

    /** The same as {@link #of(Form, RenderLayerSet, boolean)}, for strips that leave from the limbs. */
    public static Limbs limbsOf(Form form, RenderLayerSet element, boolean thread)
    {
        ColorPassPlan plan = VanillaFormColorPass.wholePlanOf(form).forElement(element);
        GlintTable table = GlintModifierPlans.tableOf(form);
        GlintTable glint = table == null ? null : table.forElement(element);
        Set<String> named = new HashSet<>(plan.colorLimbs());

        named.addAll(plan.alphaLimbs());

        if (glint != null)
        {
            named.addAll(glint.limbs());
        }

        return new Limbs(plan, glint, thread, named);
    }

    /**
     * @param element the render layers of the element
     * @param thread  whether it is as thin as a thread, too thin for the glint of the game to show as it blends
     */
    public static StripPaint of(Form form, RenderLayerSet element, boolean thread)
    {
        return limbsOf(form, element, thread).paint(null);
    }

    private static StripPaint of(ColorPassPlan plan, GlintTable table, boolean thread, String limb)
    {
        GlintTable glint = table == null ? null : (limb == null ? table : table.forLimb(limb)).onRope(thread);

        if (glint != null && glint.isEmpty())
        {
            glint = null;
        }

        return plan.isEmpty() && glint == null ? NONE : new StripPaint(plan, glint, limb);
    }

    /** @return the opacity of the element after the alphas of the colour effects */
    public float alpha(float opacity)
    {
        float whole = this.plan.alphaOfForm(opacity);

        return this.limb == null ? whole : whole * this.plan.alphaOfLimb(this.limb, 1F);
    }

    /** @return whether the element has to be drawn through {@link #draw}; the shadow pass of a pack only takes its opacity */
    public boolean paints()
    {
        return !BBSRendering.isIrisShadowPass() && (this.glint != null || !this.plan.forLimb(this.limb).isEmpty());
    }

    /** Draws a strip whose triangles have one color each, with the program of the game. */
    public void draw(RenderStrip strip, int texture, Matrix4f matrix, int light, float opacity)
    {
        this.draw(strip, texture, matrix, light, opacity, strip.bounds(), BBSShaders.vanilla(ShaderProgramKeys.RENDERTYPE_ENTITY_TRANSLUCENT), false);
    }

    /**
     * @param texture the picture of the element, white for one without
     * @param matrix  what the points of the strip are multiplied by, {@code null} for none
     * @param light   the light of the element, for what asks for one light for all of it
     * @param opacity the opacity the element is drawn with, which fades the glint
     * @param bounds  the box the masks of the effects are measured on, in the space of the strip: strips that are one thing share theirs
     * @param plain   the program where no effect has one of its own
     * @param smooth  as in {@link StripDraw#emit}
     */
    public void draw(RenderStrip strip, int texture, Matrix4f matrix, int light, float opacity, ColorBounds bounds, Supplier<ShaderProgram> plain, boolean smooth)
    {
        MatrixStack root = new MatrixStack();

        if (matrix != null)
        {
            root.peek().getPositionMatrix().set(matrix);
        }

        StripDraw.asEntity(() ->
        {
            VanillaFormColorPass.run(this.plan.forLimb(this.limb).visibleIn(bounds), bounds, root, Color.white(), light, plain, (program, shade, illumination) ->
            {
                ShaderProgram effect = VanillaFormColorPass.shaderOf(program);

                RenderSystem.setShaderTexture(0, texture);
                RenderSystem.setShader(effect != null ? effect : plain.get());
                StripDraw.emit(strip, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, matrix, shade, illumination == light ? -1 : illumination, smooth);
            });

            if (this.glint != null)
            {
                GlintModelPass.render(this.glint, opacity, GlintFamily.ENTITY, null, root, texture, light, (program, tint, illumination) ->
                {
                    MinecraftClient.getInstance().gameRenderer.getLightmapTextureManager().enable();
                    RenderSystem.setShader(program.get());
                    StripDraw.emit(strip, BBSShaders.formatOf(program.get()), matrix, null, illumination, false);
                });
            }
        });
    }
}
