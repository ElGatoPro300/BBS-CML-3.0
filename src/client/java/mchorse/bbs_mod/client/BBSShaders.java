package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.rendering.holes.HoleScope;
import mchorse.bbs_mod.modifiers.color.ColorLimits;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Defines;
import net.minecraft.client.gl.ShaderLoader;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKey;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class BBSShaders
{
    public static final ShaderProgramKey SOFT_ARMOR_GLINT_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/soft_armor_glint"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, Defines.EMPTY);
    public static final ShaderProgramKey ENCHANT_GLINT_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/enchant_glint"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, Defines.EMPTY);
    public static final ShaderProgramKey MODEL_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/model"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, Defines.EMPTY);
    public static final ShaderProgramKey TEXT_MODEL_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/text_model"), VertexFormats.POSITION_COLOR_TEXTURE_LIGHT, Defines.EMPTY);
    public static final ShaderProgramKey TEXT_EMISSION_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/text_emission"), VertexFormats.POSITION_COLOR_TEXTURE_LIGHT, Defines.EMPTY);
    public static final ShaderProgramKey TEXT_GLOW_CAPTURE_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/text_glow_capture"), VertexFormats.POSITION_COLOR_TEXTURE_LIGHT, Defines.EMPTY);
    public static final ShaderProgramKey COLOR_EFFECTS_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/color_effects"), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);
    public static final ShaderProgramKey MULTILINK_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/multilink"), VertexFormats.POSITION_TEXTURE_COLOR, Defines.EMPTY);
    public static final ShaderProgramKey SUBTITLES_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/subtitles"), VertexFormats.POSITION_TEXTURE_COLOR, Defines.EMPTY);
    public static final ShaderProgramKey IMAGE_OVERLAY_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/image_overlay"), VertexFormats.POSITION_TEXTURE_COLOR, Defines.EMPTY);
    public static final ShaderProgramKey FLAT_IMAGE_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/flat_image"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, Defines.EMPTY);
    public static final ShaderProgramKey FADED_IMAGE_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/faded_image"), VertexFormats.POSITION_TEXTURE_COLOR, Defines.EMPTY);
    public static final ShaderProgramKey FADED_PARTICLE_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/faded_particle"), VertexFormats.POSITION_TEXTURE_COLOR_LIGHT, Defines.EMPTY);
    public static final ShaderProgramKey OUTLINE_MASK_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/outline_mask"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, Defines.EMPTY);
    public static final ShaderProgramKey OUTLINE_GEOMETRY_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/outline_geometry"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, Defines.EMPTY);
    public static final ShaderProgramKey OUTLINE_GEOMETRY_CAPTURE_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/outline_geometry_capture"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, Defines.EMPTY);
    public static final ShaderProgramKey OUTLINE_TILES_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/outline_tiles"), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);
    public static final ShaderProgramKey OUTLINE_SEED_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/outline_seed"), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);
    public static final ShaderProgramKey OUTLINE_FLOOD_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/outline_flood"), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);
    public static final ShaderProgramKey OUTLINE_RANGE_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/outline_range"), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);
    public static final ShaderProgramKey OUTLINE_HORIZONTAL_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/outline_horizontal"), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);
    public static final ShaderProgramKey OUTLINE_COMPOSITE_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/outline_composite"), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);

    public static final ShaderProgramKey PICKER_PREVIEW_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/picker_preview"), VertexFormats.POSITION_TEXTURE_COLOR, Defines.EMPTY);
    public static final ShaderProgramKey PICKER_BILLBOARD_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/picker_billboard"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, Defines.EMPTY);
    public static final ShaderProgramKey PICKER_BILLBOARD_NO_SHADING_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/picker_billboard_no_shading"), VertexFormats.POSITION_TEXTURE_LIGHT_COLOR, Defines.EMPTY);
    public static final ShaderProgramKey PICKER_PARTICLES_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/picker_particles"), VertexFormats.POSITION_COLOR_TEXTURE_LIGHT, Defines.EMPTY);
    public static final ShaderProgramKey PICKER_MODELS_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/picker_models"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, Defines.EMPTY);
    public static final ShaderProgramKey PARTICLE_MASK_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/particle_mask"), VertexFormats.POSITION_TEXTURE_COLOR_LIGHT, Defines.EMPTY);

    public static final ShaderProgramKey GLOW_CAPTURE_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/glow_capture"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, Defines.EMPTY);
    public static final ShaderProgramKey GLOW_VISIBILITY_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/glow_visibility"), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);
    public static final ShaderProgramKey GLOW_BLUR_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/glow_blur"), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);
    public static final ShaderProgramKey GLOW_COMPOSITE_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/glow_composite"), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);
    public static final ShaderProgramKey SURFACE_EMISSION_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/surface_emission"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, Defines.EMPTY);
    public static final ShaderProgramKey SURFACE_DARKENING_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/surface_darkening"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, Defines.EMPTY);
    public static final ShaderProgramKey POV_HAND_DEPTH_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/pov_hand_depth"), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);
    public static final ShaderProgramKey UI_SHARP_BILINEAR_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/ui_sharp_bilinear"), VertexFormats.POSITION_TEXTURE_COLOR, Defines.EMPTY);
    public static final ShaderProgramKey UI_TEXT_SHARP_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/ui_text_sharp"), VertexFormats.POSITION_COLOR_TEXTURE_LIGHT, Defines.EMPTY);
    public static final ShaderProgramKey TEXT_SOFT_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/text_soft"), VertexFormats.POSITION_COLOR_TEXTURE_LIGHT, Defines.EMPTY);

    private static final List<Runnable> LOADERS = new ArrayList<>();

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
        ColorLimits limits = ColorLimits.of(requested, GL11.glGetInteger(GL20.GL_MAX_FRAGMENT_UNIFORM_COMPONENTS));

        ColorLimits.compile(limits);

        Defines colorDefines = Defines.builder()
            .define("BBS_FX_DEF", String.valueOf(limits.shaderEffects()))
            .define("BBS_FX_MASKS_DEF", String.valueOf(limits.masksPerEffect()))
            .build();
        ShaderLoader loader = MinecraftClient.getInstance().getShaderLoader();

        softArmorGlint = loader.getOrCreateProgram(SOFT_ARMOR_GLINT_KEY);
        enchantGlint = loader.getOrCreateProgram(ENCHANT_GLINT_KEY);
        povHandDepth = loader.getOrCreateProgram(POV_HAND_DEPTH_KEY);
        uiSharpBilinear = loader.getOrCreateProgram(UI_SHARP_BILINEAR_KEY);
        uiTextSharp = loader.getOrCreateProgram(UI_TEXT_SHARP_KEY);
        textSoft = loader.getOrCreateProgram(TEXT_SOFT_KEY);
        model = loadColorProgram(loader, MODEL_KEY, colorDefines);
        textModel = loadColorProgram(loader, TEXT_MODEL_KEY, colorDefines);
        textEmission = loadColorProgram(loader, TEXT_EMISSION_KEY, colorDefines);
        textGlowCapture = loadColorProgram(loader, TEXT_GLOW_CAPTURE_KEY, colorDefines);
        colorEffects = loader.getOrCreateProgram(COLOR_EFFECTS_KEY);
        glowCapture = loadColorProgram(loader, GLOW_CAPTURE_KEY, colorDefines);
        glowVisibility = loader.getOrCreateProgram(GLOW_VISIBILITY_KEY);
        glowBlur = loader.getOrCreateProgram(GLOW_BLUR_KEY);
        glowComposite = loader.getOrCreateProgram(GLOW_COMPOSITE_KEY);
        surfaceEmission = loadColorProgram(loader, SURFACE_EMISSION_KEY, colorDefines);
        surfaceDarkening = loadColorProgram(loader, SURFACE_DARKENING_KEY, colorDefines);
        multiLink = loader.getOrCreateProgram(MULTILINK_KEY);
        subtitles = loader.getOrCreateProgram(SUBTITLES_KEY);
        imageOverlay = loader.getOrCreateProgram(IMAGE_OVERLAY_KEY);
        flatImage = loader.getOrCreateProgram(FLAT_IMAGE_KEY);
        fadedImage = loader.getOrCreateProgram(FADED_IMAGE_KEY);
        fadedParticle = loader.getOrCreateProgram(FADED_PARTICLE_KEY);
        outlineMask = loader.getOrCreateProgram(OUTLINE_MASK_KEY);
        outlineGeometry = loadColorProgram(loader, OUTLINE_GEOMETRY_KEY, colorDefines);
        outlineGeometryCapture = loadColorProgram(loader, OUTLINE_GEOMETRY_CAPTURE_KEY, colorDefines);
        outlineTiles = loader.getOrCreateProgram(OUTLINE_TILES_KEY);
        outlineSeed = loader.getOrCreateProgram(OUTLINE_SEED_KEY);
        outlineFlood = loader.getOrCreateProgram(OUTLINE_FLOOD_KEY);
        outlineRange = loader.getOrCreateProgram(OUTLINE_RANGE_KEY);
        outlineHorizontal = loader.getOrCreateProgram(OUTLINE_HORIZONTAL_KEY);
        outlineComposite = loader.getOrCreateProgram(OUTLINE_COMPOSITE_KEY);

        pickerPreview = loader.getOrCreateProgram(PICKER_PREVIEW_KEY);
        pickerBillboard = loader.getOrCreateProgram(PICKER_BILLBOARD_KEY);
        pickerBillboardNoShading = loader.getOrCreateProgram(PICKER_BILLBOARD_NO_SHADING_KEY);
        pickerParticles = loader.getOrCreateProgram(PICKER_PARTICLES_KEY);
        pickerModels = loader.getOrCreateProgram(PICKER_MODELS_KEY);
        particleMask = loadColorProgram(loader, PARTICLE_MASK_KEY, colorDefines);


        /* They are put in while a program loads (ShaderLoaderHolesMixin). Without them all is drawn, only slower */
        if (!HoleScope.supports(model))
        {
            LoggerFactory.getLogger("BBS/Holes").warn("The programs were loaded without the holes of a dissolve: what dissolves is cut into its blocks, which is slower");
        }

        for (Runnable runnable : LOADERS)
        {
            runnable.run();
        }
    }

    private static ShaderProgram loadColorProgram(ShaderLoader loader, ShaderProgramKey baseKey, Defines defines)
    {
        return loader.getOrCreateProgram(withDefines(baseKey, defines));
    }

    private static ShaderProgramKey withDefines(ShaderProgramKey baseKey, Defines defines)
    {
        VertexFormat format = baseKey.vertexFormat();

        return new ShaderProgramKey(baseKey.configId(), format, defines);
    }

    public static void registerLoader(Runnable runnable)
    {
        LOADERS.add(runnable);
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

    /** Resolves a vanilla {@link ShaderProgramKey} through the 1.21.4 {@link ShaderLoader}. */
    public static ShaderProgram program(ShaderProgramKey key)
    {
        return MinecraftClient.getInstance().getShaderLoader().getOrCreateProgram(key);
    }

    /** Supplier wrapper around a vanilla {@link ShaderProgramKey} for passes accepting {@code Supplier<ShaderProgram>}. */
    public static Supplier<ShaderProgram> vanilla(ShaderProgramKey key)
    {
        return () -> program(key);
    }

    /** Whether {@code shader} uses {@link VertexFormats#POSITION_TEXTURE} (vanilla glint programs). */
    public static boolean isPositionTextureProgram(ShaderProgram shader)
    {
        if (shader == null)
        {
            return false;
        }

        ShaderLoader loader = MinecraftClient.getInstance().getShaderLoader();

        /* Iris aliases glint and entity keys to one entity-format program in the shadow pass. */
        boolean glint = !BBSRendering.isIrisShadowPass()
            && (shader == loader.getOrCreateProgram(ShaderProgramKeys.RENDERTYPE_GLINT)
                || shader == loader.getOrCreateProgram(ShaderProgramKeys.RENDERTYPE_ARMOR_ENTITY_GLINT)
                || shader == loader.getOrCreateProgram(ShaderProgramKeys.RENDERTYPE_GLINT_TRANSLUCENT));

        return glint || shader == loader.getOrCreateProgram(ShaderProgramKeys.POSITION_TEX);
    }

    /** Infers the vertex format of a program in 1.21.4 where {@link ShaderProgram} no longer exposes {@code getFormat()}. */
    public static VertexFormat formatOf(ShaderProgram shader)
    {
        if (shader != null && shader == getPickerBillboardNoShadingProgram())
        {
            return VertexFormats.POSITION_TEXTURE_LIGHT_COLOR;
        }

        if (isPositionTextureProgram(shader))
        {
            return VertexFormats.POSITION_TEXTURE;
        }

        if (shader != null && shader == getFadedParticle())
        {
            return VertexFormats.POSITION_TEXTURE_COLOR_LIGHT;
        }

        if (shader != null && shader == getFadedImage() || shader == program(ShaderProgramKeys.POSITION_TEX_COLOR))
        {
            return VertexFormats.POSITION_TEXTURE_COLOR;
        }

        return VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL;
    }
}
