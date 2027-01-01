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

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.BlendFactor;

/**
 * Replays one soft draw in isolation: it sets the matrices, fog, depth mask and
 * blend the entry needs, runs the callback, and always puts everything back, so
 * an entry can never leak draw state into the next one.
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
        /* The depth test and the blend are overrides of GlState: the ones in place are given back as they were */
        GlOverrides savedOverrides = GlOverrides.capture();
        ProjectionType savedProjectionType = RenderSystem.getProjectionType();
        GpuBufferSlice savedProjection = RenderSystem.getProjectionMatrixBuffer();
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        Matrix4f savedModelView = new Matrix4f(modelViewStack);
        SoftFogSnapshot savedFog = SoftFogSnapshot.capture();
        GpuBufferSlice savedLights = RenderSystem.getShaderLights();

        try (CustomVertexConsumerProvider.LayerScope layers = FormUtilsClient.getProvider().withLayerState(null, spec.depthWrite(), true, true, depthTest && spec.depthTest());
             GlState.WriteScope writes = GlState.overrideWrites(spec.depthWrite(), null))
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
            GlState._enableBlend();
            GlState._blendFuncSeparate(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO);

            SoftTransparencyEvents.ENTRY_DRAW.invoker().beforeEntryDraw(spec);
            this.fade.during(spec.alpha(), entry.draw());
        }
        finally
        {
            try
            {
                this.restore(savedProjection, savedProjectionType, modelViewStack, savedModelView, savedFog);
                if (savedLights != null)
                {
                    RenderSystem.setShaderLights(savedLights);
                }

                savedOverrides.restore();
            }
            finally
            {
                entry.release();
            }
        }
    }

    private void restore(GpuBufferSlice projection, ProjectionType projectionType, Matrix4fStack modelViewStack, Matrix4f modelView, SoftFogSnapshot fog)
    {
        GlState._enableBlend();
        GlState._blendFuncSeparate(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO);
        ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
        fog.apply();

        /* A callback may leave the lightmap or overlay off, which darkens the next entry. */

        if (projection != null)
        {
            RenderSystem.setProjectionMatrix(projection, projectionType);
        }
        modelViewStack.set(modelView);
    }
}
