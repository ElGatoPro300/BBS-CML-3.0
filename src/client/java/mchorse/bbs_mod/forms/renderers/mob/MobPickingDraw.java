package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.mixin.client.RenderLayerAccessor;

import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.texture.GlTexture;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL13;

/** Uses the picking pipeline while preserving each feature's alpha texture. */
public final class MobPickingDraw
{
    public static void draw(RenderLayer layer, BuiltBuffer buffer)
    {
        RenderSetup.Texture texture = ((RenderLayerAccessor) (Object) layer).bbs$getRenderSetup()
            .resolveTextures().get("Sampler0");

        if (texture != null && texture.textureView().texture() instanceof GlTexture glTexture)
        {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(glTexture.getGlId());
        }

        CustomVertexConsumerProvider.drawLayer(layer);
        HoleBatch.begin(layer, BBSShaders.getPickerModelsProgram(), true);

        try
        {
            ImmediateDraw.draw(buffer, BBSShaders.pickerModelsPipeline, BBSShaders.getPickerModelsProgram());
        }
        finally
        {
            HoleBatch.end();
        }
    }
}
