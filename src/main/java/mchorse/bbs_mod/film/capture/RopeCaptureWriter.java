package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.rope.LeashModifier;
import mchorse.bbs_mod.modifiers.rope.RopeAnchor;
import mchorse.bbs_mod.modifiers.rope.RopeDestination;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * The ropes a take captures, as modifiers: one per destination on the form that holds it, found
 * again when the same rope comes back and switched on and off on its enabled track. Their ends are
 * the points of the game on both sides, so the film looks as the take did.
 */
public final class RopeCaptureWriter
{
    /** Two points closer than this are the same knot. */
    private static final double SAME_POINT = 0.01D;

    private RopeCaptureWriter()
    {}

    /** The leash of the form that goes to the replay with that uid, or {@code null}. */
    public static LeashModifier findToReplay(Form form, String uid)
    {
        for (Modifier modifier : form.modifiers.getList())
        {
            if (modifier instanceof LeashModifier leash && RopeDestination.at(leash.destinationMode.get()) == RopeDestination.ENTITY
                && uid.equals(leash.destinationReplay.get()))
            {
                return leash;
            }
        }

        return null;
    }

    /** The leash of the form that goes to that point of the world, or {@code null}. */
    public static LeashModifier findToPoint(Form form, double x, double y, double z)
    {
        for (Modifier modifier : form.modifiers.getList())
        {
            if (modifier instanceof LeashModifier leash && RopeDestination.at(leash.destinationMode.get()) == RopeDestination.POINT
                && !leash.relative.get() && Math.abs(leash.pointX.get() - x) < SAME_POINT
                && Math.abs(leash.pointY.get() - y) < SAME_POINT && Math.abs(leash.pointZ.get() - z) < SAME_POINT)
            {
                return leash;
            }
        }

        return null;
    }

    /** Adds to the form a leash that goes to the replay with that uid. */
    public static LeashModifier addToReplay(Form form, String uid)
    {
        LeashModifier leash = create();

        leash.destinationMode.set((float) RopeDestination.ENTITY.ordinal());
        leash.destinationReplay.set(uid);

        return add(form, leash);
    }

    /**
     * Adds to the form a leash that goes to that point of the world. {@code originX} to {@code originZ} move its start:
     * a mob tied to a fence is the one led, and the game ties it at another point than the one it would hold with.
     */
    public static LeashModifier addToPoint(Form form, double x, double y, double z, float originX, float originY, float originZ)
    {
        LeashModifier leash = create();

        leash.destinationMode.set((float) RopeDestination.POINT.ordinal());
        leash.pointX.set((float) x);
        leash.pointY.set((float) y);
        leash.pointZ.set((float) z);
        leash.originX.set(originX);
        leash.originY.set(originY);
        leash.originZ.set(originZ);

        return add(form, leash);
    }

    /** Keys the modifier on or off from the tick. */
    @SuppressWarnings("unchecked")
    public static void turn(ModifierKeyframeMaps maps, Modifier modifier, float tick, boolean on)
    {
        String path = ModifierKeyframePaths.path(modifier.instanceId.get(), "enabled");

        BaseValue.edit(maps, (value) ->
        {
            KeyframeChannel<Boolean> channel = (KeyframeChannel<Boolean>) value.getOrCreate(path, KeyframeFactories.BOOLEAN);

            channel.insert(tick, on);
        });
    }

    private static LeashModifier create()
    {
        LeashModifier leash = new LeashModifier();

        leash.originAnchor.set((float) RopeAnchor.VANILLA.ordinal());
        leash.destinationAnchor.set((float) RopeAnchor.VANILLA.ordinal());

        return leash;
    }

    private static LeashModifier add(Form form, LeashModifier leash)
    {
        leash.configureForForm(form);
        form.modifiers.addModifier(leash);

        return leash;
    }
}
