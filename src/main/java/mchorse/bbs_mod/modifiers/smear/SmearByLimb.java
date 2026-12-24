package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryContext;
import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryEffect;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;

import java.util.Map;

/**
 * A smear where some of the chosen limbs have values of their own.
 *
 * @param all   the one of the rest
 * @param limbs by the name of the limb that was chosen
 */
record SmearByLimb(SmearEffect all, Map<String, SmearEffect> limbs) implements GeometryEffect
{
    @Override
    public float motionWindow()
    {
        return this.all.motionWindow();
    }

    @Override
    public GeometryEffect of(String limb)
    {
        return this.limbs.getOrDefault(limb, this.all);
    }

    @Override
    public GeometryDeform prepare(GeometryPiece piece, GeometryContext context)
    {
        return this.all.prepare(piece, context);
    }
}
