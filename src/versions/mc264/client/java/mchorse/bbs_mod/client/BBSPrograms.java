package mchorse.bbs_mod.client;

import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.modifiers.color.ColorLimits;

/** The programs of the mod, by the pipelines of {@link BBSShaders}: in this version of the game a program is its pipeline. */
public class BBSPrograms
{
    public static void setup()
    {
        BBSShaders.setup();
    }

    public static ColorLimits getColorLimits()
    {
        return BBSShaders.getColorLimits();
    }

    public static GpuProgram getModel()
    {
        return BBSShaders.getModel();
    }

    public static GpuProgram getTextModel()
    {
        return BBSShaders.getTextModel();
    }

    public static GpuProgram getTextEmission()
    {
        return BBSShaders.getTextEmission();
    }

    public static GpuProgram getTextGlowCapture()
    {
        return BBSShaders.getTextGlowCapture();
    }

    public static GpuProgram getPovHandDepth()
    {
        return BBSShaders.povHandDepthPipeline;
    }

    public static GpuProgram getColorEffects()
    {
        return BBSShaders.getColorEffects();
    }

    public static GpuProgram getGlowCapture()
    {
        return BBSShaders.getGlowCapture();
    }

    public static GpuProgram getGlowVisibility()
    {
        return BBSShaders.glowVisibilityPipeline;
    }

    public static GpuProgram getGlowBlur()
    {
        return BBSShaders.glowBlurPipeline;
    }

    public static GpuProgram getGlowComposite()
    {
        return BBSShaders.glowCompositePipeline;
    }

    public static GpuProgram getSurfaceEmission(boolean darkening)
    {
        return BBSShaders.getSurfaceEmission(darkening);
    }

    public static GpuProgram getEnchantGlint()
    {
        return BBSShaders.getEnchantGlint();
    }

    public static GpuProgram getSoftArmorGlint()
    {
        return BBSShaders.getSoftArmorGlint();
    }

    public static GpuProgram getOutlineGeometryCapture()
    {
        return BBSShaders.getOutlineGeometryCapture();
    }

    public static GpuProgram getOutlineGeometry()
    {
        return BBSShaders.getOutlineGeometry();
    }

    public static GpuProgram getOutlineMask()
    {
        return BBSShaders.getOutlineMask();
    }

    public static GpuProgram getOutlineTiles()
    {
        return BBSShaders.outlineTilesPipeline;
    }

    public static GpuProgram getOutlineSeed()
    {
        return BBSShaders.outlineSeedPipeline;
    }

    public static GpuProgram getOutlineFlood()
    {
        return BBSShaders.getOutlineFlood();
    }

    public static GpuProgram getOutlineRange()
    {
        return BBSShaders.outlineRangePipeline;
    }

    public static GpuProgram getOutlineHorizontal()
    {
        return BBSShaders.outlineHorizontalPipeline;
    }

    public static GpuProgram getOutlineComposite()
    {
        return BBSShaders.outlineCompositePipeline;
    }

    public static GpuProgram getMultilinkProgram()
    {
        return BBSShaders.getMultiLink();
    }

    public static GpuProgram getSubtitlesProgram()
    {
        return BBSShaders.getSubtitlesProgram();
    }

    public static GpuProgram getFlatImage()
    {
        return BBSShaders.getFlatImage();
    }

    public static GpuProgram getImageOverlayProgram()
    {
        return BBSShaders.getImageOverlayProgram();
    }

    public static GpuProgram getPickerPreviewProgram()
    {
        return BBSShaders.getPickerPreviewProgram();
    }

    public static GpuProgram getPickerBillboardProgram()
    {
        return BBSShaders.getPickerBillboardProgram();
    }

    public static GpuProgram getPickerBillboardNoShadingProgram()
    {
        return BBSShaders.getPickerBillboardNoShadingProgram();
    }

    public static GpuProgram getParticleMaskProgram()
    {
        return BBSShaders.getParticleMaskProgram();
    }

    public static GpuProgram getPickerParticlesProgram()
    {
        return BBSShaders.getPickerParticlesProgram();
    }

    public static GpuProgram getPickerModelsProgram()
    {
        return BBSShaders.getPickerModelsProgram();
    }

    public static GpuProgram getUiSharpBilinear()
    {
        return BBSShaders.getUiSharpBilinear();
    }

    public static GpuProgram getUiTextSharp()
    {
        return BBSShaders.getUiTextSharp();
    }

    public static GpuProgram getModelCapture()
    {
        return BBSShaders.getModelCapture();
    }

    public static GpuProgram getMultiLink()
    {
        return BBSShaders.getMultiLink();
    }

    public static GpuProgram getSubtitles()
    {
        return BBSShaders.getSubtitles();
    }

    public static GpuProgram getImageOverlay()
    {
        return BBSShaders.getImageOverlay();
    }

    public static GpuProgram getFlatColor()
    {
        return BBSShaders.getFlatColor();
    }
}
