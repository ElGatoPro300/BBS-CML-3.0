package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.rendering.holes.HoleScope;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.platform.ProgramLoader;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import org.slf4j.LoggerFactory;

import java.io.IOException;

public class BBSPrograms
{
    private static final ProgramLoader loader = new ProgramLoader();

    private static GpuProgram model;
    private static GpuProgram textModel;
    private static GpuProgram textEmission;
    private static GpuProgram textGlowCapture;
    private static GpuProgram colorEffects;
    private static GpuProgram glowCapture;
    private static GpuProgram glowVisibility;
    private static GpuProgram glowBlur;
    private static GpuProgram glowComposite;
    private static GpuProgram surfaceEmission;
    private static GpuProgram surfaceDarkening;
    private static GpuProgram multiLink;
    private static GpuProgram subtitles;
    private static GpuProgram imageOverlay;
    private static GpuProgram flatImage;
    private static GpuProgram fadedImage;
    private static GpuProgram fadedParticle;
    private static GpuProgram outlineMask;
    private static GpuProgram outlineGeometry;
    private static GpuProgram outlineGeometryCapture;
    private static GpuProgram outlineTiles;
    private static GpuProgram outlineSeed;
    private static GpuProgram outlineFlood;
    private static GpuProgram outlineRange;
    private static GpuProgram outlineHorizontal;
    private static GpuProgram outlineComposite;
    private static GpuProgram softArmorGlint;
    private static GpuProgram enchantGlint;
    private static GpuProgram particleMask;
    private static GpuProgram povHandDepth;
    private static GpuProgram uiSharpBilinear;
    private static GpuProgram uiTextSharp;
    private static GpuProgram textSoft;

    private static GpuProgram pickerPreview;
    private static GpuProgram pickerBillboard;
    private static GpuProgram pickerBillboardNoShading;
    private static GpuProgram pickerParticles;
    private static GpuProgram pickerModels;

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

        loader.close();

        try
        {
            model = loader.loadColor("model", DefaultVertexFormat.NEW_ENTITY);
            textModel = loader.loadColor("text_model", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
            textEmission = loader.loadColor("text_emission", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
            textGlowCapture = loader.loadColor("text_glow_capture", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
            colorEffects = loader.load("color_effects", DefaultVertexFormat.POSITION_TEX);
            glowCapture = loader.loadColor("glow_capture", DefaultVertexFormat.NEW_ENTITY);
            glowVisibility = loader.load("glow_visibility", DefaultVertexFormat.POSITION_TEX);
            glowBlur = loader.load("glow_blur", DefaultVertexFormat.POSITION_TEX);
            glowComposite = loader.load("glow_composite", DefaultVertexFormat.POSITION_TEX);
            surfaceEmission = loader.loadColor("surface_emission", DefaultVertexFormat.NEW_ENTITY);
            surfaceDarkening = loader.loadColor("surface_darkening", DefaultVertexFormat.NEW_ENTITY);
            multiLink = loader.load("multilink", DefaultVertexFormat.POSITION_TEX_COLOR);
            subtitles = loader.load("subtitles", DefaultVertexFormat.POSITION_TEX_COLOR);
            imageOverlay = loader.load("image_overlay", DefaultVertexFormat.POSITION_TEX_COLOR);
            flatImage = loader.load("flat_image", DefaultVertexFormat.NEW_ENTITY);
            fadedImage = loader.load("faded_image", DefaultVertexFormat.POSITION_TEX_COLOR);
            fadedParticle = loader.load("faded_particle", DefaultVertexFormat.PARTICLE);
            outlineMask = loader.load("outline_mask", DefaultVertexFormat.NEW_ENTITY);
            outlineGeometry = loader.loadColor("outline_geometry", DefaultVertexFormat.NEW_ENTITY);
            outlineGeometryCapture = loader.loadColor("outline_geometry_capture", DefaultVertexFormat.NEW_ENTITY);
            outlineTiles = loader.load("outline_tiles", DefaultVertexFormat.POSITION_TEX);
            outlineSeed = loader.load("outline_seed", DefaultVertexFormat.POSITION_TEX);
            outlineFlood = loader.load("outline_flood", DefaultVertexFormat.POSITION_TEX);
            outlineRange = loader.load("outline_range", DefaultVertexFormat.POSITION_TEX);
            outlineHorizontal = loader.load("outline_horizontal", DefaultVertexFormat.POSITION_TEX);
            outlineComposite = loader.load("outline_composite", DefaultVertexFormat.POSITION_TEX);
            softArmorGlint = loader.load("soft_armor_glint", DefaultVertexFormat.NEW_ENTITY);
            enchantGlint = loader.load("enchant_glint", DefaultVertexFormat.NEW_ENTITY);
            povHandDepth = loader.load("pov_hand_depth", DefaultVertexFormat.POSITION_TEX);
            uiSharpBilinear = loader.load("ui_sharp_bilinear", DefaultVertexFormat.POSITION_TEX_COLOR);
            uiTextSharp = loader.load("ui_text_sharp", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
            textSoft = loader.load("text_soft", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);

            pickerPreview = loader.load("picker_preview", DefaultVertexFormat.POSITION_TEX_COLOR);
            pickerBillboard = loader.load("picker_billboard", DefaultVertexFormat.NEW_ENTITY);
            pickerBillboardNoShading = loader.load("picker_billboard_no_shading", DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR);
            pickerParticles = loader.load("picker_particles", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
            pickerModels = loader.load("picker_models", DefaultVertexFormat.NEW_ENTITY);
            particleMask = loader.loadColor("particle_mask", DefaultVertexFormat.PARTICLE);

            /* They are put in while a program loads (ShaderProgramHolesMixin, ShaderLoaderHolesMixin). Without them all is drawn, only slower */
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

    public static GpuProgram getModel()
    {
        return model;
    }

    /** The model shader for the text layers of vanilla, which have no normal or overlay. */
    public static GpuProgram getTextModel()
    {
        return textModel;
    }

    /** The emission shader (glow and luminous redraws) for the text layers of vanilla. */
    public static GpuProgram getTextEmission()
    {
        return textEmission;
    }

    /** The glow capture shader for the text layers of vanilla. */
    public static GpuProgram getTextGlowCapture()
    {
        return textGlowCapture;
    }

    public static GpuProgram getPovHandDepth()
    {
        return povHandDepth;
    }

    public static GpuProgram getColorEffects()
    {
        return colorEffects;
    }

    public static GpuProgram getGlowCapture()
    {
        return glowCapture;
    }

    public static GpuProgram getGlowVisibility()
    {
        return glowVisibility;
    }

    public static GpuProgram getGlowBlur()
    {
        return glowBlur;
    }

    public static GpuProgram getGlowComposite()
    {
        return glowComposite;
    }

    public static GpuProgram getSurfaceEmission(boolean darkening)
    {
        return darkening ? surfaceDarkening : surfaceEmission;
    }

    /** The enchantment glint of the Glint modifier on a model: masked by the texture of the model, with the glow in the dark and the form mapping. */
    public static GpuProgram getEnchantGlint()
    {
        return enchantGlint;
    }

    /** The enchantment glint masked by the armor texture, for the armor of soft forms. */
    public static GpuProgram getSoftArmorGlint()
    {
        return softArmorGlint;
    }

    /** The program of the outline that writes the radiance of a halo, as the capture of a glow does (no blending of its own). */
    public static GpuProgram getOutlineGeometryCapture()
    {
        return outlineGeometryCapture;
    }

    public static GpuProgram getOutlineGeometry()
    {
        return outlineGeometry;
    }

    public static GpuProgram getOutlineMask()
    {
        return outlineMask;
    }

    public static GpuProgram getOutlineTiles()
    {
        return outlineTiles;
    }

    public static GpuProgram getOutlineSeed()
    {
        return outlineSeed;
    }

    public static GpuProgram getOutlineFlood()
    {
        return outlineFlood;
    }

    public static GpuProgram getOutlineRange()
    {
        return outlineRange;
    }

    public static GpuProgram getOutlineHorizontal()
    {
        return outlineHorizontal;
    }

    public static GpuProgram getOutlineComposite()
    {
        return outlineComposite;
    }

    public static GpuProgram getMultilinkProgram()
    {
        return multiLink;
    }

    public static GpuProgram getSubtitlesProgram()
    {
        return subtitles;
    }

    /** An image with no light, as {@code position_tex_color} of the game, that can have the holes of a dissolve. */
    public static GpuProgram getFlatImage()
    {
        return flatImage;
    }

    /** {@code position_tex_color} of the game, that is seen until its opacity is 0. */
    public static GpuProgram getFadedImage()
    {
        return fadedImage;
    }

    /** {@code particle} of the game, that is seen until its opacity is 0. */
    public static GpuProgram getFadedParticle()
    {
        return fadedParticle;
    }

    public static GpuProgram getImageOverlayProgram()
    {
        return imageOverlay;
    }

    public static GpuProgram getPickerPreviewProgram()
    {
        return pickerPreview;
    }

    public static GpuProgram getPickerBillboardProgram()
    {
        return pickerBillboard;
    }

    public static GpuProgram getPickerBillboardNoShadingProgram()
    {
        return pickerBillboardNoShading;
    }

    /** The program a particle form draws with when its colour masks are read inside each particle; {@code null} if it did not compile. */
    public static GpuProgram getParticleMaskProgram()
    {
        return particleMask;
    }

    public static GpuProgram getPickerParticlesProgram()
    {
        return pickerParticles;
    }

    public static GpuProgram getPickerModelsProgram()
    {
        return pickerModels;
    }

    /** Sharp-bilinear UI shader for icons/textures at fractional GUI scales. */
    public static GpuProgram getUiSharpBilinear()
    {
        return uiSharpBilinear;
    }

    /** The text of the game, that also draws the faintest pixels of a soft edge. */
    public static GpuProgram getTextSoft()
    {
        return textSoft;
    }

    /** Sharp-bilinear text shader for vanilla bitmap glyphs at fractional GUI scales. */
    public static GpuProgram getUiTextSharp()
    {
        return uiTextSharp;
    }
}
