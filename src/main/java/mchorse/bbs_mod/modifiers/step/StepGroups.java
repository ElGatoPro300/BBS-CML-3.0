package mchorse.bbs_mod.modifiers.step;

import java.util.List;

/** The ids of the groups of targets of the Step Interpolation modifier; each one is also a keyed parameter. */
public final class StepGroups
{
    public static final String MOVEMENT = "group_movement";
    public static final String POSE = "group_pose";
    /** The procedural animation of the form: the idle and the swing of the limbs when it walks. */
    public static final String PROCEDURAL = "group_procedural";
    /** The physics of the bone chains of the form. */
    public static final String PHYSICS = "group_physics";
    /** The transform of the form (the {@code transform} tracks: position, rotation, scale), apart from the other properties. */
    public static final String TRANSFORM = "group_transform";
    public static final String PROPERTIES = "group_properties";
    /** The animated textures (.mcmeta) the form draws: the frame they show. */
    public static final String TEXTURES = "group_textures";
    /** Every numeric track of every clip, whatever the clip is: a new clip type is covered without a list to edit. */
    public static final String CLIP = "group_clip";

    /** The channels of the entity transform that the Movement group covers (the ids of the replay channels). */
    public static final List<String> MOVEMENT_CHANNELS = List.of("x", "y", "z", "yaw", "pitch", "headYaw", "bodyYaw");

    public static final List<String> ALL = List.of(MOVEMENT, POSE, PROCEDURAL, PHYSICS, TRANSFORM, PROPERTIES, TEXTURES, CLIP);

    private StepGroups()
    {}
}
