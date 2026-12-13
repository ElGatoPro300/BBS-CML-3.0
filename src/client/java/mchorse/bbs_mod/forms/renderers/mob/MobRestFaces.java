package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.pose.Pose;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;

import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The faces of a mob that show its main texture, as its own renderer draws a new one of it, in the space of its form. Overlays,
 * armor and held things have textures of their own and are left out.
 */
public final class MobRestFaces
{
    private MobRestFaces()
    {
    }

    /** The faces of a mob at rest, the bone of each, and where the bones stand, in the space of the form. */
    public record Rest(List<float[]> quads, List<String> bones, Map<String, Matrix4f> frames)
    {
    }

    /** @return the quads (see {@link MobFaceRecorder}), empty while there is no world or the mob cannot be drawn */
    public static List<float[]> of(MobForm form)
    {
        return recorded(form).quads();
    }

    /** @return the faces with the bone each belongs to and the frames of the bones, empty while there is no world or the mob cannot be drawn */
    @SuppressWarnings("unchecked")
    public static Rest recorded(MobForm form)
    {
        MobFaceRecorder recorder = new MobFaceRecorder();
        Map<String, Matrix4f> frames = new HashMap<>();

        if (MinecraftClient.getInstance().world == null)
        {
            return new Rest(recorder.quads(), recorder.bones(), frames);
        }

        MatrixCache matrices = new MatrixCache();
        boolean posed = false;

        try
        {
            Entity entity = MobFormRenderer.createEntity(form);

            if (entity == null)
            {
                return new Rest(recorder.quads(), recorder.bones(), frames);
            }

            EntityRenderer<Entity, EntityRenderState> renderer = (EntityRenderer<Entity, EntityRenderState>) MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(entity);
            EntityRenderState state = renderer.getAndUpdateRenderState(entity, 0F);
            Link[] main = {MobDefaultTextureResolver.primary(entity)};

            /* The bones are told where each part stands, and each quad the part it belongs to: an empty pose leaves the mob as it is */
            if (renderer instanceof LivingEntityRenderer<?, ?, ?> living)
            {
                MobPoseRenderContext.enter(new MobSkeleton(living.getModel()), new Pose(), new Pose(), matrices, "");
                posed = true;
            }

            MobFaceRecorder.tagging(true);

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
        finally
        {
            MobFaceRecorder.tagging(false);

            if (posed)
            {
                MobPoseRenderContext.exit();
            }
        }

        for (String key : matrices.keySet())
        {
            frames.put(key, new Matrix4f(matrices.get(key).matrix()));
        }

        return new Rest(recorder.quads(), recorder.bones(), frames);
    }
}
