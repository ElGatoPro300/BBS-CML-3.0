package mchorse.bbs_mod.modifiers.step;

/**
 * What a Step Interpolation modifier says at a tick: the grid and which groups of targets it covers. The bindings and the
 * chosen bones are the other targets and are read from the modifier itself.
 *
 * @param procedural the procedural animation (idle, swing of the limbs), apart from the keyed pose and the physics
 * @param physics the physics of the bone chains of the form
 * @param transform the transform tracks of the form, apart from the rest of the properties
 * @param textures the frame of the animated textures (.mcmeta) the form draws
 * @param clip every numeric track of every clip (in the clip workspace)
 */
public record StepSettings(float step, float offset, boolean movement, boolean pose, boolean procedural, boolean physics, boolean transform, boolean properties, boolean textures, boolean clip)
{
    public static final StepSettings DEFAULT = new StepSettings(StepClock.DEFAULT_STEP, 0F, true, true, true, true, true, true, true, true);

    /** The tick a covered value is read at. */
    public float stepped(float tick)
    {
        return StepClock.stepped(tick, this.step, this.offset);
    }

    public boolean covers(String groupId)
    {
        switch (groupId)
        {
            case StepGroups.MOVEMENT:
                return this.movement;
            case StepGroups.POSE:
                return this.pose;
            case StepGroups.PROCEDURAL:
                return this.procedural;
            case StepGroups.PHYSICS:
                return this.physics;
            case StepGroups.TRANSFORM:
                return this.transform;
            case StepGroups.PROPERTIES:
                return this.properties;
            case StepGroups.TEXTURES:
                return this.textures;
            case StepGroups.CLIP:
                return this.clip;
            default:
                return false;
        }
    }
}
