package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.thumbnails.FilmThumbnailCapture;
import mchorse.bbs_mod.film.thumbnails.FilmThumbnailCodec;
import mchorse.bbs_mod.forms.FormAssetCollector;
import mchorse.bbs_mod.forms.FormCategories;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.FramebufferPool;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureManager;
import mchorse.bbs_mod.graphics.texture.tween.TextureTweenManager;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Colors;

import org.lwjgl.opengl.GL11;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Bounded in-memory UI form previews with a persistent disk PNG fallback and paced per-frame baking.
 * Supports any static form tree (including saved user forms with body parts and MultiLinks),
 * keyed by identity + framebuffer size so 2x2 category cards and expanded drawer tiles never thrash.
 */
public final class ModelPreviewCache
{
    private static final int MAX_BAKES_PER_FRAME = 2;
    private static final int MAX_IMAGE_EDGE = 320;
    private static final int RECHECK_INTERVAL_FRAMES = 30;

    private static final class SlotKey
    {
        private final Form form;
        private final int fbWidth;
        private final int fbHeight;

        private SlotKey(Form form, int fbWidth, int fbHeight)
        {
            this.form = form;
            this.fbWidth = fbWidth;
            this.fbHeight = fbHeight;
        }

        @Override
        public boolean equals(Object obj)
        {
            if (this == obj)
            {
                return true;
            }

            if (!(obj instanceof SlotKey other))
            {
                return false;
            }

            return this.form == other.form && this.fbWidth == other.fbWidth && this.fbHeight == other.fbHeight;
        }

        @Override
        public int hashCode()
        {
            int result = System.identityHashCode(this.form);

            result = 31 * result + this.fbWidth;
            result = 31 * result + this.fbHeight;

            return result;
        }
    }

    private static final class Entry
    {
        private final BaseType data;
        private final Framebuffer framebuffer;
        private long categoryRevision;
        private int checkedFrame;

        private Entry(BaseType data, Framebuffer framebuffer, long categoryRevision, int checkedFrame)
        {
            this.data = data;
            this.framebuffer = framebuffer;
            this.categoryRevision = categoryRevision;
            this.checkedFrame = checkedFrame;
        }
    }

    private final Map<SlotKey, Entry> entries = new LinkedHashMap<>(64, 0.75F, true);
    private final FramebufferPool buffers = new FramebufferPool();
    private final PersistentModelPreviewCache persistent = new PersistentModelPreviewCache();

    private int baked;
    private int frameCounter;
    private long bytes;
    private boolean baking;

    public void beginFrame()
    {
        this.baked = 0;
        this.frameCounter += 1;
    }

    public boolean isBaking()
    {
        return this.baking;
    }

    public void render(Form form, UIContext context, int x1, int y1, int x2, int y2)
    {
        FormRenderer renderer = FormUtilsClient.getRenderer(form);

        if (renderer == null)
        {
            return;
        }

        if (!FormAssetCollector.isStaticPreviewCacheable(form))
        {
            renderer.renderUI(context, x1, y1, x2, y2);
            return;
        }

        int width = Math.max(1, x2 - x1);
        int height = Math.max(1, y2 - y1);
        int pixelScale = Math.max(1, Math.min(2, MAX_IMAGE_EDGE / Math.max(width, height)));
        int fbWidth = width * pixelScale;
        int fbHeight = height * pixelScale;
        SlotKey slot = new SlotKey(form, fbWidth, fbHeight);
        Entry entry = this.entries.get(slot);
        FormCategories categories = BBSModClient.getFormCategories();
        long categoryRevision = categories == null ? 0L : categories.getLastUpdate();

        if (entry != null)
        {
            boolean needsCheck = entry.categoryRevision != categoryRevision
                || this.frameCounter - entry.checkedFrame >= RECHECK_INTERVAL_FRAMES;

            if (!needsCheck)
            {
                this.draw(context, entry.framebuffer.getMainTexture(), x1, y1, width, height);
                renderer.renderUIBadges(context, x1, y1, x2, y2);
                return;
            }

            BaseType currentData = form.toData();

            if (entry.data.equals(currentData))
            {
                entry.categoryRevision = categoryRevision;
                entry.checkedFrame = this.frameCounter;
                this.draw(context, entry.framebuffer.getMainTexture(), x1, y1, width, height);
                renderer.renderUIBadges(context, x1, y1, x2, y2);
                return;
            }

            this.remove(slot);
            entry = null;
        }

        BaseType data = form.toData();
        String persistentKey = this.persistent.key(form, data, fbWidth, fbHeight);
        PersistentModelPreviewCache.Lookup lookup = this.persistent.lookup(persistentKey);

        if (lookup.status() == PersistentModelPreviewCache.Status.PENDING)
        {
            renderer.renderUIBadges(context, x1, y1, x2, y2);
            return;
        }

        if (lookup.status() == PersistentModelPreviewCache.Status.HIT && lookup.texture() != null)
        {
            this.draw(context, lookup.texture(), x1, y1, width, height);
            renderer.renderUIBadges(context, x1, y1, x2, y2);
            return;
        }

        if (!this.areAssetsReady(form))
        {
            renderer.renderUIBadges(context, x1, y1, x2, y2);
            return;
        }

        if (this.baked < MAX_BAKES_PER_FRAME)
        {
            this.baked += 1;

            Framebuffer framebuffer = this.buffers.get(fbWidth, fbHeight);

            context.batcher.flush();

            boolean openGl = GlState.isOpenGl();
            float[] clearColor = new float[4];

            if (openGl)
            {
                GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, clearColor);
            }

            try (RenderPassState state = new RenderPassState())
            {
                framebuffer.apply();
                GlState._disableScissorTest();
                if (openGl)
                {
                    GL11.glClearColor(0F, 0F, 0F, 0F);
                    GlState._depthMask(true);
                    GL11.glColorMask(true, true, true, true);
                }
                framebuffer.clear();
                /* Keep the existing UI projection and model matrices, cropping this card at pixelScale. */
                GlState._viewport(
                    -context.globalX(x1) * pixelScale,
                    -(context.menu.height - context.globalY(y2)) * pixelScale,
                    context.menu.width * pixelScale,
                    context.menu.height * pixelScale
                );

                this.baking = true;

                try
                {
                    BBSRendering.renderOffscreen(() -> renderer.renderUIPlain(context, x1, y1, x2, y2));
                }
                finally
                {
                    this.baking = false;
                    context.batcher.flush();
                }

                entry = new Entry(data, framebuffer, categoryRevision, this.frameCounter);
                this.entries.put(slot, entry);
                this.bytes += (long) fbWidth * fbHeight * 8L;
            }
            catch (RuntimeException | Error exception)
            {
                this.buffers.release(framebuffer);
                throw exception;
            }
            finally
            {
                if (openGl)
                {
                    GL11.glClearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3]);
                }
            }

            this.trim();

            if (persistentKey != null)
            {
                this.storePersistent(persistentKey, entry.framebuffer);
            }
        }

        if (entry != null)
        {
            this.draw(context, entry.framebuffer.getMainTexture(), x1, y1, width, height);
        }

        renderer.renderUIBadges(context, x1, y1, x2, y2);
    }

    private boolean areAssetsReady(Form form)
    {
        FormAssetCollector.FormAssets assets = FormAssetCollector.collect(form);
        ModelManager models = BBSModClient.getModels();
        TextureManager textures = BBSModClient.getTextures();

        for (String modelId : assets.modelIds())
        {
            ModelInstance instance = models.getModel(modelId);

            if (instance == null)
            {
                if (!models.isLoadedOrFailed(modelId))
                {
                    return false;
                }

                continue;
            }

            if (instance.model instanceof BOBJModel bobj && bobj.getVao() == null)
            {
                return false;
            }

            if (instance.texture != null && !this.isTextureReadyOrRequested(textures, instance.texture))
            {
                return false;
            }
        }

        for (Link link : assets.textureLinks())
        {
            if (!this.isTextureReadyOrRequested(textures, link))
            {
                return false;
            }
        }

        return true;
    }

    private boolean isTextureReadyOrRequested(TextureManager textures, Link link)
    {
        if (link == null || TextureTweenManager.isRuntimeLink(link))
        {
            return true;
        }

        if (link.source != null && link.source.startsWith("http"))
        {
            return true;
        }

        if (textures.isLoaded(link) || textures.isFailed(link))
        {
            return true;
        }

        textures.getTextureAsync(link);

        return false;
    }

    private void draw(UIContext context, Texture texture, int x, int y, int width, int height)
    {
        GlState._enableBlend(0);
        GlState._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        context.batcher.texturedBox(texture, Colors.WHITE, x, y, width, height, 0, texture.height, texture.width, 0);
        GlState._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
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

    private void remove(SlotKey slot)
    {
        Entry removed = this.entries.remove(slot);

        if (removed != null)
        {
            Texture texture = removed.framebuffer.getMainTexture();

            this.bytes -= (long) texture.width * texture.height * 8L;
            this.buffers.release(removed.framebuffer);
        }
    }

    private void trim()
    {
        while (this.entries.size() > 256 || this.bytes > 48L * 1024L * 1024L)
        {
            this.remove(this.entries.keySet().iterator().next());
        }
    }

    public void clear()
    {
        this.entries.clear();
        this.bytes = 0L;
        this.baked = 0;
        this.buffers.delete();
        this.persistent.clearMemory();
    }

    public int clearDisk()
    {
        this.clear();

        return this.persistent.clearDisk();
    }
}
