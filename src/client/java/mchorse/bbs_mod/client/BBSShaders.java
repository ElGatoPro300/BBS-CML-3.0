package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Defines;
import net.minecraft.client.gl.ShaderLoader;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKey;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

public class BBSShaders
{
    public static final ShaderProgramKey MODEL_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/model"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, Defines.EMPTY);
    public static final ShaderProgramKey COLOR_EFFECTS_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/color_effects"), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);
    public static final ShaderProgramKey MULTILINK_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/multilink"), VertexFormats.POSITION_TEXTURE_COLOR, Defines.EMPTY);
    public static final ShaderProgramKey SUBTITLES_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/subtitles"), VertexFormats.POSITION_TEXTURE_COLOR, Defines.EMPTY);
    public static final ShaderProgramKey IMAGE_OVERLAY_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/image_overlay"), VertexFormats.POSITION_TEXTURE_COLOR, Defines.EMPTY);
    public static final ShaderProgramKey OUTLINE_MASK_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/outline_mask"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, Defines.EMPTY);
    public static final ShaderProgramKey OUTLINE_HORIZONTAL_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/outline_horizontal"), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);
    public static final ShaderProgramKey OUTLINE_COMPOSITE_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/outline_composite"), VertexFormats.POSITION_TEXTURE, Defines.EMPTY);

    public static final ShaderProgramKey PICKER_PREVIEW_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/picker_preview"), VertexFormats.POSITION_TEXTURE_COLOR, Defines.EMPTY);
    public static final ShaderProgramKey PICKER_BILLBOARD_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/picker_billboard"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, Defines.EMPTY);
    public static final ShaderProgramKey PICKER_BILLBOARD_NO_SHADING_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/picker_billboard_no_shading"), VertexFormats.POSITION_TEXTURE_LIGHT_COLOR, Defines.EMPTY);
    public static final ShaderProgramKey PICKER_PARTICLES_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/picker_particles"), VertexFormats.POSITION_COLOR_TEXTURE_LIGHT, Defines.EMPTY);
    public static final ShaderProgramKey PICKER_MODELS_KEY = new ShaderProgramKey(Identifier.of(BBSMod.MOD_ID, "core/picker_models"), VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, Defines.EMPTY);

    private static final List<Runnable> LOADERS = new ArrayList<>();

    private static ShaderProgram model;
    private static ShaderProgram colorEffects;
    private static ShaderProgram multiLink;
    private static ShaderProgram subtitles;
    private static ShaderProgram imageOverlay;
    private static ShaderProgram outlineMask;
    private static ShaderProgram outlineHorizontal;
    private static ShaderProgram outlineComposite;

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
        if (model != null) model.close();
        if (colorEffects != null) colorEffects.close();
        if (multiLink != null) multiLink.close();
        if (subtitles != null) subtitles.close();
        if (imageOverlay != null) imageOverlay.close();
        if (outlineMask != null) outlineMask.close();
        if (outlineHorizontal != null) outlineHorizontal.close();
        if (outlineComposite != null) outlineComposite.close();

        if (pickerPreview != null) pickerPreview.close();
        if (pickerBillboard != null) pickerBillboard.close();
        if (pickerBillboardNoShading != null) pickerBillboardNoShading.close();
        if (pickerParticles != null) pickerParticles.close();
        if (pickerModels != null) pickerModels.close();

        ShaderLoader loader = MinecraftClient.getInstance().getShaderLoader();

        model = loader.getOrCreateProgram(MODEL_KEY);
        colorEffects = loader.getOrCreateProgram(COLOR_EFFECTS_KEY);
        multiLink = loader.getOrCreateProgram(MULTILINK_KEY);
        subtitles = loader.getOrCreateProgram(SUBTITLES_KEY);
        imageOverlay = loader.getOrCreateProgram(IMAGE_OVERLAY_KEY);
        outlineMask = loader.getOrCreateProgram(OUTLINE_MASK_KEY);
        outlineHorizontal = loader.getOrCreateProgram(OUTLINE_HORIZONTAL_KEY);
        outlineComposite = loader.getOrCreateProgram(OUTLINE_COMPOSITE_KEY);

        pickerPreview = loader.getOrCreateProgram(PICKER_PREVIEW_KEY);
        pickerBillboard = loader.getOrCreateProgram(PICKER_BILLBOARD_KEY);
        pickerBillboardNoShading = loader.getOrCreateProgram(PICKER_BILLBOARD_NO_SHADING_KEY);
        pickerParticles = loader.getOrCreateProgram(PICKER_PARTICLES_KEY);
        pickerModels = loader.getOrCreateProgram(PICKER_MODELS_KEY);

        for (Runnable runnable : LOADERS)
        {
            runnable.run();
        }
    }

    public static void registerLoader(Runnable runnable)
    {
        LOADERS.add(runnable);
    }

    public static ShaderProgram getModel()
    {
        return model;
    }

    public static ShaderProgram getColorEffects()
    {
        return colorEffects;
    }

    public static ShaderProgram getMultilinkProgram()
    {
        return multiLink;
    }

    public static ShaderProgram getSubtitlesProgram()
    {
        return subtitles;
    }

    public static ShaderProgram getImageOverlayProgram()
    {
        return imageOverlay;
    }

    public static ShaderProgram getOutlineMask()
    {
        return outlineMask;
    }

    public static ShaderProgram getOutlineHorizontal()
    {
        return outlineHorizontal;
    }

    public static ShaderProgram getOutlineComposite()
    {
        return outlineComposite;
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

    public static ShaderProgram getPickerParticlesProgram()
    {
        return pickerParticles;
    }

    public static ShaderProgram getPickerModelsProgram()
    {
        return pickerModels;
    }
}
