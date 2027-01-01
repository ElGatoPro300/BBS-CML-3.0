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

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.function.Supplier;

/**
 * The draws of a form that is one mesh of its own on the GPU (an extruded image, the shape of a path), with its color modifiers and its glint.
 *
 * @param mesh as the geometry modifiers leave it. It is asked for in each draw: one that waited in a queue finds its own, or makes it again
 * @param normal how strong the relief of its material is
 * @param specular how strong the shine of its material is
 */
public record VaoPass(Supplier<ModelVAO> mesh, MatrixStack stack, int overlay, float normal, float specular)
{
    /** The program that such a form is drawn with when it is not picked. */
    public static Supplier<ShaderProgram> getProgram(FormRenderingContext context, boolean shading)
    {
        /* An image drawn into the buffer of a framebuffer form under a pack: with the program of the model, flat, and writing the attachments of its PBR when it has any (see FramebufferEmission) */
        if (context.stencilMap == null && !context.ui && FramebufferEmission.inFill() && BBSRendering.isFramebufferContentUnlit())
        {
            return BBSShaders::getModel;
        }

        if (!isShaded(shading))
        {
            return FadedPrograms::image;
        }

        return BBSRendering.useIrisWorldEntityShader(true) ? GameRenderer::getRenderTypeEntityTranslucentProgram : BBSShaders::getModel;
    }

    public static Supplier<ShaderProgram> getPicker(boolean shading)
    {
        return isShaded(shading) ? BBSShaders::getPickerBillboardProgram : BBSShaders::getPickerBillboardNoShadingProgram;
    }

    private static boolean isShaded(boolean shading)
    {
        return shading || BBSRendering.isIrisWorldShadersEnabled();
    }

    /** The form once per pass of the colour effects; with none it is the one draw there always was. */
    public void effects(ColorPassPlan plan, ColorBounds bounds, Supplier<ShaderProgram> shader, Color tint, int light)
    {
        VanillaFormColorPass.run(plan, bounds, this.stack, tint, light, shader, (program, shade, illumination) ->
        {
            ShaderProgram effect = VanillaFormColorPass.shaderOf(program);

            Supplier<ShaderProgram> used = effect == null ? shader : () -> effect;
            /* The one of the game for an image with no light has no room for the holes */
            Supplier<ShaderProgram> able = used.get() != null && used.get().getFormat() == VertexFormats.POSITION_TEXTURE_COLOR ? BBSShaders::getFlatImage : used;
            ModelVAO shown = this.mesh.get();

            this.draw(shown == null || shown.getHoles() == null ? used : able, shown, shade, illumination);
        });
    }

    /** The glint of the modifier over the form: the geometry drawn again with the glint program, limited by the alpha of the image. */
    public void glint(GlintTable glint, float opacity, int maskTexture, int light)
    {
        GlintModelPass.supportingFormUv(() -> GlintModelPass.render(glint, opacity, GlintFamily.ENTITY, null, this.stack, maskTexture, light, (program, tint, illumination) ->
        {
            GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;

            ModelVAO shown = this.mesh.get();

            gameRenderer.getLightmapTextureManager().enable();
            ModelVAORenderer.render(program.get(), GlintModelPass.isFormUv() ? shown.formUv() : shown, this.stack, 1F, 1F, 1F, 1F, illumination, this.overlay);
            gameRenderer.getLightmapTextureManager().disable();
        }));
    }

    private void draw(Supplier<ShaderProgram> shader, ModelVAO data, Color color, int light)
    {
        GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;

        /* A redraw of an effect (a glow adds, a darkening one multiplies) brings its own blend, which this must not put the default one over */
        boolean redrawing = ModelSurfaceColorPass.isRedrawing();

        RenderSystem.enableBlend();

        if (!redrawing)
        {
            RenderSystem.defaultBlendFunc();
        }

        gameRenderer.getLightmapTextureManager().enable();
        gameRenderer.getOverlayTexture().setupOverlayColor();

        ShaderProgram program = shader.get();

        /* The normal and specular intensity of the form in the program that draws it, as a model form does with its materials */
        try (MaterialUniformScope intensity = new MaterialUniformScope(program, this.normal, this.specular))
        {
            ModelVAORenderer.render(program, data, this.stack, color.r, color.g, color.b, color.a, light, this.overlay);
        }

        if (!redrawing)
        {
            RenderSystem.disableBlend();
        }

        gameRenderer.getLightmapTextureManager().disable();
        gameRenderer.getOverlayTexture().teardownOverlayColor();
    }
}
