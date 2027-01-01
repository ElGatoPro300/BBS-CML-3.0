package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.rendering.holes.HoleScope;
import mchorse.bbs_mod.modifiers.color.ColorLimits;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceFactory;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

public class BBSShaders
{
    private static ShaderProgram model;
    private static ShaderProgram textModel;
    private static ShaderProgram textEmission;
    private static ShaderProgram textGlowCapture;
    private static ShaderProgram colorEffects;
    private static ShaderProgram glowCapture;
    private static ShaderProgram glowVisibility;
    private static ShaderProgram glowBlur;
    private static ShaderProgram glowComposite;
    private static ShaderProgram surfaceEmission;
    private static ShaderProgram surfaceDarkening;
    private static ShaderProgram multiLink;
    private static ShaderProgram subtitles;
    private static ShaderProgram imageOverlay;
    private static ShaderProgram flatImage;
    private static ShaderProgram fadedImage;
    private static ShaderProgram fadedParticle;
    private static ShaderProgram outlineMask;
    private static ShaderProgram outlineGeometry;
    private static ShaderProgram outlineGeometryCapture;
    private static ShaderProgram outlineTiles;
    private static ShaderProgram outlineSeed;
    private static ShaderProgram outlineFlood;
    private static ShaderProgram outlineRange;
    private static ShaderProgram outlineHorizontal;
    private static ShaderProgram outlineComposite;
    private static ShaderProgram softArmorGlint;
    private static ShaderProgram enchantGlint;
    private static ShaderProgram particleMask;
    private static ShaderProgram povHandDepth;
    private static ShaderProgram uiSharpBilinear;
    private static ShaderProgram uiTextSharp;
    private static ShaderProgram textSoft;

    private static ShaderProgram pickerPreview;
    private static ShaderProgram pickerBillboard;
    private static ShaderProgram pickerBillboardNoShading;
    private static ShaderProgram pickerParticles;
    private static ShaderProgram pickerModels;

    static
    {
        setup();
    }

    public static void setup()
    {
        /* The arrays of the colour shader have the sizes of the setting, held back by the uniform space of the card; they are
         * read here because the shaders are compiled with them */
        int requested = BBSSettings.colorEffectLimit == null ? ColorLimits.MINIMUM : BBSSettings.colorEffectLimit.get();

        ColorLimits.compile(ColorLimits.of(requested, GL11.glGetInteger(GL20.GL_MAX_FRAGMENT_UNIFORM_COMPONENTS)));

        if (model != null) model.close();
        if (textModel != null) textModel.close();
        if (textEmission != null) textEmission.close();
        if (textGlowCapture != null) textGlowCapture.close();
        if (colorEffects != null) colorEffects.close();
        if (glowCapture != null) glowCapture.close();
        if (glowVisibility != null) glowVisibility.close();
        if (glowBlur != null) glowBlur.close();
        if (glowComposite != null) glowComposite.close();
        if (surfaceEmission != null) surfaceEmission.close();
        if (surfaceDarkening != null) surfaceDarkening.close();
        if (multiLink != null) multiLink.close();
        if (subtitles != null) subtitles.close();
        if (imageOverlay != null) imageOverlay.close();
        if (flatImage != null) flatImage.close();
        if (fadedImage != null) fadedImage.close();
        if (fadedParticle != null) fadedParticle.close();
        if (outlineMask != null) outlineMask.close();
        if (outlineGeometry != null) outlineGeometry.close();
        if (outlineGeometryCapture != null) outlineGeometryCapture.close();
        if (outlineTiles != null) outlineTiles.close();
        if (outlineSeed != null) outlineSeed.close();
        if (outlineFlood != null) outlineFlood.close();
        if (outlineRange != null) outlineRange.close();
        if (outlineHorizontal != null) outlineHorizontal.close();
        if (outlineComposite != null) outlineComposite.close();
        if (softArmorGlint != null) softArmorGlint.close();
        if (enchantGlint != null) enchantGlint.close();
        if (particleMask != null) particleMask.close();
        if (povHandDepth != null) povHandDepth.close();
        if (uiSharpBilinear != null) uiSharpBilinear.close();
        if (uiTextSharp != null) uiTextSharp.close();
        if (textSoft != null) textSoft.close();

        if (pickerPreview != null) pickerPreview.close();
        if (pickerBillboard != null) pickerBillboard.close();
        if (pickerBillboardNoShading != null) pickerBillboardNoShading.close();
        if (pickerParticles != null) pickerParticles.close();
        if (pickerModels != null) pickerModels.close();

        try
        {
            ResourceFactory factory = new ProxyResourceFactory(MinecraftClient.getInstance().getResourceManager());

            model = new ShaderProgram(factory, "model", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            textModel = new ShaderProgram(factory, "text_model", VertexFormats.POSITION_COLOR_TEXTURE_LIGHT);
            textEmission = new ShaderProgram(factory, "text_emission", VertexFormats.POSITION_COLOR_TEXTURE_LIGHT);
            textGlowCapture = new ShaderProgram(factory, "text_glow_capture", VertexFormats.POSITION_COLOR_TEXTURE_LIGHT);
            colorEffects = new ShaderProgram(factory, "color_effects", VertexFormats.POSITION_TEXTURE);
            glowCapture = new ShaderProgram(factory, "glow_capture", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            glowVisibility = new ShaderProgram(factory, "glow_visibility", VertexFormats.POSITION_TEXTURE);
            glowBlur = new ShaderProgram(factory, "glow_blur", VertexFormats.POSITION_TEXTURE);
            glowComposite = new ShaderProgram(factory, "glow_composite", VertexFormats.POSITION_TEXTURE);
            surfaceEmission = new ShaderProgram(factory, "surface_emission", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            surfaceDarkening = new ShaderProgram(factory, "surface_darkening", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            multiLink = new ShaderProgram(factory, "multilink", VertexFormats.POSITION_TEXTURE_COLOR);
            subtitles = new ShaderProgram(factory, "subtitles", VertexFormats.POSITION_TEXTURE_COLOR);
            imageOverlay = new ShaderProgram(factory, "image_overlay", VertexFormats.POSITION_TEXTURE_COLOR);
            flatImage = new ShaderProgram(factory, "flat_image", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            fadedImage = new ShaderProgram(factory, "faded_image", VertexFormats.POSITION_TEXTURE_COLOR);
            fadedParticle = new ShaderProgram(factory, "faded_particle", VertexFormats.POSITION_TEXTURE_COLOR_LIGHT);
            outlineMask = new ShaderProgram(factory, "outline_mask", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            outlineGeometry = new ShaderProgram(factory, "outline_geometry", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            outlineGeometryCapture = new ShaderProgram(factory, "outline_geometry_capture", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            outlineTiles = new ShaderProgram(factory, "outline_tiles", VertexFormats.POSITION_TEXTURE);
            outlineSeed = new ShaderProgram(factory, "outline_seed", VertexFormats.POSITION_TEXTURE);
            outlineFlood = new ShaderProgram(factory, "outline_flood", VertexFormats.POSITION_TEXTURE);
            outlineRange = new ShaderProgram(factory, "outline_range", VertexFormats.POSITION_TEXTURE);
            outlineHorizontal = new ShaderProgram(factory, "outline_horizontal", VertexFormats.POSITION_TEXTURE);
            outlineComposite = new ShaderProgram(factory, "outline_composite", VertexFormats.POSITION_TEXTURE);
            softArmorGlint = new ShaderProgram(factory, "soft_armor_glint", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            enchantGlint = new ShaderProgram(factory, "enchant_glint", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            povHandDepth = new ShaderProgram(factory, "pov_hand_depth", VertexFormats.POSITION_TEXTURE);
            uiSharpBilinear = new ShaderProgram(factory, "ui_sharp_bilinear", VertexFormats.POSITION_TEXTURE_COLOR);
            uiTextSharp = new ShaderProgram(factory, "ui_text_sharp", VertexFormats.POSITION_COLOR_TEXTURE_LIGHT);
            textSoft = new ShaderProgram(factory, "text_soft", VertexFormats.POSITION_COLOR_TEXTURE_LIGHT);

            pickerPreview = new ShaderProgram(factory, "picker_preview", VertexFormats.POSITION_TEXTURE_COLOR);
            pickerBillboard = new ShaderProgram(factory, "picker_billboard", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            pickerBillboardNoShading = new ShaderProgram(factory, "picker_billboard_no_shading", VertexFormats.POSITION_TEXTURE_LIGHT_COLOR);
            pickerParticles = new ShaderProgram(factory, "picker_particles", VertexFormats.POSITION_COLOR_TEXTURE_LIGHT);
            pickerModels = new ShaderProgram(factory, "picker_models", VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
            particleMask = new ShaderProgram(factory, "particle_mask", VertexFormats.POSITION_TEXTURE_COLOR_LIGHT);

            /* They are put in while a program loads (ShaderProgramHolesMixin). Without them all is drawn, only slower */
            if (!HoleScope.supports(model))
            {
                LoggerFactory.getLogger("BBS/Holes").warn("The programs were loaded without the holes of a dissolve: what dissolves is cut into its blocks, which is slower");
            }
        }
        catch (IOException e)
        {
            e.printStackTrace();
        }
    }

    /** The sizes the colour shader was compiled with: effects of the shader and masks per effect. */
    public static ColorLimits getColorLimits()
    {
        return ColorLimits.compiled();
    }

    public static ShaderProgram getModel()
    {
        return model;
    }

    /** The model shader for the text layers of vanilla, which have no normal or overlay. */
    public static ShaderProgram getTextModel()
    {
        return textModel;
    }

    /** The emission shader (glow and luminous redraws) for the text layers of vanilla. */
    public static ShaderProgram getTextEmission()
    {
        return textEmission;
    }

    /** The glow capture shader for the text layers of vanilla. */
    public static ShaderProgram getTextGlowCapture()
    {
        return textGlowCapture;
    }

    public static ShaderProgram getPovHandDepth()
    {
        return povHandDepth;
    }

    public static ShaderProgram getColorEffects()
    {
        return colorEffects;
    }

    public static ShaderProgram getGlowCapture()
    {
        return glowCapture;
    }

    public static ShaderProgram getGlowVisibility()
    {
        return glowVisibility;
    }

    public static ShaderProgram getGlowBlur()
    {
        return glowBlur;
    }

    public static ShaderProgram getGlowComposite()
    {
        return glowComposite;
    }

    public static ShaderProgram getSurfaceEmission(boolean darkening)
    {
        return darkening ? surfaceDarkening : surfaceEmission;
    }

    /** The enchantment glint of the Glint modifier on a model: masked by the texture of the model, with the glow in the dark and the form mapping. */
    public static ShaderProgram getEnchantGlint()
    {
        return enchantGlint;
    }

    /** The enchantment glint masked by the armor texture, for the armor of soft forms. */
    public static ShaderProgram getSoftArmorGlint()
    {
        return softArmorGlint;
    }

    /**
     * Shaders whose blend state is controlled dynamically by the caller via {@code RenderSystem}
     * (matching 1.21.1 behavior where {@code ShaderProgram#bind()} no longer applies {@code GlBlendState}).
     */
    public static boolean keepsCallerBlend(ShaderProgram program)
    {
        return program != null && (program == enchantGlint || program == softArmorGlint || program == particleMask);
    }

    /** The program of the outline that writes the radiance of a halo, as the capture of a glow does (no blending of its own). */
    public static ShaderProgram getOutlineGeometryCapture()
    {
        return outlineGeometryCapture;
    }

    public static ShaderProgram getOutlineGeometry()
    {
        return outlineGeometry;
    }

    public static ShaderProgram getOutlineMask()
    {
        return outlineMask;
    }

    public static ShaderProgram getOutlineTiles()
    {
        return outlineTiles;
    }

    public static ShaderProgram getOutlineSeed()
    {
        return outlineSeed;
    }

    public static ShaderProgram getOutlineFlood()
    {
        return outlineFlood;
    }

    public static ShaderProgram getOutlineRange()
    {
        return outlineRange;
    }

    public static ShaderProgram getOutlineHorizontal()
    {
        return outlineHorizontal;
    }

    public static ShaderProgram getOutlineComposite()
    {
        return outlineComposite;
    }

    public static ShaderProgram getMultilinkProgram()
    {
        return multiLink;
    }

    public static ShaderProgram getSubtitlesProgram()
    {
        return subtitles;
    }

    /** An image with no light, as {@code position_tex_color} of the game, that can have the holes of a dissolve. */
    public static ShaderProgram getFlatImage()
    {
        return flatImage;
    }

    /** {@code position_tex_color} of the game, that is seen until its opacity is 0. */
    public static ShaderProgram getFadedImage()
    {
        return fadedImage;
    }

    /** {@code particle} of the game, that is seen until its opacity is 0. */
    public static ShaderProgram getFadedParticle()
    {
        return fadedParticle;
    }

    public static ShaderProgram getImageOverlayProgram()
    {
        return imageOverlay;
    }

    public static ShaderProgram getPickerPreviewProgram()
    {
        return pickerPreview;
    }

    public static ShaderProgram getPickerBillboardProgram()
    {
        return pickerBillboard;
    }

    public static ShaderProgram getPickerBillboardNoShadingProgram()
    {
        return pickerBillboardNoShading;
    }

    /** The program a particle form draws with when its colour masks are read inside each particle; {@code null} if it did not compile. */
    public static ShaderProgram getParticleMaskProgram()
    {
        return particleMask;
    }

    public static ShaderProgram getPickerParticlesProgram()
    {
        return pickerParticles;
    }

    public static ShaderProgram getPickerModelsProgram()
    {
        return pickerModels;
    }

    /** Sharp-bilinear UI shader for icons/textures at fractional GUI scales. */
    public static ShaderProgram getUiSharpBilinear()
    {
        return uiSharpBilinear;
    }

    /** The text of the game, that also draws the faintest pixels of a soft edge. */
    public static ShaderProgram getTextSoft()
    {
        return textSoft;
    }

    /** Sharp-bilinear text shader for vanilla bitmap glyphs at fractional GUI scales. */
    public static ShaderProgram getUiTextSharp()
    {
        return uiTextSharp;
    }

    private static class ProxyResourceFactory implements ResourceFactory
    {
        private ResourceManager manager;

        public ProxyResourceFactory(ResourceManager manager)
        {
            this.manager = manager;
        }

        @Override
        public Optional<Resource> getResource(Identifier id)
        {
            if (id.getPath().contains("/core/"))
            {
                return this.manager.getResource(new Identifier(BBSMod.MOD_ID, id.getPath()));
            }

            /* The colour include is written with the limits the shader is compiled with */
            if (id.getPath().endsWith("/bbs_color_mask.glsl"))
            {
                Optional<Resource> include = this.manager.getResource(id);

                return include.map((resource) -> new Resource(resource.getPack(), () ->
                {
                    try (InputStream stream = resource.getInputStream())
                    {
                        return new ByteArrayInputStream(ColorLimits.compiled().patch(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8));
                    }
                }));
            }

            return this.manager.getResource(id);
        }
    }
}
