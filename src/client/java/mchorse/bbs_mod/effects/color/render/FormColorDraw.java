package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;

/** Captures animated effects and their root before a draw enters a transparency queue. */
public final class FormColorDraw
{
    private final ColorEffects effects;
    private final MatrixStack root = new MatrixStack();
    private final boolean picking;

    public FormColorDraw(ColorEffects effects, MatrixStack root, boolean picking)
    {
        this.effects = effects;
        this.root.peek().getPositionMatrix().set(root.peek().getPositionMatrix());
        this.root.peek().getNormalMatrix().set(root.peek().getNormalMatrix());
        this.picking = picking;
    }

    public void run(Runnable geometry)
    {
        try (CustomVertexConsumerProvider.ColorScope scope = FormUtilsClient.getProvider().colorEffects(this.effects, this.root, this.picking))
        {
            geometry.run();
        }
    }

    public void buffer(BufferBuilder.BuiltBuffer buffer)
    {
        FormColorBufferPass.render(buffer, this.effects, this.root, this.picking);
    }
}
