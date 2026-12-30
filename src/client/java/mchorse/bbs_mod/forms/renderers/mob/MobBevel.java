package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.client.render.EntityPreviewRenderHelper;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.modifiers.bevel.BevelPlan;
import mchorse.bbs_mod.modifiers.bevel.EdgeAmount;
import mchorse.bbs_mod.modifiers.bevel.RoundingVertexConsumer;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;

import org.joml.Matrix4f;

import java.util.function.Consumer;

/** Rounds the edges of the cubes of a mob, and of what it wears, as much as its bones say. It is done to each cube as it is drawn, before its points are moved or sorted. Render thread only. */
public final class MobBevel
{
    private static Scope current;

    private record Scope(BevelPlan plan, Matrix4f root)
    {}

    private MobBevel()
    {}

    /**
     * Runs a draw of the mob with its edges rounded; the one before is put back after.
     *
     * @param plan {@code null} for sharp ones
     * @param root the stack of the form, before anything of the mob
     */
    public static void during(BevelPlan plan, Matrix4f root, Runnable draw)
    {
        Scope previous = current;

        current = plan == null ? null : new Scope(plan, new Matrix4f(root));

        try
        {
            draw.run();
        }
        finally
        {
            current = previous;
        }
    }

    /** Runs a draw of something that is not of the mob: what it holds. */
    public static void without(Runnable draw)
    {
        during(null, null, draw);
    }

    /** Draws what the mob holds with sharp edges. The queue of the mob is written while its edges are rounded, so it is drawn now instead of being left in it. */
    public static void item(OrderedRenderCommandQueue queue, Consumer<OrderedRenderCommandQueue> draw)
    {
        VertexConsumerProvider target = current == null ? null : EntityPreviewRenderHelper.getCurrentTarget();

        if (target == null)
        {
            draw.accept(queue);

            return;
        }

        without(() -> EntityPreviewRenderHelper.renderTo(target, draw));
    }

    /** @return how much the cubes of a part are rounded now, whatever is drawn, or {@code null} for nothing */
    public static EdgeAmount of(ModelPart part)
    {
        return current == null ? FormUtilsClient.getProvider().getRounding() : own(part);
    }

    private static EdgeAmount own(ModelPart part)
    {
        return EdgeAmount.of(current.plan.of(MobPoseRenderContext.limbOf(part)), current.plan.segments(), current.root);
    }

    /** @return what a cube of a part has to be written to, or {@code null} for the same as always */
    public static RoundingVertexConsumer wrap(ModelPart part, VertexConsumer consumer)
    {
        EdgeAmount amount = current == null ? null : own(part);

        return amount == null ? null : new RoundingVertexConsumer(consumer, amount);
    }
}
