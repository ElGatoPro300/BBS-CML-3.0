package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.rope.FishingLineModifier;
import mchorse.bbs_mod.modifiers.rope.LeashModifier;
import mchorse.bbs_mod.modifiers.rope.RopeAnchor;
import mchorse.bbs_mod.modifiers.rope.RopeDestination;
import mchorse.bbs_mod.modifiers.rope.RopeModifier;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;

/**
 * The ropes a take captures, as modifiers: one per destination on the form that holds it, found
 * again when the same rope comes back and switched on and off on its enabled track. Their ends are
 * the points of the game on both sides, so the film looks as the take did.
 */
public final class RopeCaptureWriter
{
    /** Two points closer than this are the same knot. */
    private static final double SAME_POINT = 0.01D;
    /** The tracks a take writes of a fishing line. */
    private static final List<String> LINE_TRACKS = List.of(
        "enabled", "hand", "destination_mode", "destination_replay", "point_x", "point_y", "point_z", "particle_state",
        "wake_direction", "wake_distance"
    );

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

    /**
     * The fishing line of the form that a take recorded, or {@code null}: the ones made by hand come with a random side
     * or a wake that winds, and are left alone.
     */
    public static FishingLineModifier findLine(Form form)
    {
        for (Modifier modifier : form.modifiers.getList())
        {
            if (modifier instanceof FishingLineModifier line && RopeAnchor.at(line.originAnchor.get()) == RopeAnchor.VANILLA
                && RopeAnchor.at(line.destinationAnchor.get()) == RopeAnchor.VANILLA && !line.wakeRandom.get() && line.wakeWiggle.get() == 0F)
            {
                return line;
            }
        }

        return null;
    }

    /**
     * Adds to the form the line of a take: the points of the game on both ends, and a wake that only follows its keys.
     */
    public static FishingLineModifier addLine(Form form)
    {
        FishingLineModifier line = new FishingLineModifier();

        line.originAnchor.set((float) RopeAnchor.VANILLA.ordinal());
        line.destinationAnchor.set((float) RopeAnchor.VANILLA.ordinal());
        line.destinationMode.set((float) RopeDestination.POINT.ordinal());
        line.wakeRandom.set(false);
        line.wakeWiggle.set(0F);
        line.castRod.set(true);

        line.configureForForm(form);
        form.modifiers.addModifier(line);

        return line;
    }

    /** Keys a number of a modifier at a tick; the caller opens the edit of the maps. */
    @SuppressWarnings("unchecked")
    public static void key(ModifierKeyframeMaps maps, Modifier modifier, String param, float tick, float value)
    {
        KeyframeChannel<Float> channel = (KeyframeChannel<Float>) maps.getOrCreate(
            ModifierKeyframePaths.path(modifier.instanceId.get(), param), KeyframeFactories.FLOAT);

        channel.insert(tick, value);
    }

    /** Keys a text of a modifier at a tick; the caller opens the edit of the maps. */
    @SuppressWarnings("unchecked")
    public static void keyText(ModifierKeyframeMaps maps, Modifier modifier, String param, float tick, String value)
    {
        KeyframeChannel<String> channel = (KeyframeChannel<String>) maps.getOrCreate(
            ModifierKeyframePaths.path(modifier.instanceId.get(), param), KeyframeFactories.STRING);

        channel.insert(tick, value);
    }

    /** Drops the keys of a line that say nothing, after a take keyed its tracks every tick. */
    public static void thin(ModifierKeyframeMaps maps, Modifier modifier)
    {
        for (String param : LINE_TRACKS)
        {
            KeyframeChannel<?> channel = maps.get(ModifierKeyframePaths.path(modifier.instanceId.get(), param));

            if (channel != null)
            {
                channel.simplify();
            }
        }
    }

    /**
     * Shows a rope that a take writes again: one that was hidden by its eye, or by the one of its folder, would keep
     * hiding what was just recorded.
     */
    public static void show(Modifier modifier)
    {
        modifier.muted.set(false);

        if (modifier.isMuted())
        {
            modifier.group.set("");
        }
    }

    /**
     * The form a player wears to record a replay: a copy with the ropes whose end is keyed hidden. The keys of the
     * replay are not applied to the player, so such a rope would go to the point it is stored with.
     */
    public static Form withoutKeyedRopes(Form form, ModifierKeyframeMaps maps)
    {
        Form copy = FormUtils.copy(form);

        if (copy != null)
        {
            hideKeyedRopes(copy, maps);
        }

        return copy;
    }

    private static void hideKeyedRopes(Form form, ModifierKeyframeMaps maps)
    {
        for (Modifier modifier : form.modifiers.getList())
        {
            if (modifier instanceof RopeModifier && (maps.get(ModifierKeyframePaths.path(modifier.instanceId.get(), "point_x")) != null
                || maps.get(ModifierKeyframePaths.path(modifier.instanceId.get(), "destination_replay")) != null))
            {
                modifier.muted.set(true);
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                hideKeyedRopes(part.getForm(), maps);
            }
        }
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
