package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.modifiers.outline.OutlineStyle;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;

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
        return this.begin(form, ui, picking, 1F);
    }

    /** @param opacity the opacity the form is drawn with (a fading Trail copy): the outline fades with it and a hidden form has none */
    public Scope begin(Form form, boolean ui, boolean picking, float opacity)
    {
        Group previous = this.active;
        boolean offscreen = BBSRendering.isRenderingOffscreen();

        if (picking || BBSRendering.isIrisShadowPass())
        {
            this.active = null;

            return new Scope(previous, null);
        }

        /* An Outline modifier on this form: it takes over the forms below it, even inside an outlined root (nearest owner wins) */
        OutlineStyle own = OutlineModifiers.formStyle(form);
        boolean nested = previous != null && previous.offscreen == offscreen;

        if (nested && own == null)
        {
            return new Scope(previous, null);
        }

        this.active = null;

        OutlineStyle style = own != null ? own : propertyStyle(form);

        if (style != null)
        {
            style = style.withOpacity(opacity);
        }

        if (style == null || !style.isVisible())
        {
            return new Scope(previous, null);
        }

        boolean inWorld = this.worldFrame && !ui && !offscreen;
        OutlineView view;
        OutlineView local = null;

        if (nested)
        {
            view = previous.view;
        }
        else
        {
            view = inWorld ? this.world : this.previews.pollFirst();

            if (view == null)
            {
                view = new OutlineView();
            }

            local = inWorld ? null : view;
        }

        this.active = new Group(view, style, offscreen, inWorld);

        return new Scope(previous, local);
    }

    /** The style the outline properties of a model form give it (the form scope that the modifier replaces), or {@code null} when it is off. */
    private static OutlineStyle propertyStyle(Form form)
    {
        if (!(form instanceof ModelForm model) || !model.outline.get())
        {
            return null;
        }

        return OutlineStyle.of(
            model.outlineColor.get().getARGBColor(),
            model.outlineThickness.get(),
            model.outlineRainbow.get(),
            model.outlineRainbowSpeed.get(),
            model.outlineRainbowScale.get()
        );
    }

    public void captureModel(ModelInstance model, MatrixStack stack, Color color, int light, int overlay, ShapeKeys keys)
    {
        this.captureModel(model, stack, color, light, overlay, keys, Map.of(), true);
    }

    public void captureModel(ModelInstance model, MatrixStack stack, Color color, int light, int overlay, ShapeKeys keys, Map<String, Link> textures, boolean originalMaterials)
    {
        this.capture(() ->
        {
            if (model.culling)
            {
                RenderSystem.enableCull();
            }
            else
            {
                RenderSystem.disableCull();
            }
            model.render(stack, BBSShaders::getOutlineMask, color, light, overlay, null, keys, textures, originalMaterials);
        });
    }

    public void captureLayer(BuiltBuffer buffer)
    {
        this.capture(() -> this.layers.draw(buffer, BBSShaders.getOutlineMask()));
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

        private Group(OutlineView view, OutlineStyle style, boolean offscreen, boolean inWorld)
        {
            this.view = view;
            this.offscreen = offscreen;
            this.color = new Color().set(style.color());
            this.thickness = style.thickness();
            this.speed = style.rainbow() ? style.rainbowSpeed() : -1F;
            this.scale = style.rainbowScale();
            this.depthSampleRadius = inWorld && BBSRendering.isIrisShadersEnabled() ? 0.5F : 0F;
            this.id = view.addGroup(this.thickness, this.depthSampleRadius > 0F);
        }

        private void uniforms(ShaderProgram shader)
        {
            shader.getUniform("OutlineColor").set(this.color.r, this.color.g, this.color.b, this.color.a);
            shader.getUniform("OutlineStyle").set((float) this.id, this.thickness, this.speed, this.scale);
            shader.getUniform("DepthSampleRadius").set(this.depthSampleRadius);
        }
    }
}
