package mchorse.bbs_mod.modifiers.wind;

import mchorse.bbs_mod.modifiers.geometry.GeometryContext;
import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryEffect;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.motion.MotionPath;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * A Wind with its parameters already read. Zero-UI.
 *
 * @param strength how much the end of a piece leans, in radians
 * @param height   from which part of a piece on it moves, 0 to 1
 * @param hangs    whether it is the top of the form what stays still
 * @param tick     the moment
 * @param limb     whether it is asked for a limb, and not for the whole form
 */
public record WindEffect(WindField field, float strength, float height, boolean hangs, float tick, boolean limb) implements GeometryEffect
{
    /** A shorter length (in the units of the root), or a smaller part of the wind, says nothing. */
    private static final float NOTHING = 1.0E-4F;
    /** How many sways later the end of a piece goes than its start. */
    private static final double DELAY = 0.2D;
    /** How much of the strength goes to the side. */
    private static final float SIDE = 0.25F;

    /** It only has to know where the form is in the world. */
    @Override
    public float motionWindow()
    {
        return 0F;
    }

    @Override
    public GeometryEffect of(String limb)
    {
        boolean chosen = !limb.equals(PieceReach.FORM) && !limb.equals(LimbTarget.SELF_SEGMENT);

        return chosen == this.limb ? this : new WindEffect(this.field, this.strength, this.height, this.hangs, this.tick, chosen);
    }

    @Override
    public GeometryDeform prepare(GeometryPiece piece, GeometryContext context)
    {
        MotionPath path = context.motion().present();
        Vector3f wind = path.fromWorld(new Vector3f((float) this.field.x(), 0F, (float) this.field.z()));

        if (wind == null || !(wind.length() > 0F))
        {
            return null;
        }

        Vector3f centre = piece.centre(new Vector3f());
        Vector3f joint = this.limb ? path.now(piece.top()).getTranslation(new Vector3f()) : new Vector3f();
        Vector3f axis = this.axis(centre, joint);
        /* A limb stays on its joint, also when it goes a little to the other side of it */
        float start = this.limb ? Math.max(piece.min(axis), joint.dot(axis)) : piece.min(axis);
        float whole = piece.max(axis) - start;
        float length = whole * (1F - this.height);

        wind.normalize();
        wind.fma(-wind.dot(axis), axis);

        /* What blows along the piece does not bend it */
        float strength = this.strength * piece.weight() * wind.length();

        if (!(length > NOTHING) || !(wind.length() > NOTHING) || !(strength > NOTHING))
        {
            return null;
        }

        Vector3f base = new Vector3f(centre).fma(start + whole * this.height - centre.dot(axis), axis);
        Vector3d place = path.place(joint);
        double sways = this.field.sways(this.tick, place);
        float leans = strength * this.field.gust(this.tick, place);

        if (!(leans > NOTHING))
        {
            return null;
        }

        WindBend bend = new WindBend(axis, wind.normalize(), base, length, (at, dest) ->
        {
            double then = sways - DELAY * at;

            dest.set(WindField.lean(then), WindField.side(then) * SIDE, 0F).mul(leans * at);
        });

        return context.mesh() ? bend : bend::nearest;
    }

    /** @return where the piece goes from what stays still */
    private Vector3f axis(Vector3f centre, Vector3f joint)
    {
        Vector3f axis = this.limb ? new Vector3f(centre).sub(joint) : new Vector3f();

        return axis.length() > NOTHING ? axis.normalize() : axis.set(0F, this.hangs && !this.limb ? -1F : 1F, 0F);
    }
}
