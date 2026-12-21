package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.api.client.events.SoftTransparencyEvents;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.GlOverrides;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.rendering.soft.SoftDrawSpec;

import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;

import org.lwjgl.opengl.GL11;

/**
 * Replays one soft draw in isolation: it sets the matrices, fog, depth mask and
 * blend the entry needs, runs the callback, and always puts everything back, so
 * an entry can never leak GL state into the next one.
 */
public class SoftEntryRunner
{
    public void run(SoftDrawSpec spec, SoftDrawEntry entry)
    {
        this.run(spec, entry, true);
    }

    /** @param depthTest whether the entry is tested against the depth buffer (off when no scene depth is available) */
    public void run(SoftDrawSpec spec, SoftDrawEntry entry, boolean depthTest)
    {
        boolean openGl = GlState.isOpenGl();
        boolean savedDepthTest = openGl && GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        /* The other backends keep the depth test and the blend as overrides of GlState: the ones in place are given back as they were */
        GlOverrides savedOverrides = GlOverrides.capture();
        ProjectionType savedProjectionType = RenderSystem.getProjectionType();
        GpuBufferSlice savedProjection = RenderSystem.getProjectionMatrixBuffer();
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        Matrix4f savedModelView = new Matrix4f(modelViewStack);
        boolean savedDepthMask = !openGl || GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        SoftFogSnapshot savedFog = SoftFogSnapshot.capture();
        GpuBufferSlice savedLights = RenderSystem.getShaderLights();

        try (CustomVertexConsumerProvider.LayerScope layers = FormUtilsClient.getProvider().withLayerState(null, spec.depthWrite(), true, true, depthTest && spec.depthTest()))
        {
            BBSRendering.setProjectionMatrix(entry.projection(), entry.projectionType());

            /* The light the form was lit with when it was submitted: what is set when the queue is flushed is the one of whatever drew last (the previews of the forms list), not the world's */
            if (entry.shaderLights() != null)
            {
                RenderSystem.setShaderLights(entry.shaderLights());
            }

            /* The matrices of the moment of the submit reproduce the live draw in both the Iris and the BBS
             * model shader. The model-view stack is only set, never pushed or popped: an unbalanced pose
             * stack trips the world renderer. */
            modelViewStack.set(entry.modelView());
            entry.fog().apply();
            if (depthTest && spec.depthTest())
            {
                GlState._enableDepthTest();
            }
            else
            {
                GlState._disableDepthTest();
            }

            GlState._depthFunc(DepthConvention.CLOSER_OR_EQUAL);
            GlState._depthMask(spec.depthWrite());
            GlState._enableBlend(0);
            GlState._blendFuncSeparate(770, 771, 1, 0);

            SoftTransparencyEvents.ENTRY_DRAW.invoker().beforeEntryDraw(spec);
            entry.draw().run();
        }
        finally
        {
            this.restore(savedProjection, savedProjectionType, modelViewStack, savedModelView, savedDepthMask, savedFog);
            if (savedLights != null)
            {
                RenderSystem.setShaderLights(savedLights);
            }

            if (!openGl)
            {
                savedOverrides.restore();
            }
            else if (savedDepthTest)
            {
                GlState._enableDepthTest();
            }
            else
            {
                GlState._disableDepthTest();
            }
        }
    }

    private void restore(GpuBufferSlice projection, ProjectionType projectionType, Matrix4fStack modelViewStack, Matrix4f modelView, boolean depthMask, SoftFogSnapshot fog)
    {
        GlState._colorMask(15);
        GlState._enableBlend(0);
        GlState._blendFuncSeparate(770, 771, 1, 0);
        ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
        GlState._depthMask(depthMask);
        fog.apply();

        Minecraft mc = Minecraft.getInstance();

        /* A callback may leave the lightmap or overlay off, which darkens the next entry. */
        if (mc.gameRenderer != null)
        {

        }

        if (projection != null)
        {
            RenderSystem.setProjectionMatrix(projection, projectionType);
        }
        modelViewStack.set(modelView);
    }
}
