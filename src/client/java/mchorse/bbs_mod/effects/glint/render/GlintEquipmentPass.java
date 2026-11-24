package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintLayer;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.model.LimbTarget;

import java.util.function.Predicate;

/**
 * The glint over what the limbs without geometry carry: held items, armor and the head item, which vanilla draws through
 * vertex consumers. With {@code geometry_only} off, each of those draws is run again with every layer it asks for
 * replaced by the glint layer (the vanilla glint layers of an enchanted stack are left out, so that glint is not drawn
 * twice and the glint of the modifier mixes with it): what comes out is the glint alone, over the geometry already
 * drawn. Every style is one such redraw, in stack order.
 *
 * <p>A form that is not fully opaque draws these through the soft queues, which this pass does not reach: it does
 * nothing there.</p>
 */
public final class GlintEquipmentPass
{
    /** Below this opacity the equipment is drawn by the soft queues. */
    private static final float OPAQUE = 0.999F;

    private GlintEquipmentPass()
    {}

    /**
     * @param noGeometry whether a bone has no geometry of its own (it only places what it carries); a layer of the Limb
     *                   scope reaches the equipment of the bones it names that have none
     * @param items      the draw of the held items (the item layers: scale 8)
     * @param armor      the draw of the armor and the elytra (the entity layers: scale 0.16)
     * @param head       the draw of the head item
     */
    public static void render(GlintTable table, float opacity, Predicate<String> noGeometry, Runnable items, Runnable armor, Runnable head)
    {
        if (table == null || opacity < OPAQUE || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        CustomVertexConsumerProvider provider = FormUtilsClient.getProvider();

        for (GlintLayer layer : table.layers())
        {
            if (!layer.style().isVisible() || layer.whole() && layer.geometryOnly())
            {
                continue;
            }

            /* The whole form with geometry only off reaches all the equipment; a layer of the Limb scope, the equipment of the
             * limbs it names that carry it without geometry (a limb with geometry already gets the glint on its own mesh) */
            Predicate<String> host = layer.whole() ? null : (bone) -> layer.limbs().contains(LimbTarget.boneId(bone)) && noGeometry.test(bone);

            GlintContext.run(layer.style(), host, () ->
            {
                GlintVanillaPass.redraw(provider, GlintFamily.ITEM, false, items);
                GlintVanillaPass.redraw(provider, GlintFamily.ENTITY, false, armor);
                GlintVanillaPass.redraw(provider, GlintFamily.ITEM, false, head);
            });
        }
    }
}
