package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.thumbnails.FilmThumbnailCapture;
import mchorse.bbs_mod.film.thumbnails.FilmThumbnailCodec;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.FramebufferPool;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Colors;

import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

import java.util.LinkedHashMap;
import java.util.Map;

/** Bounded in-memory previews with a persistent disk fallback and limited per-frame baking. */
public final class ModelPreviewCache
{
    private static final int MAX_BAKES_PER_FRAME = 2;

    private record Entry(ModelInstance model, BaseType data, Framebuffer framebuffer) {}
    private final Map<ModelForm, Entry> entries = new LinkedHashMap<>(32, 0.75F, true);
    private final FramebufferPool buffers = new FramebufferPool();
    private final PersistentModelPreviewCache persistent = new PersistentModelPreviewCache();
    private int baked;
    private long bytes;

    public void beginFrame()
    {
        this.baked = 0;
    }

    public void render(ModelForm form, UIContext context, int x1, int y1, int x2, int y2)
    {
        int width = Math.max(1, x2 - x1);
        int height = Math.max(1, y2 - y1);
        Entry entry = this.entries.get(form);
        BaseType data = form.toData();
        String persistentKey = null;

        if (entry != null && entry.data().equals(data) && entry.framebuffer().getMainTexture().width == width
            && entry.framebuffer().getMainTexture().height == height)
        {
            persistentKey = this.persistent.key(form, data, width, height);
            PersistentModelPreviewCache.Lookup lookup = this.persistent.lookup(persistentKey);
            if (lookup.status() == PersistentModelPreviewCache.Status.MISS)
            {
                this.storePersistent(persistentKey, entry.framebuffer());
            }
            this.draw(context, entry.framebuffer().getMainTexture(), x1, y1, width, height);
            return;
        }

        if (entry != null)
        {
            this.remove(form);
            entry = null;
        }

        persistentKey = this.persistent.key(form, data, width, height);
        PersistentModelPreviewCache.Lookup lookup = this.persistent.lookup(persistentKey);
        if (lookup.status() == PersistentModelPreviewCache.Status.PENDING) return;
        if (lookup.status() == PersistentModelPreviewCache.Status.HIT)
        {
            this.draw(context, lookup.texture(), x1, y1, width, height);
            return;
        }

        ModelInstance model = ModelFormRenderer.getModel(form);
        if (model == null || model.model instanceof BOBJModel bobj && bobj.getVao() == null) return;

        if (this.baked < MAX_BAKES_PER_FRAME && (entry == null || entry.model() != model || !entry.data().equals(data)
            || entry.framebuffer().getMainTexture().width != width || entry.framebuffer().getMainTexture().height != height))
        {
            this.baked += 1;
            if (entry != null) this.remove(form);
            Framebuffer framebuffer = this.buffers.get(width, height);
            context.batcher.flush();
            float[] clearColor = new float[4];
            GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, clearColor);
            try (RenderPassState state = new RenderPassState())
            {
                framebuffer.apply();
                GlStateManager._disableScissorTest();
                GL11.glClearColor(0F, 0F, 0F, 0F);
                GlStateManager._depthMask(true);
                GL11.glColorMask(true, true, true, true);
                framebuffer.clear();
                /* Keep the existing UI projection and model matrices, cropping just this card into its target. */
                GlStateManager._viewport(-context.globalX(x1), -(context.menu.height - context.globalY(y2)), context.menu.width, context.menu.height);
                try
                {
                    BBSRendering.renderOffscreen(() -> ((ModelFormRenderer) form.getRenderer()).renderUI(context, x1, y1, x2, y2));
                }
                finally
                {
                    /* UI labels are queued by the shared batcher; flush before restoring the screen framebuffer. */
                    context.batcher.flush();
                }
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
                GL11.glClearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3]);
            }
            this.trim();

            if (persistentKey != null)
            {
                this.storePersistent(persistentKey, entry.framebuffer());
            }
        }
        if (entry != null)
        {
            this.draw(context, entry.framebuffer().getMainTexture(), x1, y1, width, height);
        }
    }

    private void draw(UIContext context, Texture texture, int x, int y, int width, int height)
    {
        GlStateManager._enableBlend(0);
        GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        context.batcher.texturedBox(texture, Colors.WHITE, x, y, width, height, 0, texture.height, texture.width, 0);
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
    }

    private void storePersistent(String key, Framebuffer framebuffer)
    {
        try
        {
            FilmThumbnailCodec.ImageData image = FilmThumbnailCapture.read(framebuffer.getMainTexture());
            this.persistent.store(key, image.width(), image.height(), image.rgba());
        }
        catch (RuntimeException exception)
        {
            /* The in-memory preview remains usable if the optional disk capture fails. */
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
        this.persistent.clearMemory();
    }
}
