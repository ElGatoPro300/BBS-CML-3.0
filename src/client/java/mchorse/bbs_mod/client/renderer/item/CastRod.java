package mchorse.bbs_mod.client.renderer.item;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierFrameTables;
import mchorse.bbs_mod.modifiers.rope.RopeGrip;
import mchorse.bbs_mod.modifiers.rope.RopeHand;
import mchorse.bbs_mod.modifiers.rope.RopeTable;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.FishingRodItem;
import net.minecraft.item.ItemStack;

import java.util.List;
import java.util.Map;

/**
 * Whether the rod being drawn has its line out. The game asks the player that holds it for its
 * bobber, which the ones of a film do not have: there it is the Fishing line of the form that says
 * so, and it is handed over here for the draw of the item. Render thread only.
 */
public final class CastRod
{
    private static boolean active;

    private CastRod()
    {}

    /** @return whether the item is a rod whose line is out of that hand */
    public static boolean of(Form form, ItemStack stack, RopeHand hand)
    {
        return stack.getItem() instanceof FishingRodItem && hasLine(form, hand);
    }

    /**
     * Whether a rod of the player who watches is cast by the line of the replay they play: the game draws their hand,
     * and asks them for a bobber that the take left off.
     *
     * @param holder who the game draws the item for
     */
    public static boolean ofPlayedReplay(LivingEntity holder, ItemStack stack)
    {
        if (holder == null || holder != MinecraftClient.getInstance().player)
        {
            return false;
        }

        /* As the game: the rod of the off hand is the cast one only without a rod in the main one */
        boolean mainRod = holder.getMainHandStack().getItem() instanceof FishingRodItem;

        if (mainRod && stack == holder.getOffHandStack())
        {
            return false;
        }

        for (BaseFilmController controller : BBSModClient.getFilms().getControllers())
        {
            Map<String, Integer> actors = controller.getActors();

            if (actors == null)
            {
                continue;
            }

            List<Replay> replays = controller.film.replays.getList();

            for (int i = 0; i < replays.size(); i++)
            {
                Replay replay = replays.get(i);
                Integer id = actors.get(replay.getId());
                IEntity entity = controller.getEntities().get(i);

                if (replay.enabled.get() && replay.fp.get() && id != null && id == holder.getId() && entity != null
                    && hasLine(entity.getForm(), mainRod ? RopeHand.MAIN : RopeHand.OFF))
                {
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * @param hand the hand the line has to be of, {@code null} for any
     * @return whether the form, or a part of it, has a fishing line on
     */
    public static boolean hasLine(Form form, RopeHand hand)
    {
        if (form == null || !form.visible.get())
        {
            return false;
        }

        RopeTable table = ModifierFrameTables.of(form).rope();

        if (table != null)
        {
            for (RopeTable.Entry entry : table.entries())
            {
                if (entry.settings().grip() == RopeGrip.ROD && (hand == null || entry.settings().hand() == hand))
                {
                    return true;
                }
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (hasLine(part.getForm(), hand))
            {
                return true;
            }
        }

        return false;
    }

    /** Draws with the rods shown cast, if {@code cast}; what is drawn inside another keeps what that one says. */
    public static void during(boolean cast, Runnable draw)
    {
        boolean before = active;

        active = before || cast;

        try
        {
            draw.run();
        }
        finally
        {
            active = before;
        }
    }

    public static boolean isActive()
    {
        return active;
    }
}
