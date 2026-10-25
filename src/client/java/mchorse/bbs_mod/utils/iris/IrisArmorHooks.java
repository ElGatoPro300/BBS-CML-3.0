package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.entities.IEntity;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.trim.ArmorTrim;

/**
 * Iris-optional entry points for the entity, item and trim ids of armor and
 * equipped items. Call sites go through this class and never through
 * {@link IrisEntityArmorContext}, so that one is only class-loaded when a
 * shader pack is active.
 */
public final class IrisArmorHooks
{
    private static final Scope NOOP = () ->
    {};

    private IrisArmorHooks()
    {}

    /** Marks {@code stack} worn by {@code entity} as the item being drawn until the scope is closed. */
    public static Scope beginEquippedItem(IEntity entity, ItemStack stack)
    {
        if (!BBSRendering.isIrisShadersEnabled())
        {
            return NOOP;
        }

        return IrisEntityArmorContext.beginEquippedItem(entity, stack);
    }

    /** Draws the trim with the id of its material until {@link #endTrim()}. */
    public static void beginTrim(ArmorTrim trim)
    {
        if (BBSRendering.isIrisShadersEnabled())
        {
            IrisEntityArmorContext.beginTrim(trim);
        }
    }

    public static void endTrim()
    {
        if (BBSRendering.isIrisShadersEnabled())
        {
            IrisEntityArmorContext.endTrim();
        }
    }

    @FunctionalInterface
    public interface Scope extends AutoCloseable
    {
        @Override
        void close();
    }
}
