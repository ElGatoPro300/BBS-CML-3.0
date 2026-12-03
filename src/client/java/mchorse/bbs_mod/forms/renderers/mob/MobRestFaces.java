package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.client.render.EntityPreviewRenderHelper;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.resources.Link;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

import java.util.List;

/**
 * The faces of a mob that show its main texture, as its own renderer draws a new one of it, in the space of its form. Overlays,
 * armor and held things have textures of their own and are left out.
 */
public final class MobRestFaces
{
    private MobRestFaces()
    {
    }

    /** @return the quads (see {@link MobFaceRecorder}), empty while there is no world or the mob cannot be drawn */
    @SuppressWarnings("unchecked")
    public static List<float[]> of(MobForm form)
    {
        MobFaceRecorder recorder = new MobFaceRecorder();

        if (Minecraft.getInstance().level == null)
        {
            return recorder.quads();
        }

        try
        {
            Entity entity = MobFormRenderer.createEntity(form);

            if (entity == null)
            {
                return recorder.quads();
            }

            Link[] main = {MobDefaultTextureResolver.primary(entity)};

            EntityPreviewRenderHelper.renderEntityTo(entity, new PoseStack(), 0F, LightTexture.FULL_BRIGHT, (RenderType layer) ->
            {
                Identifier texture = MobDefaultTextureResolver.entitySkinTexture(layer);

                if (texture == null || layer.pipeline().getPrimitiveTopology() != PrimitiveTopology.QUADS || !MobDefaultTextureResolver.isEntitySkinLayer(layer))
                {
                    return DiscardingVertexConsumer.INSTANCE;
                }

                Link link = new Link(texture.getNamespace(), texture.getPath());

                if (main[0] == null)
                {
                    main[0] = link;
                }

                return main[0].equals(link) ? recorder : DiscardingVertexConsumer.INSTANCE;
            });
        }
        catch (RuntimeException e)
        {
            e.printStackTrace();
        }

        return recorder.quads();
    }
}
