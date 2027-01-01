package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.rendering.holes.HoleScope;
import mchorse.bbs_mod.modifiers.color.ColorLimits;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.CoreShaders;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.ShaderProgram;
import net.minecraft.resources.ResourceLocation;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class BBSShaders
{
    public static final ShaderProgram SOFT_ARMOR_GLINT_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/soft_armor_glint"), DefaultVertexFormat.NEW_ENTITY, ShaderDefines.EMPTY);
    public static final ShaderProgram ENCHANT_GLINT_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/enchant_glint"), DefaultVertexFormat.NEW_ENTITY, ShaderDefines.EMPTY);
    public static final ShaderProgram MODEL_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"), DefaultVertexFormat.NEW_ENTITY, ShaderDefines.EMPTY);
    public static final ShaderProgram TEXT_MODEL_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_model"), DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, ShaderDefines.EMPTY);
    public static final ShaderProgram TEXT_EMISSION_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_emission"), DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, ShaderDefines.EMPTY);
    public static final ShaderProgram TEXT_GLOW_CAPTURE_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_glow_capture"), DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, ShaderDefines.EMPTY);
    public static final ShaderProgram COLOR_EFFECTS_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/color_effects"), DefaultVertexFormat.POSITION_TEX, ShaderDefines.EMPTY);
    public static final ShaderProgram MULTILINK_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/multilink"), DefaultVertexFormat.POSITION_TEX_COLOR, ShaderDefines.EMPTY);
    public static final ShaderProgram SUBTITLES_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/subtitles"), DefaultVertexFormat.POSITION_TEX_COLOR, ShaderDefines.EMPTY);
    public static final ShaderProgram IMAGE_OVERLAY_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/image_overlay"), DefaultVertexFormat.POSITION_TEX_COLOR, ShaderDefines.EMPTY);
    public static final ShaderProgram FLAT_IMAGE_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/flat_image"), DefaultVertexFormat.NEW_ENTITY, ShaderDefines.EMPTY);
    public static final ShaderProgram FADED_IMAGE_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/faded_image"), DefaultVertexFormat.POSITION_TEX_COLOR, ShaderDefines.EMPTY);
    public static final ShaderProgram FADED_PARTICLE_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/faded_particle"), DefaultVertexFormat.PARTICLE, ShaderDefines.EMPTY);
    public static final ShaderProgram OUTLINE_MASK_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_mask"), DefaultVertexFormat.NEW_ENTITY, ShaderDefines.EMPTY);
    public static final ShaderProgram OUTLINE_GEOMETRY_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_geometry"), DefaultVertexFormat.NEW_ENTITY, ShaderDefines.EMPTY);
    public static final ShaderProgram OUTLINE_GEOMETRY_CAPTURE_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_geometry_capture"), DefaultVertexFormat.NEW_ENTITY, ShaderDefines.EMPTY);
    public static final ShaderProgram OUTLINE_TILES_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_tiles"), DefaultVertexFormat.POSITION_TEX, ShaderDefines.EMPTY);
    public static final ShaderProgram OUTLINE_SEED_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_seed"), DefaultVertexFormat.POSITION_TEX, ShaderDefines.EMPTY);
    public static final ShaderProgram OUTLINE_FLOOD_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_flood"), DefaultVertexFormat.POSITION_TEX, ShaderDefines.EMPTY);
    public static final ShaderProgram OUTLINE_RANGE_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_range"), DefaultVertexFormat.POSITION_TEX, ShaderDefines.EMPTY);
    public static final ShaderProgram OUTLINE_HORIZONTAL_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_horizontal"), DefaultVertexFormat.POSITION_TEX, ShaderDefines.EMPTY);
    public static final ShaderProgram OUTLINE_COMPOSITE_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_composite"), DefaultVertexFormat.POSITION_TEX, ShaderDefines.EMPTY);

    public static final ShaderProgram PICKER_PREVIEW_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_preview"), DefaultVertexFormat.POSITION_TEX_COLOR, ShaderDefines.EMPTY);
    public static final ShaderProgram PICKER_BILLBOARD_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard"), DefaultVertexFormat.NEW_ENTITY, ShaderDefines.EMPTY);
    public static final ShaderProgram PICKER_BILLBOARD_NO_SHADING_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard_no_shading"), DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR, ShaderDefines.EMPTY);
    public static final ShaderProgram PICKER_PARTICLES_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_particles"), DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, ShaderDefines.EMPTY);
    public static final ShaderProgram PICKER_MODELS_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_models"), DefaultVertexFormat.NEW_ENTITY, ShaderDefines.EMPTY);
    public static final ShaderProgram PARTICLE_MASK_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/particle_mask"), DefaultVertexFormat.PARTICLE, ShaderDefines.EMPTY);

    public static final ShaderProgram GLOW_CAPTURE_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_capture"), DefaultVertexFormat.NEW_ENTITY, ShaderDefines.EMPTY);
    public static final ShaderProgram GLOW_VISIBILITY_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_visibility"), DefaultVertexFormat.POSITION_TEX, ShaderDefines.EMPTY);
    public static final ShaderProgram GLOW_BLUR_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_blur"), DefaultVertexFormat.POSITION_TEX, ShaderDefines.EMPTY);
    public static final ShaderProgram GLOW_COMPOSITE_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_composite"), DefaultVertexFormat.POSITION_TEX, ShaderDefines.EMPTY);
    public static final ShaderProgram SURFACE_EMISSION_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"), DefaultVertexFormat.NEW_ENTITY, ShaderDefines.EMPTY);
    public static final ShaderProgram SURFACE_DARKENING_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_darkening"), DefaultVertexFormat.NEW_ENTITY, ShaderDefines.EMPTY);
    public static final ShaderProgram POV_HAND_DEPTH_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/pov_hand_depth"), DefaultVertexFormat.POSITION_TEX, ShaderDefines.EMPTY);
    public static final ShaderProgram UI_SHARP_BILINEAR_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/ui_sharp_bilinear"), DefaultVertexFormat.POSITION_TEX_COLOR, ShaderDefines.EMPTY);
    public static final ShaderProgram UI_TEXT_SHARP_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/ui_text_sharp"), DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, ShaderDefines.EMPTY);
    public static final ShaderProgram TEXT_SOFT_KEY = new ShaderProgram(ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_soft"), DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, ShaderDefines.EMPTY);

    private static final List<Runnable> LOADERS = new ArrayList<>();

    private static CompiledShaderProgram model;
    private static CompiledShaderProgram textModel;
    private static CompiledShaderProgram textEmission;
    private static CompiledShaderProgram textGlowCapture;
    private static CompiledShaderProgram colorEffects;
    private static CompiledShaderProgram glowCapture;
    private static CompiledShaderProgram glowVisibility;
    private static CompiledShaderProgram glowBlur;
    private static CompiledShaderProgram glowComposite;
    private static CompiledShaderProgram surfaceEmission;
    private static CompiledShaderProgram surfaceDarkening;
    private static CompiledShaderProgram multiLink;
    private static CompiledShaderProgram subtitles;
    private static CompiledShaderProgram imageOverlay;
    private static CompiledShaderProgram flatImage;
    private static CompiledShaderProgram fadedImage;
    private static CompiledShaderProgram fadedParticle;
    private static CompiledShaderProgram outlineMask;
    private static CompiledShaderProgram outlineGeometry;
    private static CompiledShaderProgram outlineGeometryCapture;
    private static CompiledShaderProgram outlineTiles;
    private static CompiledShaderProgram outlineSeed;
    private static CompiledShaderProgram outlineFlood;
    private static CompiledShaderProgram outlineRange;
    private static CompiledShaderProgram outlineHorizontal;
    private static CompiledShaderProgram outlineComposite;
    private static CompiledShaderProgram softArmorGlint;
    private static CompiledShaderProgram enchantGlint;
    private static CompiledShaderProgram particleMask;
    private static CompiledShaderProgram povHandDepth;
    private static CompiledShaderProgram uiSharpBilinear;
    private static CompiledShaderProgram uiTextSharp;
    private static CompiledShaderProgram textSoft;

    private static CompiledShaderProgram pickerPreview;
    private static CompiledShaderProgram pickerBillboard;
    private static CompiledShaderProgram pickerBillboardNoShading;
    private static CompiledShaderProgram pickerParticles;
    private static CompiledShaderProgram pickerModels;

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

        ShaderDefines colorDefines = ShaderDefines.builder()
            .define("BBS_FX_DEF", String.valueOf(limits.shaderEffects()))
            .define("BBS_FX_MASKS_DEF", String.valueOf(limits.masksPerEffect()))
            .build();
        ShaderManager loader = Minecraft.getInstance().getShaderManager();

        softArmorGlint = loader.getProgram(SOFT_ARMOR_GLINT_KEY);
        enchantGlint = loader.getProgram(ENCHANT_GLINT_KEY);
        povHandDepth = loader.getProgram(POV_HAND_DEPTH_KEY);
        uiSharpBilinear = loader.getProgram(UI_SHARP_BILINEAR_KEY);
        uiTextSharp = loader.getProgram(UI_TEXT_SHARP_KEY);
        textSoft = loader.getProgram(TEXT_SOFT_KEY);
        model = loadColorProgram(loader, MODEL_KEY, colorDefines);
        textModel = loadColorProgram(loader, TEXT_MODEL_KEY, colorDefines);
        textEmission = loadColorProgram(loader, TEXT_EMISSION_KEY, colorDefines);
        textGlowCapture = loadColorProgram(loader, TEXT_GLOW_CAPTURE_KEY, colorDefines);
        colorEffects = loader.getProgram(COLOR_EFFECTS_KEY);
        glowCapture = loadColorProgram(loader, GLOW_CAPTURE_KEY, colorDefines);
        glowVisibility = loader.getProgram(GLOW_VISIBILITY_KEY);
        glowBlur = loader.getProgram(GLOW_BLUR_KEY);
        glowComposite = loader.getProgram(GLOW_COMPOSITE_KEY);
        surfaceEmission = loadColorProgram(loader, SURFACE_EMISSION_KEY, colorDefines);
        surfaceDarkening = loadColorProgram(loader, SURFACE_DARKENING_KEY, colorDefines);
        multiLink = loader.getProgram(MULTILINK_KEY);
        subtitles = loader.getProgram(SUBTITLES_KEY);
        imageOverlay = loader.getProgram(IMAGE_OVERLAY_KEY);
        flatImage = loader.getProgram(FLAT_IMAGE_KEY);
        fadedImage = loader.getProgram(FADED_IMAGE_KEY);
        fadedParticle = loader.getProgram(FADED_PARTICLE_KEY);
        outlineMask = loader.getProgram(OUTLINE_MASK_KEY);
        outlineGeometry = loadColorProgram(loader, OUTLINE_GEOMETRY_KEY, colorDefines);
        outlineGeometryCapture = loadColorProgram(loader, OUTLINE_GEOMETRY_CAPTURE_KEY, colorDefines);
        outlineTiles = loader.getProgram(OUTLINE_TILES_KEY);
        outlineSeed = loader.getProgram(OUTLINE_SEED_KEY);
        outlineFlood = loader.getProgram(OUTLINE_FLOOD_KEY);
        outlineRange = loader.getProgram(OUTLINE_RANGE_KEY);
        outlineHorizontal = loader.getProgram(OUTLINE_HORIZONTAL_KEY);
        outlineComposite = loader.getProgram(OUTLINE_COMPOSITE_KEY);

        pickerPreview = loader.getProgram(PICKER_PREVIEW_KEY);
        pickerBillboard = loader.getProgram(PICKER_BILLBOARD_KEY);
        pickerBillboardNoShading = loader.getProgram(PICKER_BILLBOARD_NO_SHADING_KEY);
        pickerParticles = loader.getProgram(PICKER_PARTICLES_KEY);
        pickerModels = loader.getProgram(PICKER_MODELS_KEY);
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

    private static CompiledShaderProgram loadColorProgram(ShaderManager loader, ShaderProgram baseKey, ShaderDefines defines)
    {
        return loader.getProgram(withDefines(baseKey, defines));
    }

    private static ShaderProgram withDefines(ShaderProgram baseKey, ShaderDefines defines)
    {
        VertexFormat format = baseKey.vertexFormat();

        return new ShaderProgram(baseKey.configId(), format, defines);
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

    public static CompiledShaderProgram getModel()
    {
        return model;
    }

    /** The model shader for the text layers of vanilla, which have no normal or overlay. */
    public static CompiledShaderProgram getTextModel()
    {
        return textModel;
    }

    /** The emission shader (glow and luminous redraws) for the text layers of vanilla. */
    public static CompiledShaderProgram getTextEmission()
    {
        return textEmission;
    }

    /** The glow capture shader for the text layers of vanilla. */
    public static CompiledShaderProgram getTextGlowCapture()
    {
        return textGlowCapture;
    }

    public static CompiledShaderProgram getPovHandDepth()
    {
        return povHandDepth;
    }

    public static CompiledShaderProgram getColorEffects()
    {
        return colorEffects;
    }

    public static CompiledShaderProgram getGlowCapture()
    {
        return glowCapture;
    }

    public static CompiledShaderProgram getGlowVisibility()
    {
        return glowVisibility;
    }

    public static CompiledShaderProgram getGlowBlur()
    {
        return glowBlur;
    }

    public static CompiledShaderProgram getGlowComposite()
    {
        return glowComposite;
    }

    public static CompiledShaderProgram getSurfaceEmission(boolean darkening)
    {
        return darkening ? surfaceDarkening : surfaceEmission;
    }

    /** The enchantment glint of the Glint modifier on a model: masked by the texture of the model, with the glow in the dark and the form mapping. */
    public static CompiledShaderProgram getEnchantGlint()
    {
        return enchantGlint;
    }

    /** The enchantment glint masked by the armor texture, for the armor of soft forms. */
    public static CompiledShaderProgram getSoftArmorGlint()
    {
        return softArmorGlint;
    }

    /** The program of the outline that writes the radiance of a halo, as the capture of a glow does (no blending of its own). */
    public static CompiledShaderProgram getOutlineGeometryCapture()
    {
        return outlineGeometryCapture;
    }

    public static CompiledShaderProgram getOutlineGeometry()
    {
        return outlineGeometry;
    }

    public static CompiledShaderProgram getOutlineMask()
    {
        return outlineMask;
    }

    public static CompiledShaderProgram getOutlineTiles()
    {
        return outlineTiles;
    }

    public static CompiledShaderProgram getOutlineSeed()
    {
        return outlineSeed;
    }

    public static CompiledShaderProgram getOutlineFlood()
    {
        return outlineFlood;
    }

    public static CompiledShaderProgram getOutlineRange()
    {
        return outlineRange;
    }

    public static CompiledShaderProgram getOutlineHorizontal()
    {
        return outlineHorizontal;
    }

    public static CompiledShaderProgram getOutlineComposite()
    {
        return outlineComposite;
    }

    public static CompiledShaderProgram getMultilinkProgram()
    {
        return multiLink;
    }

    public static CompiledShaderProgram getSubtitlesProgram()
    {
        return subtitles;
    }

    /** An image with no light, as {@code position_tex_color} of the game, that can have the holes of a dissolve. */
    public static CompiledShaderProgram getFlatImage()
    {
        return flatImage;
    }

    /** {@code position_tex_color} of the game, that is seen until its opacity is 0. */
    public static CompiledShaderProgram getFadedImage()
    {
        return fadedImage;
    }

    /** {@code particle} of the game, that is seen until its opacity is 0. */
    public static CompiledShaderProgram getFadedParticle()
    {
        return fadedParticle;
    }

    public static CompiledShaderProgram getImageOverlayProgram()
    {
        return imageOverlay;
    }

    public static CompiledShaderProgram getPickerPreviewProgram()
    {
        return pickerPreview;
    }

    public static CompiledShaderProgram getPickerBillboardProgram()
    {
        return pickerBillboard;
    }

    public static CompiledShaderProgram getPickerBillboardNoShadingProgram()
    {
        return pickerBillboardNoShading;
    }

    /** The program a particle form draws with when its colour masks are read inside each particle; {@code null} if it did not compile. */
    public static CompiledShaderProgram getParticleMaskProgram()
    {
        return particleMask;
    }

    public static CompiledShaderProgram getPickerParticlesProgram()
    {
        return pickerParticles;
    }

    public static CompiledShaderProgram getPickerModelsProgram()
    {
        return pickerModels;
    }

    /** Sharp-bilinear UI shader for icons/textures at fractional GUI scales. */
    public static CompiledShaderProgram getUiSharpBilinear()
    {
        return uiSharpBilinear;
    }

    /** The text of the game, that also draws the faintest pixels of a soft edge. */
    public static CompiledShaderProgram getTextSoft()
    {
        return textSoft;
    }

    /** Sharp-bilinear text shader for vanilla bitmap glyphs at fractional GUI scales. */
    public static CompiledShaderProgram getUiTextSharp()
    {
        return uiTextSharp;
    }

    /** Resolves a vanilla {@link ShaderProgram} through the 1.21.4 {@link ShaderManager}. */
    public static CompiledShaderProgram program(ShaderProgram key)
    {
        return Minecraft.getInstance().getShaderManager().getProgram(key);
    }

    /** Supplier wrapper around a vanilla {@link ShaderProgram} for passes accepting {@code Supplier<ShaderProgram>}. */
    public static Supplier<CompiledShaderProgram> vanilla(ShaderProgram key)
    {
        return () -> program(key);
    }

    /** Whether {@code shader} uses {@link DefaultVertexFormat#POSITION_TEX} (vanilla glint programs). */
    public static boolean isPositionTextureProgram(CompiledShaderProgram shader)
    {
        if (shader == null)
        {
            return false;
        }

        ShaderManager loader = Minecraft.getInstance().getShaderManager();

        /* Iris aliases glint and entity keys to one entity-format program in the shadow pass. */
        boolean glint = !BBSRendering.isIrisShadowPass()
            && (shader == loader.getProgram(CoreShaders.RENDERTYPE_GLINT)
                || shader == loader.getProgram(CoreShaders.RENDERTYPE_ARMOR_ENTITY_GLINT)
                || shader == loader.getProgram(CoreShaders.RENDERTYPE_GLINT_TRANSLUCENT));

        return glint || shader == loader.getProgram(CoreShaders.POSITION_TEX);
    }

    /** Infers the vertex format of a program in 1.21.4 where {@link CompiledShaderProgram} no longer exposes {@code getFormat()}. */
    public static VertexFormat formatOf(CompiledShaderProgram shader)
    {
        if (shader != null && shader == getPickerBillboardNoShadingProgram())
        {
            return DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR;
        }

        if (isPositionTextureProgram(shader))
        {
            return DefaultVertexFormat.POSITION_TEX;
        }

        if (shader != null && shader == getFadedParticle())
        {
            return DefaultVertexFormat.PARTICLE;
        }

        if (shader != null && shader == getFadedImage() || shader == program(CoreShaders.POSITION_TEX_COLOR))
        {
            return DefaultVertexFormat.POSITION_TEX_COLOR;
        }

        return DefaultVertexFormat.NEW_ENTITY;
    }
}
