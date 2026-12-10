package mchorse.bbs_mod.modifiers.rope;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierLinks;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** The line of a fishing rod: a black thread from the tip of the rod to its bobber. */
public class FishingLineModifier extends RopeModifier
{
    public static final Link ID = Link.bbs("fishing_line");
    public static final String BOBBER_TEXTURE = "bobber_texture";
    /** The bobber of the game is half a block wide. */
    public static final float DEFAULT_BOBBER_SIZE = 0.5F;

    public final ValueBoolean bobberOrigin = new ValueBoolean("bobber_origin", false);
    public final ValueBoolean bobberDestination = new ValueBoolean("bobber_destination", true);
    public final ValueFloat bobberSize = new ValueFloat("bobber_size", DEFAULT_BOBBER_SIZE, 0F, 16F);
    public final ValueFloat bobberX = new ValueFloat("bobber_x", 0F);
    public final ValueFloat bobberY = new ValueFloat("bobber_y", 0F);
    public final ValueFloat bobberZ = new ValueFloat("bobber_z", 0F);
    /** Empty: the bobber of the game, with the resource packs that are on. */
    public final ValueLink bobberTexture = new ValueLink(BOBBER_TEXTURE, null);

    public FishingLineModifier()
    {
        super(RopeCurve.FISHING, RopeStyle.THREAD, new float[] {0F, 0F, 0F}, new float[] {0F, 0F, 0F});

        this.add(this.bobberOrigin);
        this.add(this.bobberDestination);
        this.add(this.bobberSize);
        this.add(this.bobberX);
        this.add(this.bobberY);
        this.add(this.bobberZ);
        this.add(this.bobberTexture);
    }

    @Override
    public Link getType()
    {
        return ID;
    }

    @Override
    protected RopeGrip grip()
    {
        return RopeGrip.ROD;
    }

    @Override
    protected BobberSettings bobbers(ModifierEnv env)
    {
        return new BobberSettings(
            this.keyedFlag(env, "bobber_origin", this.bobberOrigin.get()),
            this.keyedFlag(env, "bobber_destination", this.bobberDestination.get()),
            Math.max(0F, this.keyedFloat(env, "bobber_size", this.bobberSize.get())),
            this.keyedFloat(env, "bobber_x", this.bobberX.get()),
            this.keyedFloat(env, "bobber_y", this.bobberY.get()),
            this.keyedFloat(env, "bobber_z", this.bobberZ.get()),
            ModifierLinks.normalize(this.keyedLink(env, BOBBER_TEXTURE, this.bobberTexture.get()))
        );
    }
}
