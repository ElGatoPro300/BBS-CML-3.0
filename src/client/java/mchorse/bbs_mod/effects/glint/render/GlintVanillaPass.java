package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintLayer;
import mchorse.bbs_mod.modifiers.glint.GlintStyle;
import mchorse.bbs_mod.modifiers.glint.GlintTable;

import net.minecraft.client.renderer.rendertype.RenderType;

import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * The glint over the forms that vanilla draws through vertex consumers (Block, Item, Structure) and over the equipment of a
 * model. The form is drawn again with every layer it asks for replaced by the glint layer of {@link GlintLayers}, which is
 * the glint program of the game (a shader pack, any of them, replaces it by its own, so the glint of the pack shows as an
 * enchanted item's does there) with the matrix, strength and tint of the style; the vanilla glint layers of an enchanted
 * stack are left out, so that glint is not drawn twice and the one of the modifier mixes with it. Every layer of the
 * table that reaches the whole form is one such redraw, in stack order. Like vanilla, the glint reads the UV of the
 * model, has the vanilla blend and is lit as the pack lights it: {@code mapping}, {@code darkness}, {@code blend} and the
 * image of the modifier belong to the own program of a model.
 */
public final class GlintVanillaPass
{
    private GlintVanillaPass()
    {}

    /**
     * @param opacity the opacity the form is drawn with, which fades the glint
     * @param soft    whether the form writes no depth (it is drawn by the soft queues)
     * @param draw    draws the form again through the provider of {@link FormUtilsClient#getProvider()} and flushes it
     */
    public static void render(GlintTable table, float opacity, GlintFamily family, boolean soft, Runnable draw)
    {
        render(table, opacity, family, soft, GlintLayers::isVanillaGlint, draw);
    }

    /**
     * @param drop the layers whose vertices the redraw leaves out (the vanilla glint at least; an entity also drops its
     *             shadow, name tag and lines)
     */
    public static void render(GlintTable table, float opacity, GlintFamily family, boolean soft, Predicate<RenderType> drop, Runnable draw)
    {
        render(table, opacity, family, soft, drop, null, draw);
    }

    /**
     * @param limbs runs a draw restricted to the limbs a layer names, for a form that can tell its limbs apart (a mob); with {@code null} the
     *              layers that name limbs are left out
     */
    public static void render(GlintTable table, float opacity, GlintFamily family, boolean soft, Predicate<RenderType> drop, BiConsumer<Set<String>, Runnable> limbs, Runnable draw)
    {
        if (table == null || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        CustomVertexConsumerProvider provider = FormUtilsClient.getProvider();

        for (GlintLayer layer : table.layers())
        {
            GlintStyle faded = layer.style().faded(opacity);

            if (!faded.isVisible() || (!layer.whole() && limbs == null))
            {
                continue;
            }

            Runnable restricted = layer.whole() ? draw : () -> limbs.accept(layer.limbs(), draw);

            GlintContext.run(faded, () -> redraw(provider, family, soft, drop, restricted));
        }
    }

    /** Runs a draw of the provider with every layer it asks for replaced by the glint layer of a family. */
    public static void redraw(CustomVertexConsumerProvider provider, GlintFamily family, boolean soft, Runnable draw)
    {
        redraw(provider, family, soft, GlintLayers::isVanillaGlint, draw);
    }

    /** @param drop the layers whose vertices are left out */
    public static void redraw(CustomVertexConsumerProvider provider, GlintFamily family, boolean soft, Predicate<RenderType> drop, Runnable draw)
    {
        RenderType glint = GlintLayers.layerOf(family, soft);

        /* The state the first draw asked of each layer (a shader override, say) is not for the glint */
        CustomVertexConsumerProvider.clearRunnables();
        provider.setLayerSubstitute((layer) -> drop.test(layer) ? null : GlintLayers.isMasking() ? GlintLayers.maskedLayerOf(family, soft, layer) : glint);

        try
        {
            draw.run();
        }
        finally
        {
            provider.setLayerSubstitute(null);
        }
    }
}
