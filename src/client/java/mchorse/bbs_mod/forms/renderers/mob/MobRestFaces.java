package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.resources.Link;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;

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

        if (MinecraftClient.getInstance().world == null)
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

            EntityRenderer<Entity, EntityRenderState> renderer = (EntityRenderer<Entity, EntityRenderState>) MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(entity);
            EntityRenderState state = renderer.getAndUpdateRenderState(entity, 0F);
            Link[] main = {MobDefaultTextureResolver.primary(entity)};

            renderer.render(state, new MatrixStack(), (RenderLayer layer) ->
            {
                Identifier texture = MobDefaultTextureResolver.entitySkinTexture(layer);

                if (texture == null || layer.getDrawMode() != VertexFormat.DrawMode.QUADS || !MobDefaultTextureResolver.isEntitySkinLayer(layer))
                {
                    return DiscardingVertexConsumer.INSTANCE;
                }

                Link link = new Link(texture.getNamespace(), texture.getPath());

                if (main[0] == null)
                {
                    main[0] = link;
                }

                return main[0].equals(link) ? recorder : DiscardingVertexConsumer.INSTANCE;
            }, LightmapTextureManager.MAX_LIGHT_COORDINATE);
        }
        catch (RuntimeException e)
        {
            e.printStackTrace();
        }

        return recorder.quads();
    }
}
