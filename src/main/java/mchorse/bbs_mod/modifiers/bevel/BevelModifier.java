package mchorse.bbs_mod.modifiers.bevel;

import mchorse.bbs_mod.forms.shape.ShapeSpec;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/** Rounds the edges of the boxes a form is made of, or the ones of some of its limbs. It gives other faces, before anything moves them. */
public class BevelModifier extends Modifier implements IBevelModifier
{
    public static final Link ID = Link.bbs("bevel");

    /** A box bigger than this takes no more, in pixels. */
    public static final float MAX_SIZE = 32F;

    /** How far from the edges it starts, in pixels. */
    public final ValueFloat size = new ValueFloat("size", 1F, 0F, MAX_SIZE);
    /** Faces from each side of an edge to its middle. Stored, not keyed: from one to the next there is nothing. */
    public final ValueInt segments = new ValueInt("segments", 2, 1, ShapeSpec.MAX_SEGMENTS);

    public BevelModifier()
    {
        this.add(this.size);
        this.add(this.segments);
    }

    @Override
    public Link getType()
    {
        return ID;
    }

    @Override
    public void contributeBevel(BevelTable table, String prefix, ModifierEnv env)
    {
        float size = this.strengthAt(env) * Math.min(MAX_SIZE, this.keyedFloat(env, "size", this.size.get()));

        if (size > 0F)
        {
            table.contribute(size, this.segments.get(), PieceReach.of(this, env, prefix, false));
        }
    }
}
