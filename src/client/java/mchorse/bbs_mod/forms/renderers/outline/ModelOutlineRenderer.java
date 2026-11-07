package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.models.scene.MaterialDrawSettings;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL20;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.function.Supplier;

/** GameRenderer-owned lifetime; a scope carries the root's style through all attached forms. */
public final class ModelOutlineRenderer implements AutoCloseable
{
    public interface Host
    {
        ModelOutlineRenderer bbs$getModelOutlines();
    }

    private final OutlineView world = new OutlineView();
    private final Deque<OutlineView> previews = new ArrayDeque<>();
    private final OutlineLayerCapture layers = new OutlineLayerCapture();
    private final long epoch = System.nanoTime();
    private Group active;
    private boolean worldFrame;
    private boolean capturing;
    private int targetDepth;

    public static ModelOutlineRenderer get()
    {
        return ((Host) MinecraftClient.getInstance().gameRenderer).bbs$getModelOutlines();
    }

    public void beginWorld()
    {
        this.world.reset();
        this.active = null;
        this.worldFrame = true;
    }

    public void finishWorld()
    {
        this.worldFrame = false;
        this.world.finish(this.seconds());
    }

    public Scope begin(Form form, boolean ui, boolean picking)
    {
        Group previous = this.active;
        boolean offscreen = BBSRendering.isRenderingOffscreen();

        if (picking || BBSRendering.isIrisShadowPass())
        {
            this.active = null;

            return new Scope(previous, null);
        }

        if (previous != null && previous.offscreen == offscreen)
        {
            return new Scope(previous, null);
        }

        this.active = null;

        if (!(form instanceof ModelForm model) || !model.outline.get()
            || model.outlineThickness.get() <= 0F || model.outlineColor.get().a <= 0F)
        {
            return new Scope(previous, null);
        }

        boolean inWorld = this.worldFrame && !ui && !offscreen && this.targetDepth == 0;
        OutlineView view = inWorld ? this.world : this.previews.pollFirst();

        if (view == null)
        {
            view = new OutlineView();
        }

        this.active = new Group(view, model, offscreen, inWorld);

        return new Scope(previous, inWorld ? null : view);
    }

    /** Captures nested forms in their own target, before its texture returns to the parent view. */
    public void renderTarget(Runnable render)
    {
        Group previous = this.active;

        this.active = null;
        this.targetDepth++;

        try
        {
            render.run();
        }
        finally
        {
            this.targetDepth--;
            this.active = previous;
        }
    }

    public void captureModel(ModelInstance model, MatrixStack stack, Color color, int light, int overlay, ShapeKeys keys)
    {
        this.captureModel(model, stack, color, light, overlay, keys, Map.of(), true);
    }

    public void captureModel(ModelInstance model, MatrixStack stack, Color color, int light, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials)
    {
        this.captureModel(model, stack, color, light, overlay, keys, textures, originalMaterials, MaterialDrawSettings.defaults());
    }

    public void captureModel(ModelInstance model, MatrixStack stack, Color color, int light, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials, MaterialDrawSettings materials)
    {
        this.capture(() ->
        {
            if (model.culling)
            {
                GlStateManager._enableCull();
            }
            else
            {
                GlStateManager._disableCull();
            }
            model.render(stack, BBSShaders::getOutlineMask, color, light, overlay, null, keys, textures, originalMaterials);
        });
    }

    public void captureLayer(BuiltBuffer buffer)
    {
        this.capture(() -> this.layers.draw(buffer, BBSShaders.getOutlineMask()));
    }

    public void captureLayer(Supplier<BuiltBuffer> geometry)
    {
        this.capture(() ->
        {
            try (BuiltBuffer buffer = geometry.get())
            {
                this.layers.draw(buffer, BBSShaders.getOutlineMask());
            }
        });
    }

    private void capture(Runnable draw)
    {
        if (this.active == null || this.capturing || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        this.capturing = true;

        try
        {
            this.active.view.capture(() ->
            {
                this.active.uniforms(BBSShaders.getOutlineMask());
                draw.run();
            });
        }
        finally
        {
            this.capturing = false;
        }
    }

    private float seconds()
    {
        return (float) ((System.nanoTime() - this.epoch) / 1_000_000_000D);
    }

    @Override
    public void close()
    {
        this.world.close();
        this.previews.forEach(OutlineView::close);
        this.previews.clear();
        this.layers.close();
    }

    public final class Scope implements AutoCloseable
    {
        private final Group previous;
        private final OutlineView local;

        private Scope(Group previous, OutlineView local)
        {
            this.previous = previous;
            this.local = local;
        }

        @Override
        public void close()
        {
            ModelOutlineRenderer.this.active = this.previous;

            if (this.local != null)
            {
                try
                {
                    this.local.finish(ModelOutlineRenderer.this.seconds());
                }
                finally
                {
                    ModelOutlineRenderer.this.previews.addFirst(this.local);
                }
            }
        }
    }

    private static final class Group
    {
        private final OutlineView view;
        private final boolean offscreen;
        private final Color color;
        private final int id;
        private final float thickness;
        private final float speed;
        private final float scale;
        private final float depthSampleRadius;

        private static float finite(float value, float fallback, float min, float max)
        {
            return Float.isFinite(value) ? Math.clamp(value, min, max) : fallback;
        }

        private Group(OutlineView view, ModelForm form, boolean offscreen, boolean inWorld)
        {
            this.view = view;
            this.offscreen = offscreen;
            this.color = form.outlineColor.get().copy();
            this.thickness = finite(form.outlineThickness.get(), 2F, 0F, 16F);
            this.speed = form.outlineRainbow.get() ? finite(form.outlineRainbowSpeed.get(), 1F, 0F, 10F) : -1F;
            this.scale = finite(form.outlineRainbowScale.get(), 1F, 0.1F, 10F);
            this.depthSampleRadius = inWorld && BBSRendering.isIrisShadersEnabled() ? 0.5F : 0F;
            this.id = view.addGroup(this.thickness, this.depthSampleRadius > 0F);
        }

        private void uniforms(ShaderProgram shader)
        {
            if (shader != null && shader.getGlRef() > 0)
            {
                BBSShaders.withProgram(shader, prog ->
                {
                    int colorLoc = GL20.glGetUniformLocation(prog.getGlRef(), "OutlineColor");
                    if (colorLoc != -1)
                    {
                        GL20.glUniform4f(colorLoc, this.color.r, this.color.g, this.color.b, this.color.a);
                    }
                    int depthLoc = GL20.glGetUniformLocation(prog.getGlRef(), "DepthSampleRadius");
                    if (depthLoc != -1)
                    {
                        GL20.glUniform1f(depthLoc, this.depthSampleRadius);
                    }
                    int styleLoc = GL20.glGetUniformLocation(prog.getGlRef(), "OutlineStyle");
                    if (styleLoc != -1)
                    {
                        GL20.glUniform4f(styleLoc, (float) this.id, this.thickness, this.speed, this.scale);
                    }
                });
            }
        }
    }
}
