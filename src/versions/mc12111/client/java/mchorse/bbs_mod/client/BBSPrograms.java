package mchorse.bbs_mod.client;

import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.platform.Programs;

/** The programs of the mod, by the pipelines of {@link BBSShaders}: in this version of the game each program is made from its pipeline. */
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
        return Programs.of(BBSShaders.getModel());
    }

    public static GpuProgram getTextModel()
    {
        return Programs.of(BBSShaders.getTextModel());
    }

    public static GpuProgram getTextEmission()
    {
        return Programs.of(BBSShaders.getTextEmission());
    }

    public static GpuProgram getTextGlowCapture()
    {
        return Programs.of(BBSShaders.getTextGlowCapture());
    }

    public static GpuProgram getPovHandDepth()
    {
        return Programs.of(BBSShaders.getPovHandDepth());
    }

    public static GpuProgram getColorEffects()
    {
        return Programs.of(BBSShaders.getColorEffects());
    }

    public static GpuProgram getGlowCapture()
    {
        return Programs.of(BBSShaders.getGlowCapture());
    }

    public static GpuProgram getGlowVisibility()
    {
        return Programs.of(BBSShaders.getGlowVisibility());
    }

    public static GpuProgram getGlowBlur()
    {
        return Programs.of(BBSShaders.getGlowBlur());
    }

    public static GpuProgram getGlowComposite()
    {
        return Programs.of(BBSShaders.getGlowComposite());
    }

    public static GpuProgram getSurfaceEmission(boolean darkening)
    {
        return Programs.of(BBSShaders.getSurfaceEmission(darkening));
    }

    public static GpuProgram getEnchantGlint()
    {
        return Programs.of(BBSShaders.getEnchantGlint());
    }

    public static GpuProgram getSoftArmorGlint()
    {
        return Programs.of(BBSShaders.getSoftArmorGlint());
    }

    public static GpuProgram getOutlineGeometryCapture()
    {
        return Programs.of(BBSShaders.getOutlineGeometryCapture());
    }

    public static GpuProgram getOutlineGeometry()
    {
        return Programs.of(BBSShaders.getOutlineGeometry());
    }

    public static GpuProgram getOutlineMask()
    {
        return Programs.of(BBSShaders.getOutlineMask());
    }

    public static GpuProgram getOutlineTiles()
    {
        return Programs.of(BBSShaders.getOutlineTiles());
    }

    public static GpuProgram getOutlineSeed()
    {
        return Programs.of(BBSShaders.getOutlineSeed());
    }

    public static GpuProgram getOutlineFlood()
    {
        return Programs.of(BBSShaders.getOutlineFlood());
    }

    public static GpuProgram getOutlineRange()
    {
        return Programs.of(BBSShaders.getOutlineRange());
    }

    public static GpuProgram getOutlineHorizontal()
    {
        return Programs.of(BBSShaders.getOutlineHorizontal());
    }

    public static GpuProgram getOutlineComposite()
    {
        return Programs.of(BBSShaders.getOutlineComposite());
    }

    public static GpuProgram getMultilinkProgram()
    {
        return Programs.of(BBSShaders.getMultiLink());
    }

    public static GpuProgram getSubtitlesProgram()
    {
        return Programs.of(BBSShaders.getSubtitlesProgram());
    }

    public static GpuProgram getFlatImage()
    {
        return Programs.of(BBSShaders.getFlatImage());
    }

    public static GpuProgram getImageOverlayProgram()
    {
        return Programs.of(BBSShaders.getImageOverlayProgram());
    }

    public static GpuProgram getPickerPreviewProgram()
    {
        return Programs.of(BBSShaders.getPickerPreviewProgram());
    }

    public static GpuProgram getPickerBillboardProgram()
    {
        return Programs.of(BBSShaders.getPickerBillboardProgram());
    }

    public static GpuProgram getPickerBillboardNoShadingProgram()
    {
        return Programs.of(BBSShaders.getPickerBillboardNoShadingProgram());
    }

    public static GpuProgram getParticleMaskProgram()
    {
        return Programs.of(BBSShaders.getParticleMaskProgram());
    }

    public static GpuProgram getPickerParticlesProgram()
    {
        return Programs.of(BBSShaders.getPickerParticlesProgram());
    }

    public static GpuProgram getPickerModelsProgram()
    {
        return Programs.of(BBSShaders.getPickerModelsProgram());
    }

    public static GpuProgram getUiSharpBilinear()
    {
        return Programs.of(BBSShaders.getUiSharpBilinear());
    }

    public static GpuProgram getUiTextSharp()
    {
        return Programs.of(BBSShaders.getUiTextSharp());
    }

    public static GpuProgram getModelCapture()
    {
        return Programs.of(BBSShaders.getModelCapture());
    }

    public static GpuProgram getMultiLink()
    {
        return Programs.of(BBSShaders.getMultiLink());
    }

    public static GpuProgram getSubtitles()
    {
        return Programs.of(BBSShaders.getSubtitles());
    }

    public static GpuProgram getImageOverlay()
    {
        return Programs.of(BBSShaders.getImageOverlay());
    }

    public static GpuProgram getFlatColor()
    {
        return Programs.of(BBSShaders.getFlatColor());
    }
}
