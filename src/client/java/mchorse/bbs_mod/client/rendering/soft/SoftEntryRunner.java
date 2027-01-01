package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.api.client.events.SoftTransparencyEvents;
import mchorse.bbs_mod.rendering.soft.SoftDrawSpec;

import net.minecraft.client.MinecraftClient;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

/**
 * Replays one soft draw in isolation: it sets the matrices, fog, depth mask and
 * blend the entry needs, runs the callback, and always puts everything back, so
 * an entry can never leak GL state into the next one.
 */
public class SoftEntryRunner
{
    private final SoftFade fade;

    public SoftEntryRunner(SoftFade fade)
    {
        this.fade = fade;
    }

    public void run(SoftDrawSpec spec, SoftDrawEntry entry)
    {
        this.run(spec, entry, true);
    }

    /** @param depthTest whether the entry is tested against the depth buffer (off when no scene depth is available) */
    public void run(SoftDrawSpec spec, SoftDrawEntry entry, boolean depthTest)
    {
        boolean savedDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        ProjectionType savedProjectionType = RenderSystem.getProjectionType();
        Matrix4f savedProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        Matrix4f savedModelView = new Matrix4f(modelViewStack);
        boolean savedDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        SoftFogSnapshot savedFog = SoftFogSnapshot.capture();
        Vector3f savedLight0 = new Vector3f(RenderSystem.shaderLightDirections[0]);
        Vector3f savedLight1 = new Vector3f(RenderSystem.shaderLightDirections[1]);

        try
        {
            RenderSystem.setProjectionMatrix(entry.projection(), entry.projectionType());

            /* The light the form was lit with when it was submitted: what is set when the queue is flushed is the one of whatever drew last (the previews of the forms list), not the world's */
            RenderSystem.setShaderLights(entry.light0(), entry.light1());

            /* The matrices of the moment of the submit reproduce the live draw in both the Iris and the BBS
             * model shader. The model-view stack is only set, never pushed or popped: an unbalanced pose
             * stack trips the world renderer. */
            modelViewStack.set(entry.modelView());
            entry.fog().apply();
            if (depthTest && spec.depthTest())
            {
                RenderSystem.enableDepthTest();
            }
            else
            {
                RenderSystem.disableDepthTest();
            }

            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(spec.depthWrite());
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            SoftTransparencyEvents.ENTRY_DRAW.invoker().beforeEntryDraw(spec);
            this.fade.during(spec.alpha(), entry.draw());
        }
        finally
        {
            try
            {
                this.restore(savedProjection, savedProjectionType, modelViewStack, savedModelView, savedDepthMask, savedFog);
                RenderSystem.setShaderLights(savedLight0, savedLight1);

                if (savedDepthTest)
                {
                    RenderSystem.enableDepthTest();
                }
                else
                {
                    RenderSystem.disableDepthTest();
                }
            }
            finally
            {
                entry.release();
            }
        }
    }

    private void restore(Matrix4f projection, ProjectionType projectionType, Matrix4fStack modelViewStack, Matrix4f modelView, boolean depthMask, SoftFogSnapshot fog)
    {
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.depthMask(depthMask);
        fog.apply();

        MinecraftClient mc = MinecraftClient.getInstance();

        /* A callback may leave the lightmap or overlay off, which darkens the next entry. */
        if (mc.gameRenderer != null)
        {
            mc.gameRenderer.getLightmapTextureManager().enable();
            mc.gameRenderer.getOverlayTexture().setupOverlayColor();
        }

        RenderSystem.setProjectionMatrix(projection, projectionType);
        modelViewStack.set(modelView);
    }
}
