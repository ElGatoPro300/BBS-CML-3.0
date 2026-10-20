package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparency;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.rendering.soft.SoftDrawSpec;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.function.Supplier;

/**
 * Sends the mesh of a soft (translucent) model form to the soft draw queue
 * instead of drawing it in the middle of the entity pass. The queue draws it
 * later, back to front, so a soft form no longer writes depth over opaque
 * geometry that is drawn after it.
 * <p>
 * Only cubic models are deferred: they can be put back into the exact pose of
 * the moment (several forms share one model instance, see
 * {@link ModelPoseSnapshot}). Other model kinds keep drawing live.
 */
public final class ModelFormSoftDraw
{
    private static final int TEXTURE_SLOTS = 12;

    /**
     * @param mesh builds the mesh draw, called only when the draw is queued so it can snapshot what the
     *             form states change; it is replayed later with the model in its pose of now
     * @return {@code true} if the draw was queued and must not be drawn live
     */
    public boolean tryDefer(ModelInstance model, MatrixStack stack, float alpha, boolean ui, boolean picking, Supplier<Runnable> mesh)
    {
        if (!(model.model instanceof Model cubic))
        {
            return false;
        }

        SoftTransparency soft = BBSModClient.getSoftTransparency();

        if (!soft.getGate().shouldDefer(alpha, ui, picking))
        {
            return false;
        }

        ModelPoseSnapshot pose = ModelPoseSnapshot.capture(cubic.getAllGroups());
        int[] textures = this.captureTextures();
        boolean culling = model.culling;
        SoftSortKey key = SoftSortKey.of(0D, this.eyeDistanceSq(stack));
        Runnable draw = mesh.get();

        soft.getQueue().submit(SoftDrawSpec.forAlpha(alpha, key), () -> pose.during(() -> this.replay(textures, culling, draw)));

        return true;
    }

    /** Squared distance from the camera to the draw root, in eye space (valid for both shader paths). */
    private double eyeDistanceSq(MatrixStack stack)
    {
        Matrix4f eye = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(stack.peek().getPositionMatrix());
        Vector3f position = eye.getTranslation(new Vector3f());

        return SoftSortKey.lengthSq(position.x, position.y, position.z);
    }

    private int[] captureTextures()
    {
        int[] textures = new int[TEXTURE_SLOTS];

        for (int i = 0; i < TEXTURE_SLOTS; i++)
        {
            textures[i] = RenderSystem.getShaderTexture(i);
        }

        return textures;
    }

    /** Sets back what the live path had set when it would have drawn: textures, culling, lightmap and overlay. */
    private void replay(int[] textures, boolean culling, Runnable mesh)
    {
        boolean previousCulling = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        for (int i = 0; i < textures.length; i++)
        {
            RenderSystem.setShaderTexture(i, textures[i]);
        }

        if (culling)
        {
            RenderSystem.enableCull();
        }
        else
        {
            RenderSystem.disableCull();
        }

        MinecraftClient.getInstance().gameRenderer.getLightmapTextureManager().enable();
        MinecraftClient.getInstance().gameRenderer.getOverlayTexture().setupOverlayColor();

        try
        {
            mesh.run();
        }
        finally
        {
            if (previousCulling)
            {
                RenderSystem.enableCull();
            }
            else
            {
                RenderSystem.disableCull();
            }
        }
    }
}
