package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.FadedPrograms;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.iris.MaterialUniformScope;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.CoreShaders;
import net.minecraft.client.renderer.GameRenderer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;

import java.util.function.Supplier;

/**
 * The draws of a form that is one mesh of its own on the GPU (an extruded image, the shape of a path), with its color modifiers and its glint.
 *
 * @param mesh as the geometry modifiers leave it. It is asked for in each draw: one that waited in a queue finds its own, or makes it again
 * @param normal how strong the relief of its material is
 * @param specular how strong the shine of its material is
 */
public record VaoPass(Supplier<ModelVAO> mesh, PoseStack stack, int overlay, float normal, float specular)
{
    /** The program that such a form is drawn with when it is not picked. */
    public static Supplier<CompiledShaderProgram> getProgram(FormRenderingContext context, boolean shading)
    {
        /* An image drawn into the buffer of a framebuffer form under a pack: with the program of the model, flat, and writing the attachments of its PBR when it has any (see FramebufferEmission) */
        if (context.stencilMap == null && !context.ui && FramebufferEmission.inFill() && BBSRendering.isFramebufferContentUnlit())
        {
            return BBSShaders::getModel;
        }

        return isShaded(shading) ? BBSShaders.vanilla(CoreShaders.RENDERTYPE_ENTITY_TRANSLUCENT) : FadedPrograms::image;
    }

    public static Supplier<CompiledShaderProgram> getPicker(boolean shading)
    {
        return isShaded(shading) ? BBSShaders::getPickerBillboardProgram : BBSShaders::getPickerBillboardNoShadingProgram;
    }

    private static boolean isShaded(boolean shading)
    {
        return shading || BBSRendering.isIrisWorldShadersEnabled();
    }

    /** The form once per pass of the colour effects; with none it is the one draw there always was. */
    public void effects(ColorPassPlan plan, ColorBounds bounds, Supplier<CompiledShaderProgram> shader, Color tint, int light)
    {
        VanillaFormColorPass.run(plan, bounds, this.stack, tint, light, shader, (program, shade, illumination) ->
        {
            CompiledShaderProgram effect = VanillaFormColorPass.shaderOf(program);

            Supplier<CompiledShaderProgram> used = effect == null ? shader : () -> effect;
            /* The one of the game for an image with no light has no room for the holes */
            Supplier<CompiledShaderProgram> able = used.get() != null && BBSShaders.formatOf(used.get()) == DefaultVertexFormat.POSITION_TEX_COLOR ? BBSShaders::getFlatImage : used;
            ModelVAO shown = this.mesh.get();

            this.draw(shown == null || shown.getHoles() == null ? used : able, shown, shade, illumination);
        });
    }

    /** The glint of the modifier over the form: the geometry drawn again with the glint program, limited by the alpha of the image. */
    public void glint(GlintTable glint, float opacity, int maskTexture, int light)
    {
        GlintModelPass.supportingFormUv(() -> GlintModelPass.render(glint, opacity, GlintFamily.ENTITY, null, this.stack, maskTexture, light, (program, tint, illumination) ->
        {
            GameRenderer gameRenderer = Minecraft.getInstance().gameRenderer;

            ModelVAO shown = this.mesh.get();

            gameRenderer.lightTexture().turnOnLightLayer();
            ModelVAORenderer.render(program.get(), GlintModelPass.isFormUv() ? shown.formUv() : shown, this.stack, 1F, 1F, 1F, 1F, illumination, this.overlay);
            gameRenderer.lightTexture().turnOffLightLayer();
        }));
    }

    private void draw(Supplier<CompiledShaderProgram> shader, ModelVAO data, Color color, int light)
    {
        GameRenderer gameRenderer = Minecraft.getInstance().gameRenderer;

        /* A redraw of an effect (a glow adds, a darkening one multiplies) brings its own blend, which this must not put the default one over */
        boolean redrawing = ModelSurfaceColorPass.isRedrawing();

        RenderSystem.enableBlend();

        if (!redrawing)
        {
            RenderSystem.defaultBlendFunc();
        }

        gameRenderer.lightTexture().turnOnLightLayer();
        gameRenderer.overlayTexture().setupOverlayColor();

        CompiledShaderProgram program = shader.get();

        /* The normal and specular intensity of the form in the program that draws it, as a model form does with its materials */
        try (MaterialUniformScope intensity = new MaterialUniformScope(program, this.normal, this.specular))
        {
            ModelVAORenderer.render(program, data, this.stack, color.r, color.g, color.b, color.a, light, this.overlay);
        }

        if (!redrawing)
        {
            RenderSystem.disableBlend();
        }

        gameRenderer.lightTexture().turnOffLightLayer();
        gameRenderer.overlayTexture().teardownOverlayColor();
    }
}
