package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.FramebufferPool;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Colors;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.LinkedHashMap;
import java.util.Map;

/** At most one new model card per rendered frame; instance-owned, bounded and invalidated with resources. */
public final class ModelPreviewCache
{
    private record Entry(ModelInstance model, BaseType data, Framebuffer framebuffer) {}
    private final Map<ModelForm, Entry> entries = new LinkedHashMap<>(32, 0.75F, true);
    private final FramebufferPool buffers = new FramebufferPool();
    private boolean baked;
    private long bytes;

    public void beginFrame()
    {
        this.baked = false;
    }

    public void render(ModelForm form, UIContext context, int x1, int y1, int x2, int y2)
    {
        ModelInstance model = ModelFormRenderer.getModel(form);
        if (model == null || model.model instanceof BOBJModel bobj && bobj.getVao() == null) return;
        int width = Math.max(1, x2 - x1);
        int height = Math.max(1, y2 - y1);
        Entry entry = this.entries.get(form);
        BaseType data = form.toData();
        if (!this.baked && (entry == null || entry.model() != model || !entry.data().equals(data)
            || entry.framebuffer().getMainTexture().width != width || entry.framebuffer().getMainTexture().height != height))
        {
            this.baked = true;
            if (entry != null) this.remove(form);
            Framebuffer framebuffer = this.buffers.get(width, height);
            context.batcher.flush();
            float[] clearColor = new float[4];
            GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, clearColor);
            try (RenderPassState state = new RenderPassState())
            {
                framebuffer.apply();
                RenderSystem.disableScissor();
                RenderSystem.clearColor(0F, 0F, 0F, 0F);
                RenderSystem.depthMask(true);
                RenderSystem.colorMask(true, true, true, true);
                framebuffer.clear();
                /* Keep the existing UI projection and model matrices, cropping just this card into its target. */
                RenderSystem.viewport(-context.globalX(x1), -(context.menu.height - context.globalY(y2)), context.menu.width, context.menu.height);
                BBSRendering.renderOffscreen(() -> ((ModelFormRenderer) form.getRenderer()).renderUI(context, x1, y1, x2, y2));
                entry = new Entry(model, data, framebuffer);
                this.entries.put(form, entry);
                this.bytes += (long) width * height * 8L;
            }
            catch (RuntimeException | Error exception)
            {
                this.buffers.release(framebuffer);
                throw exception;
            }
            finally
            {
                RenderSystem.clearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3]);
            }
            this.trim();
        }
        if (entry != null)
        {
            Texture texture = entry.framebuffer().getMainTexture();
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            context.batcher.texturedBox(texture, Colors.WHITE, x1, y1, width, height, 0, texture.height, texture.width, 0);
            RenderSystem.defaultBlendFunc();
        }
    }

    private void remove(ModelForm form)
    {
        Entry removed = this.entries.remove(form);
        if (removed != null)
        {
            Texture texture = removed.framebuffer().getMainTexture();
            this.bytes -= (long) texture.width * texture.height * 8L;
            this.buffers.release(removed.framebuffer());
        }
    }

    private void trim()
    {
        while (this.entries.size() > 256 || this.bytes > 32L * 1024L * 1024L)
        {
            this.remove(this.entries.keySet().iterator().next());
        }
    }

    public void clear()
    {
        this.entries.clear();
        this.bytes = 0L;
        this.buffers.delete();
    }
}
