package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;

/** Captures animated effects and their root before a draw enters a transparency queue. */
public final class FormColorDraw
{
    private final ColorEffects effects;
    private final PoseStack root = new PoseStack();
    private final boolean picking;

    public FormColorDraw(ColorEffects effects, PoseStack root, boolean picking)
    {
        this.effects = effects;
        this.root.last().pose().set(root.last().pose());
        this.root.last().normal().set(root.last().normal());
        this.picking = picking;
    }

    public void run(Runnable geometry)
    {
        try (CustomVertexConsumerProvider.ColorScope scope = FormUtilsClient.getProvider().colorEffects(this.effects, this.root, this.picking))
        {
            geometry.run();
        }
    }

    public void buffer(MeshData buffer)
    {
        FormColorBufferPass.render(buffer, this.effects, this.root, this.picking);
    }
}
