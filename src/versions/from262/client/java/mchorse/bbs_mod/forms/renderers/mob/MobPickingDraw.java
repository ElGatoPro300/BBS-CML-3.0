package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.LayerTextures;

import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.vertex.MeshData;

/** Uses the picking pipeline while preserving each feature's alpha texture. */
public final class MobPickingDraw
{
    public static void draw(RenderType layer, MeshData buffer)
    {
        LayerTextures.bindSampler0(layer);

        CustomVertexConsumerProvider.drawLayer(layer);
        HoleBatch.begin(layer, BBSPrograms.getPickerModelsProgram(), true);

        try
        {
            ImmediateDraw.draw(buffer, BBSShaders.pickerModelsPipeline, BBSPrograms.getPickerModelsProgram());
        }
        finally
        {
            HoleBatch.end();
        }
    }
}
