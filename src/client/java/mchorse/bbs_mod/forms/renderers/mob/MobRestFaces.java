package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.pose.Pose;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;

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

        if (Minecraft.getInstance().level == null)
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

            EntityRenderer<Entity, EntityRenderState> renderer = (EntityRenderer<Entity, EntityRenderState>) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
            EntityRenderState state = renderer.createRenderState(entity, 0F);
            Link[] main = {MobDefaultTextureResolver.primary(entity)};

            /* The bones are told where each part stands, and each quad the part it belongs to: an empty pose leaves the mob as it is */
            if (renderer instanceof LivingEntityRenderer<?, ?, ?> living)
            {
                MobPoseRenderContext.enter(new MobSkeleton(living.getModel()), new Pose(), new Pose(), matrices, "");
                posed = true;
            }

            MobFaceRecorder.tagging(true);

            renderer.render(state, new PoseStack(), (RenderType layer) ->
            {
                ResourceLocation texture = MobDefaultTextureResolver.entitySkinTexture(layer);

                if (texture == null || layer.mode() != VertexFormat.Mode.QUADS || !MobDefaultTextureResolver.isEntitySkinLayer(layer))
                {
                    return DiscardingVertexConsumer.create();
                }

                Link link = new Link(texture.getNamespace(), texture.getPath());

                if (main[0] == null)
                {
                    main[0] = link;
                }

                return main[0].equals(link) ? recorder : DiscardingVertexConsumer.create();
            }, LightTexture.FULL_BRIGHT);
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
