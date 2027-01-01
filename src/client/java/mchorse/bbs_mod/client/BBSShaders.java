package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.rendering.holes.HoleScope;
import mchorse.bbs_mod.modifiers.color.ColorLimits;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceProvider;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;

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
    private static ShaderInstance model;
    private static ShaderInstance textModel;
    private static ShaderInstance textEmission;
    private static ShaderInstance textGlowCapture;
    private static ShaderInstance colorEffects;
    private static ShaderInstance glowCapture;
    private static ShaderInstance glowVisibility;
    private static ShaderInstance glowBlur;
    private static ShaderInstance glowComposite;
    private static ShaderInstance surfaceEmission;
    private static ShaderInstance surfaceDarkening;
    private static ShaderInstance multiLink;
    private static ShaderInstance subtitles;
    private static ShaderInstance imageOverlay;
    private static ShaderInstance flatImage;
    private static ShaderInstance fadedImage;
    private static ShaderInstance fadedParticle;
    private static ShaderInstance outlineMask;
    private static ShaderInstance outlineGeometry;
    private static ShaderInstance outlineGeometryCapture;
    private static ShaderInstance outlineTiles;
    private static ShaderInstance outlineSeed;
    private static ShaderInstance outlineFlood;
    private static ShaderInstance outlineRange;
    private static ShaderInstance outlineHorizontal;
    private static ShaderInstance outlineComposite;
    private static ShaderInstance softArmorGlint;
    private static ShaderInstance enchantGlint;
    private static ShaderInstance particleMask;
    private static ShaderInstance povHandDepth;
    private static ShaderInstance uiSharpBilinear;
    private static ShaderInstance uiTextSharp;
    private static ShaderInstance textSoft;

    private static ShaderInstance pickerPreview;
    private static ShaderInstance pickerBillboard;
    private static ShaderInstance pickerBillboardNoShading;
    private static ShaderInstance pickerParticles;
    private static ShaderInstance pickerModels;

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
            ResourceProvider factory = new ProxyResourceFactory(Minecraft.getInstance().getResourceManager());

            model = new ShaderInstance(factory, "model", DefaultVertexFormat.NEW_ENTITY);
            textModel = new ShaderInstance(factory, "text_model", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
            textEmission = new ShaderInstance(factory, "text_emission", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
            textGlowCapture = new ShaderInstance(factory, "text_glow_capture", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
            colorEffects = new ShaderInstance(factory, "color_effects", DefaultVertexFormat.POSITION_TEX);
            glowCapture = new ShaderInstance(factory, "glow_capture", DefaultVertexFormat.NEW_ENTITY);
            glowVisibility = new ShaderInstance(factory, "glow_visibility", DefaultVertexFormat.POSITION_TEX);
            glowBlur = new ShaderInstance(factory, "glow_blur", DefaultVertexFormat.POSITION_TEX);
            glowComposite = new ShaderInstance(factory, "glow_composite", DefaultVertexFormat.POSITION_TEX);
            surfaceEmission = new ShaderInstance(factory, "surface_emission", DefaultVertexFormat.NEW_ENTITY);
            surfaceDarkening = new ShaderInstance(factory, "surface_darkening", DefaultVertexFormat.NEW_ENTITY);
            multiLink = new ShaderInstance(factory, "multilink", DefaultVertexFormat.POSITION_TEX_COLOR);
            subtitles = new ShaderInstance(factory, "subtitles", DefaultVertexFormat.POSITION_TEX_COLOR);
            imageOverlay = new ShaderInstance(factory, "image_overlay", DefaultVertexFormat.POSITION_TEX_COLOR);
            flatImage = new ShaderInstance(factory, "flat_image", DefaultVertexFormat.NEW_ENTITY);
            fadedImage = new ShaderInstance(factory, "faded_image", DefaultVertexFormat.POSITION_TEX_COLOR);
            fadedParticle = new ShaderInstance(factory, "faded_particle", DefaultVertexFormat.PARTICLE);
            outlineMask = new ShaderInstance(factory, "outline_mask", DefaultVertexFormat.NEW_ENTITY);
            outlineGeometry = new ShaderInstance(factory, "outline_geometry", DefaultVertexFormat.NEW_ENTITY);
            outlineGeometryCapture = new ShaderInstance(factory, "outline_geometry_capture", DefaultVertexFormat.NEW_ENTITY);
            outlineTiles = new ShaderInstance(factory, "outline_tiles", DefaultVertexFormat.POSITION_TEX);
            outlineSeed = new ShaderInstance(factory, "outline_seed", DefaultVertexFormat.POSITION_TEX);
            outlineFlood = new ShaderInstance(factory, "outline_flood", DefaultVertexFormat.POSITION_TEX);
            outlineRange = new ShaderInstance(factory, "outline_range", DefaultVertexFormat.POSITION_TEX);
            outlineHorizontal = new ShaderInstance(factory, "outline_horizontal", DefaultVertexFormat.POSITION_TEX);
            outlineComposite = new ShaderInstance(factory, "outline_composite", DefaultVertexFormat.POSITION_TEX);
            softArmorGlint = new ShaderInstance(factory, "soft_armor_glint", DefaultVertexFormat.NEW_ENTITY);
            enchantGlint = new ShaderInstance(factory, "enchant_glint", DefaultVertexFormat.NEW_ENTITY);
            povHandDepth = new ShaderInstance(factory, "pov_hand_depth", DefaultVertexFormat.POSITION_TEX);
            uiSharpBilinear = new ShaderInstance(factory, "ui_sharp_bilinear", DefaultVertexFormat.POSITION_TEX_COLOR);
            uiTextSharp = new ShaderInstance(factory, "ui_text_sharp", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
            textSoft = new ShaderInstance(factory, "text_soft", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);

            pickerPreview = new ShaderInstance(factory, "picker_preview", DefaultVertexFormat.POSITION_TEX_COLOR);
            pickerBillboard = new ShaderInstance(factory, "picker_billboard", DefaultVertexFormat.NEW_ENTITY);
            pickerBillboardNoShading = new ShaderInstance(factory, "picker_billboard_no_shading", DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR);
            pickerParticles = new ShaderInstance(factory, "picker_particles", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
            pickerModels = new ShaderInstance(factory, "picker_models", DefaultVertexFormat.NEW_ENTITY);
            particleMask = new ShaderInstance(factory, "particle_mask", DefaultVertexFormat.PARTICLE);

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

    public static ShaderInstance getModel()
    {
        return model;
    }

    /** The model shader for the text layers of vanilla, which have no normal or overlay. */
    public static ShaderInstance getTextModel()
    {
        return textModel;
    }

    /** The emission shader (glow and luminous redraws) for the text layers of vanilla. */
    public static ShaderInstance getTextEmission()
    {
        return textEmission;
    }

    /** The glow capture shader for the text layers of vanilla. */
    public static ShaderInstance getTextGlowCapture()
    {
        return textGlowCapture;
    }

    public static ShaderInstance getPovHandDepth()
    {
        return povHandDepth;
    }

    public static ShaderInstance getColorEffects()
    {
        return colorEffects;
    }

    public static ShaderInstance getGlowCapture()
    {
        return glowCapture;
    }

    public static ShaderInstance getGlowVisibility()
    {
        return glowVisibility;
    }

    public static ShaderInstance getGlowBlur()
    {
        return glowBlur;
    }

    public static ShaderInstance getGlowComposite()
    {
        return glowComposite;
    }

    public static ShaderInstance getSurfaceEmission(boolean darkening)
    {
        return darkening ? surfaceDarkening : surfaceEmission;
    }

    /** The enchantment glint of the Glint modifier on a model: masked by the texture of the model, with the glow in the dark and the form mapping. */
    public static ShaderInstance getEnchantGlint()
    {
        return enchantGlint;
    }

    /** The enchantment glint masked by the armor texture, for the armor of soft forms. */
    public static ShaderInstance getSoftArmorGlint()
    {
        return softArmorGlint;
    }

    /**
     * Shaders whose blend state is controlled dynamically by the caller via {@code RenderSystem}
     * (matching 1.21.1 behavior where {@code ShaderProgram#bind()} no longer applies {@code GlBlendState}).
     */
    public static boolean keepsCallerBlend(ShaderInstance program)
    {
        return program != null && (program == enchantGlint || program == softArmorGlint || program == particleMask);
    }

    /** The program of the outline that writes the radiance of a halo, as the capture of a glow does (no blending of its own). */
    public static ShaderInstance getOutlineGeometryCapture()
    {
        return outlineGeometryCapture;
    }

    public static ShaderInstance getOutlineGeometry()
    {
        return outlineGeometry;
    }

    public static ShaderInstance getOutlineMask()
    {
        return outlineMask;
    }

    public static ShaderInstance getOutlineTiles()
    {
        return outlineTiles;
    }

    public static ShaderInstance getOutlineSeed()
    {
        return outlineSeed;
    }

    public static ShaderInstance getOutlineFlood()
    {
        return outlineFlood;
    }

    public static ShaderInstance getOutlineRange()
    {
        return outlineRange;
    }

    public static ShaderInstance getOutlineHorizontal()
    {
        return outlineHorizontal;
    }

    public static ShaderInstance getOutlineComposite()
    {
        return outlineComposite;
    }

    public static ShaderInstance getMultilinkProgram()
    {
        return multiLink;
    }

    public static ShaderInstance getSubtitlesProgram()
    {
        return subtitles;
    }

    /** An image with no light, as {@code position_tex_color} of the game, that can have the holes of a dissolve. */
    public static ShaderInstance getFlatImage()
    {
        return flatImage;
    }

    /** {@code position_tex_color} of the game, that is seen until its opacity is 0. */
    public static ShaderInstance getFadedImage()
    {
        return fadedImage;
    }

    /** {@code particle} of the game, that is seen until its opacity is 0. */
    public static ShaderInstance getFadedParticle()
    {
        return fadedParticle;
    }

    public static ShaderInstance getImageOverlayProgram()
    {
        return imageOverlay;
    }

    public static ShaderInstance getPickerPreviewProgram()
    {
        return pickerPreview;
    }

    public static ShaderInstance getPickerBillboardProgram()
    {
        return pickerBillboard;
    }

    public static ShaderInstance getPickerBillboardNoShadingProgram()
    {
        return pickerBillboardNoShading;
    }

    /** The program a particle form draws with when its colour masks are read inside each particle; {@code null} if it did not compile. */
    public static ShaderInstance getParticleMaskProgram()
    {
        return particleMask;
    }

    public static ShaderInstance getPickerParticlesProgram()
    {
        return pickerParticles;
    }

    public static ShaderInstance getPickerModelsProgram()
    {
        return pickerModels;
    }

    /** Sharp-bilinear UI shader for icons/textures at fractional GUI scales. */
    public static ShaderInstance getUiSharpBilinear()
    {
        return uiSharpBilinear;
    }

    /** The text of the game, that also draws the faintest pixels of a soft edge. */
    public static ShaderInstance getTextSoft()
    {
        return textSoft;
    }

    /** Sharp-bilinear text shader for vanilla bitmap glyphs at fractional GUI scales. */
    public static ShaderInstance getUiTextSharp()
    {
        return uiTextSharp;
    }

    private static class ProxyResourceFactory implements ResourceProvider
    {
        private ResourceManager manager;

        public ProxyResourceFactory(ResourceManager manager)
        {
            this.manager = manager;
        }

        @Override
        public Optional<Resource> getResource(ResourceLocation id)
        {
            if (id.getPath().contains("/core/"))
            {
                return this.manager.getResource(new ResourceLocation(BBSMod.MOD_ID, id.getPath()));
            }

            /* The colour include is written with the limits the shader is compiled with */
            if (id.getPath().endsWith("/bbs_color_mask.glsl"))
            {
                Optional<Resource> include = this.manager.getResource(id);

                return include.map((resource) -> new Resource(resource.source(), () ->
                {
                    try (InputStream stream = resource.open())
                    {
                        return new ByteArrayInputStream(ColorLimits.compiled().patch(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8));
                    }
                }));
            }

            return this.manager.getResource(id);
        }
    }
}
