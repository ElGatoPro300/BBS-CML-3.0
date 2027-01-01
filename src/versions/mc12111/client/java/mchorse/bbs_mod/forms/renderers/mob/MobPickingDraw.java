package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.mixin.client.RenderLayerAccessor;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.vertex.MeshData;

import org.lwjgl.opengl.GL13;

/** Uses the picking pipeline while preserving each feature's alpha texture. */
public final class MobPickingDraw
{
    public static void draw(RenderType layer, MeshData buffer)
    {
        RenderSetup.TextureAndSampler texture = ((RenderLayerAccessor) (Object) layer).bbs$getRenderSetup()
            .getTextures().get("Sampler0");

        if (texture != null && texture.textureView().texture() instanceof GlTexture glTexture)
        {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(glTexture.glId());
        }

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
