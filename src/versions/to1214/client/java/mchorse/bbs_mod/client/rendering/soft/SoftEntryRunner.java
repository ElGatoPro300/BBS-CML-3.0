package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.api.client.events.SoftTransparencyEvents;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.DrawLook;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.platform.ModelViews;
import mchorse.bbs_mod.platform.ProjectionKind;
import mchorse.bbs_mod.platform.ShaderFog;
import mchorse.bbs_mod.rendering.soft.SoftDrawSpec;

import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;
import org.joml.Vector3f;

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
        ProjectionKind savedKind = ProjectionKind.current();
        Matrix4f savedProjection = new Matrix4f(DrawLook.getProjection());
        Matrix4f savedModelView = new Matrix4f(ModelViews.get());
        boolean savedDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        ShaderFog savedFog = ShaderFog.capture();
        Vector3f savedLight0 = new Vector3f(DrawLook.getLights()[0]);
        Vector3f savedLight1 = new Vector3f(DrawLook.getLights()[1]);

        try
        {
            entry.kind().set(entry.projection());

            /* The light the form was lit with when it was submitted: what is set when the queue is flushed is the one of whatever drew last (the previews of the forms list), not the world's */
            DrawLook.setLights(entry.light0(), entry.light1());

            /* The matrices of the moment of the submit reproduce the live draw in both the Iris and the BBS
             * model shader. The model-view stack is only set, never pushed or popped: an unbalanced pose
             * stack trips the world renderer. */
            ModelViews.set(entry.modelView());
            ModelViews.apply();
            entry.fog().apply();
            if (depthTest && spec.depthTest())
            {
                GlState.enableDepthTest();
            }
            else
            {
                GlState.disableDepthTest();
            }

            DepthConvention.depthCloserOrEqual();
            GlState.depthMask(spec.depthWrite());
            GlState.enableBlend();
            GlState.defaultBlendFunc();

            SoftTransparencyEvents.ENTRY_DRAW.invoker().beforeEntryDraw(spec);
            this.fade.during(spec.alpha(), entry.draw());
        }
        finally
        {
            try
            {
                this.restore(savedProjection, savedKind, savedModelView, savedDepthMask, savedFog);
                DrawLook.setLights(savedLight0, savedLight1);

                if (savedDepthTest)
                {
                    GlState.enableDepthTest();
                }
                else
                {
                    GlState.disableDepthTest();
                }
            }
            finally
            {
                entry.release();
            }
        }
    }

    private void restore(Matrix4f projection, ProjectionKind kind, Matrix4f modelView, boolean depthMask, ShaderFog fog)
    {
        GlState.colorMask(true, true, true, true);
        GlState.enableBlend();
        GlState.defaultBlendFunc();
        DrawLook.setColor(1F, 1F, 1F, 1F);
        GlState.depthMask(depthMask);
        fog.apply();

        Minecraft mc = Minecraft.getInstance();

        /* A callback may leave the lightmap or overlay off, which darkens the next entry. */
        if (mc.gameRenderer != null)
        {
            mc.gameRenderer.lightTexture().turnOnLightLayer();
            mc.gameRenderer.overlayTexture().setupOverlayColor();
        }

        kind.set(projection);
        ModelViews.set(modelView);
        ModelViews.apply();
    }
}
