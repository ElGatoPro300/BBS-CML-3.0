package mchorse.bbs_mod.film.converter.domain.mineimator;

import java.util.HashMap;
import java.util.Map;

/** The values of a timeline that this import reads, named as in the file, with what they are when nothing says it. */
public enum MineimatorValue
{
    POS_X(Kind.REAL, 0D),
    POS_Y(Kind.REAL, 0D),
    POS_Z(Kind.REAL, 0D),
    ROT_X(Kind.REAL, 0D),
    ROT_Y(Kind.REAL, 0D),
    ROT_Z(Kind.REAL, 0D),
    SCA_X(Kind.REAL, 1D),
    SCA_Y(Kind.REAL, 1D),
    SCA_Z(Kind.REAL, 1D),
    BEND_ANGLE_X(Kind.REAL, 0D),
    BEND_ANGLE_Y(Kind.REAL, 0D),
    BEND_ANGLE_Z(Kind.REAL, 0D),
    ALPHA(Kind.REAL, 1D),
    RGB_ADD(Kind.COLOR, 0x000000),
    RGB_SUB(Kind.COLOR, 0x000000),
    RGB_MUL(Kind.COLOR, 0xFFFFFF),
    HSB_ADD(Kind.COLOR, 0x000000),
    HSB_SUB(Kind.COLOR, 0x000000),
    HSB_MUL(Kind.COLOR, 0xFFFFFF),
    MIX_COLOR(Kind.COLOR, 0x000000),
    GLOW_COLOR(Kind.COLOR, 0xFFFFFF),
    MIX_PERCENT(Kind.REAL, 0D),
    EMISSIVE(Kind.REAL, 0D),
    VISIBLE(Kind.HOLD, 1D),

    MODIFIER_SHAKE_POSITION_SPEED_X(Kind.REAL, 1D),
    MODIFIER_SHAKE_POSITION_SPEED_Y(Kind.REAL, 1D),
    MODIFIER_SHAKE_POSITION_SPEED_Z(Kind.REAL, 1D),
    MODIFIER_SHAKE_POSITION_INTENSITY_X(Kind.REAL, 0D),
    MODIFIER_SHAKE_POSITION_INTENSITY_Y(Kind.REAL, 0D),
    MODIFIER_SHAKE_POSITION_INTENSITY_Z(Kind.REAL, 0D),
    MODIFIER_SHAKE_POSITION_OFFSET_X(Kind.REAL, 0D),
    MODIFIER_SHAKE_POSITION_OFFSET_Y(Kind.REAL, 0D),
    MODIFIER_SHAKE_POSITION_OFFSET_Z(Kind.REAL, 0D),
    MODIFIER_SHAKE_ROTATION_SPEED_X(Kind.REAL, 1D),
    MODIFIER_SHAKE_ROTATION_SPEED_Y(Kind.REAL, 1D),
    MODIFIER_SHAKE_ROTATION_SPEED_Z(Kind.REAL, 1D),
    MODIFIER_SHAKE_ROTATION_INTENSITY_X(Kind.REAL, 0D),
    MODIFIER_SHAKE_ROTATION_INTENSITY_Y(Kind.REAL, 0D),
    MODIFIER_SHAKE_ROTATION_INTENSITY_Z(Kind.REAL, 0D),
    MODIFIER_SHAKE_ROTATION_OFFSET_X(Kind.REAL, 0D),
    MODIFIER_SHAKE_ROTATION_OFFSET_Y(Kind.REAL, 0D),
    MODIFIER_SHAKE_ROTATION_OFFSET_Z(Kind.REAL, 0D),
    MODIFIER_SHAKE_BEND_SPEED_X(Kind.REAL, 1D),
    MODIFIER_SHAKE_BEND_SPEED_Y(Kind.REAL, 1D),
    MODIFIER_SHAKE_BEND_SPEED_Z(Kind.REAL, 1D),
    MODIFIER_SHAKE_BEND_INTENSITY_X(Kind.REAL, 0D),
    MODIFIER_SHAKE_BEND_INTENSITY_Y(Kind.REAL, 0D),
    MODIFIER_SHAKE_BEND_INTENSITY_Z(Kind.REAL, 0D),
    MODIFIER_SHAKE_BEND_OFFSET_X(Kind.REAL, 0D),
    MODIFIER_SHAKE_BEND_OFFSET_Y(Kind.REAL, 0D),
    MODIFIER_SHAKE_BEND_OFFSET_Z(Kind.REAL, 0D),
    MODIFIER_WAVE_POSITION_AMPLITUDE_X(Kind.REAL, 1D),
    MODIFIER_WAVE_POSITION_AMPLITUDE_Y(Kind.REAL, 1D),
    MODIFIER_WAVE_POSITION_AMPLITUDE_Z(Kind.REAL, 1D),
    MODIFIER_WAVE_POSITION_FREQUENCY_X(Kind.REAL, 0D),
    MODIFIER_WAVE_POSITION_FREQUENCY_Y(Kind.REAL, 0D),
    MODIFIER_WAVE_POSITION_FREQUENCY_Z(Kind.REAL, 0D),
    MODIFIER_WAVE_POSITION_OFFSET_X(Kind.REAL, 0D),
    MODIFIER_WAVE_POSITION_OFFSET_Y(Kind.REAL, 0D),
    MODIFIER_WAVE_POSITION_OFFSET_Z(Kind.REAL, 0D),
    MODIFIER_WAVE_ROTATION_AMPLITUDE_X(Kind.REAL, 1D),
    MODIFIER_WAVE_ROTATION_AMPLITUDE_Y(Kind.REAL, 1D),
    MODIFIER_WAVE_ROTATION_AMPLITUDE_Z(Kind.REAL, 1D),
    MODIFIER_WAVE_ROTATION_FREQUENCY_X(Kind.REAL, 0D),
    MODIFIER_WAVE_ROTATION_FREQUENCY_Y(Kind.REAL, 0D),
    MODIFIER_WAVE_ROTATION_FREQUENCY_Z(Kind.REAL, 0D),
    MODIFIER_WAVE_ROTATION_OFFSET_X(Kind.REAL, 0D),
    MODIFIER_WAVE_ROTATION_OFFSET_Y(Kind.REAL, 0D),
    MODIFIER_WAVE_ROTATION_OFFSET_Z(Kind.REAL, 0D),
    MODIFIER_WAVE_BEND_AMPLITUDE_X(Kind.REAL, 1D),
    MODIFIER_WAVE_BEND_AMPLITUDE_Y(Kind.REAL, 1D),
    MODIFIER_WAVE_BEND_AMPLITUDE_Z(Kind.REAL, 1D),
    MODIFIER_WAVE_BEND_FREQUENCY_X(Kind.REAL, 0D),
    MODIFIER_WAVE_BEND_FREQUENCY_Y(Kind.REAL, 0D),
    MODIFIER_WAVE_BEND_FREQUENCY_Z(Kind.REAL, 0D),
    MODIFIER_WAVE_BEND_OFFSET_X(Kind.REAL, 0D),
    MODIFIER_WAVE_BEND_OFFSET_Y(Kind.REAL, 0D),
    MODIFIER_WAVE_BEND_OFFSET_Z(Kind.REAL, 0D),

    LIGHT_COLOR(Kind.COLOR, 0xFFFFFF),
    LIGHT_STRENGTH(Kind.REAL, 1D),
    LIGHT_RANGE(Kind.REAL, 250D),
    LIGHT_FADE_SIZE(Kind.REAL, 0.5D),
    LIGHT_SIZE(Kind.REAL, 2D),
    LIGHT_SPOT_RADIUS(Kind.REAL, 50D),
    LIGHT_SPOT_SHARPNESS(Kind.REAL, 0.5D),
    LIGHT_VOLUME_STRENGTH(Kind.REAL, 1D),
    BG_VOLUME_DENSITY(Kind.REAL, 0D),
    CAM_FOV(Kind.REAL, 45D),
    CAM_ROTATE(Kind.HOLD, 0D),
    CAM_ROTATE_DISTANCE(Kind.REAL, 100D),
    CAM_ROTATE_ANGLE_XY(Kind.REAL, 0D),
    CAM_ROTATE_ANGLE_Z(Kind.REAL, 0D),
    CAM_SHAKE(Kind.HOLD, 0D),
    CAM_SHAKE_MODE(Kind.HOLD, 1D),
    CAM_SHAKE_STRENGTH_X(Kind.REAL, 1D),
    CAM_SHAKE_STRENGTH_Y(Kind.REAL, 1D),
    CAM_SHAKE_STRENGTH_Z(Kind.REAL, 1D),
    CAM_SHAKE_SPEED_X(Kind.REAL, 1D),
    CAM_SHAKE_SPEED_Y(Kind.REAL, 1D),
    CAM_SHAKE_SPEED_Z(Kind.REAL, 1D),
    CAM_DOF(Kind.HOLD, 0D),
    CAM_DOF_DEPTH(Kind.REAL, 0D),
    CAM_DOF_RANGE(Kind.REAL, 200D),
    CAM_DOF_FADE_SIZE(Kind.REAL, 100D),
    CAM_DOF_BLUR_SIZE(Kind.REAL, 0.01D),
    CAM_BLOOM(Kind.HOLD, 0D),
    CAM_BLOOM_THRESHOLD(Kind.REAL, 0.85D),
    CAM_BLOOM_INTENSITY(Kind.REAL, 0.4D),
    CAM_BLOOM_RADIUS(Kind.REAL, 1D),
    CAM_COLOR_CORRECTION(Kind.HOLD, 0D),
    CAM_CONTRAST(Kind.REAL, 0D),
    CAM_BRIGHTNESS(Kind.REAL, 0D),
    CAM_SATURATION(Kind.REAL, 1D),
    CAM_VIBRANCE(Kind.REAL, 0D),
    CAM_COLOR_BURN(Kind.COLOR, 0xFFFFFF),
    CAM_GRAIN(Kind.HOLD, 0D),
    CAM_GRAIN_STRENGTH(Kind.REAL, 0.1D),
    CAM_GRAIN_SATURATION(Kind.REAL, 0.1D),
    CAM_GRAIN_SIZE(Kind.REAL, 1D),
    CAM_VIGNETTE(Kind.HOLD, 0D),
    CAM_VIGNETTE_RADIUS(Kind.REAL, 1D),
    CAM_VIGNETTE_SOFTNESS(Kind.REAL, 0.5D),
    CAM_VIGNETTE_STRENGTH(Kind.REAL, 1D),
    CAM_VIGNETTE_COLOR(Kind.COLOR, 0x000000),
    CAM_CA(Kind.HOLD, 0D),
    CAM_CA_BLUR_AMOUNT(Kind.REAL, 0.05D),
    CAM_CA_RED_OFFSET(Kind.REAL, 0.12D),
    CAM_CA_GREEN_OFFSET(Kind.REAL, 0.08D),
    CAM_CA_BLUE_OFFSET(Kind.REAL, 0.04D),
    CAM_DISTORT(Kind.HOLD, 0D),
    CAM_DISTORT_ZOOM_AMOUNT(Kind.REAL, 1D),
    CAM_DISTORT_AMOUNT(Kind.REAL, 0.05D),
    CAM_VHS(Kind.HOLD, 0D),
    CAM_VHS_DISTORTION(Kind.REAL, 0.5D),
    CAM_VHS_NOISE(Kind.REAL, 0.5D),
    CAM_VHS_SCANLINES(Kind.REAL, 0.5D),
    CAM_VHS_CHROMA_SHIFT(Kind.REAL, 0.5D),

    TEXTURE_OBJ(Kind.TEXT, null),
    SOUND_OBJ(Kind.TEXT, null),
    SOUND_VOLUME(Kind.HOLD, 1D),
    SOUND_PITCH(Kind.HOLD, 1D),
    SOUND_START(Kind.HOLD, 0D),
    SOUND_END(Kind.HOLD, 0D),
    TEXT(Kind.TEXT, null),
    TEXT_FONT(Kind.TEXT, null),
    TEXT_HALIGN(Kind.TEXT, null),
    TEXT_VALIGN(Kind.TEXT, null),
    TEXT_OUTLINE(Kind.HOLD, 0D),
    TEXT_OUTLINE_COLOR(Kind.COLOR, 0xFFFFFF),
    CUSTOM_ITEM_SLOT(Kind.HOLD, 0D),
    ITEM_SLOT(Kind.HOLD, 0D),
    ITEM_NAME(Kind.TEXT, null),

    PATH_OBJ(Kind.TEXT, null),
    PATH_OFFSET(Kind.REAL, 0D),
    PATH_POINT_ANGLE(Kind.REAL, 0D),
    PATH_POINT_SCALE(Kind.REAL, 1D),
    IK_TARGET(Kind.TEXT, null),
    IK_TARGET_ANGLE(Kind.TEXT, null),
    BEND_IK_TARGET(Kind.TEXT, null),
    IK_BLEND(Kind.REAL, 1D),
    IK_ANGLE_OFFSET(Kind.REAL, 0D),
    BEND_IK_INFLUENCE(Kind.HOLD, 1D),
    LOOK_AT_TARGET(Kind.TEXT, null),
    ROT_TARGET(Kind.TEXT, null),
    POS_TARGET(Kind.TEXT, null),
    SCALE_TARGET(Kind.TEXT, null),
    LOOK_AT_OFFSET_X(Kind.REAL, 0D),
    LOOK_AT_OFFSET_Y(Kind.REAL, 0D),
    LOOK_AT_OFFSET_Z(Kind.REAL, 0D),
    COPY_POS_BLEND(Kind.REAL, 1D),
    COPY_ROT_BLEND(Kind.REAL, 1D),
    COPY_SCALE_BLEND(Kind.REAL, 1D),
    LOOK_AT_BLEND(Kind.REAL, 1D),
    COPY_POS_CHILD(Kind.HOLD, 1D),
    COPY_POS_BEND(Kind.HOLD, 1D),
    COPY_ROT_BEND(Kind.HOLD, 1D),
    COPY_ROT_X(Kind.HOLD, 1D),
    COPY_ROT_Y(Kind.HOLD, 1D),
    COPY_ROT_Z(Kind.HOLD, 1D),
    COPY_POS_X(Kind.HOLD, 1D),
    COPY_POS_Y(Kind.HOLD, 1D),
    COPY_POS_Z(Kind.HOLD, 1D),
    COPY_SCALE_X(Kind.HOLD, 1D),
    COPY_SCALE_Y(Kind.HOLD, 1D),
    COPY_SCALE_Z(Kind.HOLD, 1D),
    COPY_POS_OFFSET_X(Kind.REAL, 0D),
    COPY_POS_OFFSET_Y(Kind.REAL, 0D),
    COPY_POS_OFFSET_Z(Kind.REAL, 0D),
    COPY_ROT_OFFSET_X(Kind.REAL, 0D),
    COPY_ROT_OFFSET_Y(Kind.REAL, 0D),
    COPY_ROT_OFFSET_Z(Kind.REAL, 0D);

    public enum Kind
    {
        /** A number that goes from one keyframe to the next. */
        REAL,
        /** A number or a flag that jumps at each keyframe. */
        HOLD,
        /** A color, 0xRRGGBB. */
        COLOR,
        /** A text or the id of another object; it jumps too. */
        TEXT
    }

    private static final Map<String, MineimatorValue> NAMES = new HashMap<>();

    static
    {
        for (MineimatorValue value : values())
        {
            NAMES.put(value.name(), value);
        }
    }

    public final Kind kind;
    /** {@code null} for a text. */
    public final Double fallback;

    /** The value of a name, or {@code null} when the import does not use it. */
    public static MineimatorValue of(String name)
    {
        return NAMES.get(name);
    }

    MineimatorValue(Kind kind, Number fallback)
    {
        this.kind = kind;
        this.fallback = fallback == null ? null : fallback.doubleValue();
    }

    /** Whether it changes at once what the object does: what it follows, which axes it copies, the effects of a camera... */
    boolean isPlacing()
    {
        String name = this.name();

        return (this.kind == Kind.HOLD || this.kind == Kind.TEXT)
            && (name.contains("_TARGET") || name.startsWith("COPY_") || name.startsWith("CAM_") || this == PATH_OBJ);
    }

    /** Whether a shake or a wave only moves something with this one. */
    boolean isMoving()
    {
        return this.name().startsWith("MODIFIER_") && (this.name().contains("_INTENSITY_") || this.name().contains("_FREQUENCY_"));
    }

    /** The value of another axis (0 to 2) of the vector this one is the X of; three more are the next vector. */
    MineimatorValue axis(int axis)
    {
        return values()[this.ordinal() + axis];
    }
}
