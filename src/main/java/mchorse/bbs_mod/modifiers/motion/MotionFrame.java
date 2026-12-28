package mchorse.bbs_mod.modifiers.motion;

import org.joml.Matrix4f;

/**
 * Which motion of a form counts, in the words of the anchor of a Trail. What carries a body part (the bone it hangs from) counts in
 * all of them but the last, as it moves inside the actor. Zero-UI.
 */
public enum MotionFrame
{
    /** Everything (default). */
    WORLD("world", true, true, true),
    /** Everything but the travel of the actor. */
    FOLLOW_POSITION("follow_position", false, true, true),
    /** Only what moves inside the actor: limbs, animation, body parts. */
    FOLLOW_ROTATION("follow_rotation", false, false, true),
    /** Only what the form does from the place it hangs from. The same as the one before for the form of the actor. */
    OWN("own", false, false, false);

    public final String id;

    private final boolean travel;
    private final boolean turn;
    private final boolean carried;

    /** @return the option with that id, or {@link #WORLD} when it is unknown */
    public static MotionFrame fromId(String id)
    {
        for (MotionFrame frame : values())
        {
            if (frame.id.equals(id))
            {
                return frame;
            }
        }

        return WORLD;
    }

    MotionFrame(String id, boolean travel, boolean turn, boolean carried)
    {
        this.id = id;
        this.travel = travel;
        this.turn = turn;
        this.carried = carried;
    }

    /** @return where the form was in a sample, as seen from where the actor is in {@code now}, with only the motion that counts */
    public Matrix4f place(MotionSample sample, MotionSample now)
    {
        Matrix4f place = new Matrix4f();

        if (this.turn)
        {
            place.set(sample.actor());

            if (this.travel)
            {
                place.m30(place.m30() + (float) (sample.position().x - now.position().x));
                place.m31(place.m31() + (float) (sample.position().y - now.position().y));
                place.m32(place.m32() + (float) (sample.position().z - now.position().z));
            }
            else
            {
                place.setTranslation(0F, 0F, 0F);
            }
        }

        if (this.carried)
        {
            place.mul(sample.carrier());
        }

        return place.mul(sample.own());
    }
}
