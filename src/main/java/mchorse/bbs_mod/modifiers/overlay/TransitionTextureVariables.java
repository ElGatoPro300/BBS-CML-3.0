package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.List;

/**
 * The variables a Texture Transition exposes: the ones of the overlay it is (intensity, hiding of what is below, switch) and every
 * parameter of the transition. The images are keys, which no rule can write.
 */
public final class TransitionTextureVariables
{
    private static final String NAME = "bbs.ui.forms.editors.modifiers.transition_texture.";
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.var.transition_texture.";

    /** The options of the format of the maps, in the order of their stored index. */
    public static final List<String> PBR_FORMATS = List.of("labpbr", "seuspbr", "both");

    /** The shapes of the wave of a dissipation, in the order of their stored index. */
    public static final List<String> WAVE_SHAPES = List.of("sphere", "ellipse", "square", "texture");

    /** What a custom wave does in depth, in the order of its stored index. */
    public static final List<String> WAVE_DEPTHS = List.of("prism", "projection", "revolve");

    public static final List<ExposedVariable> ALL = List.of(
        ExposedVariable.instance("envelope", ValueType.FLOAT, 1D, "bbs.ui.forms.editors.modifiers.envelope", PREFIX + "param.description"),
        ExposedVariable.instanceEnum("mode", TransitionTextureMode.OPTIONS, TransitionTextureMode.COLOR.ordinal(), NAME + "mode", PREFIX + "mode.description"),
        variable("reverse", ValueType.BOOL, 0D),
        variable("block_size", ValueType.INT, 1D),
        variable("flash", ValueType.BOOL, 0D),
        channel("flash_r"),
        channel("flash_g"),
        channel("flash_b"),
        variable("flash_width", ValueType.FLOAT, 1D),
        variable("flash_hardness", ValueType.FLOAT, 0D),
        variable("pbr_glow", ValueType.BOOL, 0D),
        variable("pbr_glow_strength", ValueType.FLOAT, 1D),
        ExposedVariable.instanceEnum("pbr_format", PBR_FORMATS, 2, NAME + "pbr_format", PREFIX + "pbr_format.description"),
        variable("replace", ValueType.BOOL, 0D),
        origin("origin_x"),
        origin("origin_y"),
        origin("origin_z"),
        variable("edge_hardness", ValueType.FLOAT, 0D),
        ExposedVariable.instanceEnum("wave_shape", WAVE_SHAPES, 0, NAME + "wave_shape", PREFIX + "wave_shape.description"),
        ExposedVariable.instanceEnum("wave_depth", WAVE_DEPTHS, 0, NAME + "wave_depth", PREFIX + "wave_depth.description"),
        variable("wave_rotation", ValueType.FLOAT, 0D),
        variable("wave_width", ValueType.FLOAT, 1D),
        variable("wave_height", ValueType.FLOAT, 1D),
        ExposedVariable.instanceEnum("origin_source", List.of("numbers", "replay"), 0, NAME + "origin_source", PREFIX + "origin_source.description"),
        /* A rule only switches off, or back on, what a key of the track holds */
        ExposedVariable.instance("pose_snapshot", ValueType.BOOL, 0D, NAME + "pose_snapshot", PREFIX + "pose_capture.description"),
        OverlayTextureVariables.HIDE_BELOW,
        ExposedVariable.instance("enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.enabled", PREFIX + "param.description")
    );

    private TransitionTextureVariables()
    {
    }

    private static ExposedVariable variable(String id, ValueType type, double defaultValue)
    {
        return ExposedVariable.instance(id, type, defaultValue, NAME + id, PREFIX + id + ".description");
    }

    private static ExposedVariable origin(String id)
    {
        return ExposedVariable.instance(id, ValueType.FLOAT, 0.5D, NAME + id, PREFIX + "origin.description");
    }

    private static ExposedVariable channel(String id)
    {
        return ExposedVariable.instance(id, ValueType.FLOAT, 1D, NAME + id, PREFIX + "flash_color.description");
    }
}
