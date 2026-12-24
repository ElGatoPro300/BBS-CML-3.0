package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.RenderStateGuard;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparencyBrightness;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.trail.ItemTimeShift;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.utils.iris.IrisArmorHooks;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;

import org.joml.Vector3f;

import java.util.function.Consumer;

/**
 * Draws what a model form holds or wears on its head (an item, a block, a
 * skull): live when the form is opaque, and as one entry of the soft queue,
 * sorted by the distance of the item, when the form is soft. The item draws
 * (the item renderer, the skull renderer) keep their own render layers, so
 * the opacity reaches them through the color substitute of the provider, as it
 * does live; layers that ignore alpha (cutout) do not fade.
 *
 * <p>No shading does not apply: these draws use vanilla entity programs, which
 * would not be lit as intended after the shader pack composed the frame.</p>
 */
final class SoftItemDraw
{
    private SoftItemDraw()
    {}

    /**
     * @param stack the stack placed at the item; the body may move it freely
     * @param body  the whole draw, which sets up and undoes its own consumer state
     */
    static void run(IEntity target, ItemStack item, float alpha, boolean ui, MatrixStack stack, Consumer<MatrixStack> drawing)
    {
        /* The draw of a copy of a Trail may run after the copy is done: it keeps the delay of the items it was made with */
        Consumer<MatrixStack> body = SoftTransparencyBrightness.nesting(ItemTimeShift.carry(drawing));

        if (!SoftArmorPolicy.isVisible(alpha))
        {
            return;
        }

        if (SoftArmorPolicy.isSoft(alpha))
        {
            MatrixStack copy = SoftFlatDraw.copyOf(stack);
            CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
            /* The points of the item are moved when it is drawn, so its stack does not say where it is seen */
            GeometryStream stream = consumers.getStream();
            MatrixStack seen = SoftFlatDraw.copyOf(stack);

            if (stream != null)
            {
                seen.peek().getPositionMatrix().set(stream.follow(stack.peek().getPositionMatrix(), new Vector3f()));
            }

            if (SoftFlatDraw.tryDefer(alpha, ui, false, false, () -> SoftFlatDraw.eyeDistanceSq(seen), () -> consumers.deforming(stream, () -> replay(target, item, ui, copy, body))))
            {
                return;
            }
        }

        live(target, item, stack, body);
    }

    private static void replay(IEntity target, ItemStack item, boolean ui, MatrixStack stack, Consumer<MatrixStack> body)
    {
        try (RenderStateGuard guard = new RenderStateGuard())
        {
            if (!ui)
            {
                BBSRendering.setupMatchingWorldDiffuseLighting();
            }

            live(target, item, stack, body);
        }
    }

    /** Skulls do not go through the item renderer, so the ids Iris would take from it are set here. */
    private static void live(IEntity target, ItemStack item, MatrixStack stack, Consumer<MatrixStack> body)
    {
        try (IrisArmorHooks.Scope ignored = IrisArmorHooks.beginEquippedItem(target, item))
        {
            body.accept(stack);
        }
    }
}
