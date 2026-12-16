package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.PixelReadScope;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.RenderTypeDrawScissor;
import mchorse.bbs_mod.graphics.Renderbuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.Pair;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.GpuFence;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;

public class StencilFormFramebuffer
{
    private static Framebuffer activePickTarget;

    private Framebuffer framebuffer;
    private RenderPassState previousState;

    private int index;
    private Map<Integer, Pair<Form, String>> indexMap = new HashMap<>();

    public static void rebindActive()
    {
        if (activePickTarget != null)
        {
            activePickTarget.apply();
        }
    }

    public static boolean isPickPassActive()
    {
        return activePickTarget != null;
    }

    /** Keeps nested vanilla draws inside the current form's picking capture. */
    public static void withTarget(Framebuffer target, Runnable render)
    {
        Framebuffer previous = activePickTarget;
        activePickTarget = target;
        try
        {
            render.run();
        }
        finally
        {
            activePickTarget = previous;
        }
    }

    /** Reused readback buffer for the tolerance region pick (grows as needed). */
    private FloatBuffer pickBuffer;

    public Framebuffer getFramebuffer()
    {
        return this.framebuffer;
    }

    /**
     * Draw the stencil buffer over the area with the picked form lit up: the preview shader is
     * told which index it is looking for and what colour to paint it, and the buffer is drawn
     * flipped, the way it was rendered.
     */
    public void renderPreview(UIContext context, Area area)
    {
        this.renderPreview(context, area, this.getIndex());
    }

    /** Same, lighting up {@code index} instead of what is under the cursor — a host pointing at a bone from a list. */
    public void renderPreview(UIContext context, Area area, int index)
    {
        this.renderPreview(context, area, index, BBSSettings.modelPickingColor.get());
    }

    /** A caller may override the model tint, for example for whole-actor Alt picking. */
    public void renderPreview(UIContext context, Area area, int index, int color)
    {
        Texture texture = this.getFramebuffer().getMainTexture();

        if (texture != null && texture.isValid())
        {
            int tint = index < StencilMap.OBJECT_OFFSET ? BBSSettings.stencilHighlightColor.get() : color;

            context.batcher.drawPickerPreview(texture, index, tint, area.x, area.y, area.w, area.h);
        }
    }

    public int getIndex()
    {
        return this.index;
    }

    public Pair<Form, String> getPicked()
    {
        return this.indexMap.get(this.index);
    }

    /** The id the last pass drew {@code bone} of {@code form} with, or 0 when it wasn't drawn. */
    public int indexOf(Form form, String bone)
    {
        for (Map.Entry<Integer, Pair<Form, String>> entry : this.indexMap.entrySet())
        {
            Pair<Form, String> pair = entry.getValue();

            if (pair.a == form && pair.b.equals(bone))
            {
                return entry.getKey();
            }
        }

        return 0;
    }

    public void setup(Link id)
    {
        if (this.framebuffer != null)
        {
            return;
        }

        try (RenderPassState state = new RenderPassState())
        {
            this.framebuffer = BBSModClient.getFramebuffers().getFramebuffer(id, (framebuffer) ->
            {
                Texture texture = new Texture();

                texture.setSize(2, 2);
                texture.setFilter(GL11.GL_NEAREST);
                texture.setWrap(GL13.GL_CLAMP_TO_EDGE);

                Renderbuffer renderbuffer = new Renderbuffer();

                renderbuffer.resize(2, 2);

                framebuffer.deleteTextures().attach(texture, GL30.GL_COLOR_ATTACHMENT0);
                framebuffer.attach(renderbuffer);
                framebuffer.unbind();
            });
        }
    }

    public void resizeGUI(int w, int h)
    {
        float scale = BBSModClient.getGUIScale();

        this.resize(Math.round(w * scale), Math.round(h * scale));
    }

    public void resize(int w, int h)
    {
        if (this.framebuffer != null)
        {
            try (RenderPassState state = new RenderPassState())
            {
                this.framebuffer.resize(w, h);
            }
        }
    }

    public void apply()
    {
        if (this.previousState == null)
        {
            this.previousState = new RenderPassState();
        }
        activePickTarget = this.framebuffer;
        GlState._disableBlend(0);
        GlState._disableScissorTest();
        RenderTypeDrawScissor.disable();
        BBSRendering.colorMask(true, true, true, true);
        /* Picking must resolve the nearest surface even when entered from the GUI. */
        GlState._enableDepthTest();
        GlState._depthFunc(DepthConvention.CLOSER_OR_EQUAL);
        GlState._depthMask(true);
        this.framebuffer.apply();
        if (GlState.isOpenGl())
        {
            GL30.glClearBufferfv(GL30.GL_COLOR, 0, new float[] {0F, 0F, 0F, 0F});
            DepthConvention.clearDepthAttachment();
        }
        else
        {
            DepthConvention.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        }
    }

    public void bindForPick()
    {
        if (this.framebuffer != null)
        {
            activePickTarget = this.framebuffer;
            this.framebuffer.apply();
        }
    }

    public void pickGUI(UIContext context, Area area)
    {
        this.pickGUI(context.mouseX - area.x, area.h - context.mouseY + area.y);
    }

    /** {@link #pickGUI(UIContext, Area)} with a gizmo-handle hover tolerance
     *  ({@code radius} in GUI pixels; ids in {@code [1, handleMax]} grab from nearby). */
    public void pickGUI(UIContext context, Area area, int radius, int handleMax)
    {
        float scale = BBSModClient.getGUIScale();
        int x = Math.round((context.mouseX - area.x) * scale);
        int y = Math.round((area.h - context.mouseY + area.y) * scale);

        this.pick(x, y, Math.round(radius * scale), handleMax);
    }

    public void pickGUI(int x, int y)
    {
        float scale = BBSModClient.getGUIScale();

        this.pick(Math.round(x * scale), Math.round(y * scale));
    }

    public void pick(int x, int y)
    {
        this.bindForPick();

        try (PixelReadScope scope = new PixelReadScope(); MemoryStack stack = MemoryStack.stackPush())
        {
            FloatBuffer floats = stack.mallocFloat(4);

            if (GlState.isOpenGl())
            {
                GL11.glReadPixels(x, y, 1, 1, GL11.GL_RGBA, GL11.GL_FLOAT, floats);
            }
            else if (!this.readRenderPearlRegion(x, y, 1, 1, floats))
            {
                this.index = 0;

                return;
            }

            /* TODO: make other channels work */
            int r = (int) (floats.get() * 255F);
            int g = (int) (floats.get() * 255F);
            int b = (int) (floats.get() * 255F);
            int a = (int) (floats.get() * 255F);

            this.index = a < 1F ? 0 : r | (g << 8) | (b << 16);
        }
    }

    /**
     * Pick, but let ids in {@code [1, handleMax]} (the gizmo's handles) grab from
     * nearby: search a {@code radius}-pixel disc around the cursor and take the
     * <em>nearest</em> such id, so a thin line captures when the cursor is beside
     * it — the way a typical 3D gizmo hovers. Anything outside that id range (form
     * parts / bones) still resolves at the exact pixel under the cursor, so only
     * the handles get the tolerance. {@code radius} is in framebuffer pixels;
     * {@code radius <= 0} falls back to the plain single-pixel {@link #pick}.
     */
    public void pick(int x, int y, int radius, int handleMax)
    {
        if (radius <= 0 || this.framebuffer == null)
        {
            this.pick(x, y);

            return;
        }

        this.bindForPick();
        Texture texture = this.framebuffer.getMainTexture();
        int x0 = Math.max(0, x - radius);
        int y0 = Math.max(0, y - radius);
        int x1 = Math.min(texture.width - 1, x + radius);
        int y1 = Math.min(texture.height - 1, y + radius);
        int w = x1 - x0 + 1;
        int h = y1 - y0 + 1;

        if (w <= 0 || h <= 0)
        {
            this.index = 0;

            return;
        }

        int needed = w * h * 4;

        /* A large tolerance × GUI scale can make this region far bigger than the
         * LWJGL frame stack holds, so read into a cached heap buffer instead. */
        if (this.pickBuffer == null || this.pickBuffer.capacity() < needed)
        {
            this.pickBuffer = BufferUtils.createFloatBuffer(needed);
        }

        FloatBuffer floats = this.pickBuffer;

        floats.clear();
        try (PixelReadScope scope = new PixelReadScope())
        {
            if (GlState.isOpenGl())
            {
                GL11.glReadPixels(x0, y0, w, h, GL11.GL_RGBA, GL11.GL_FLOAT, floats);
            }
            else if (!this.readRenderPearlRegion(x0, y0, w, h, floats))
            {
                this.index = 0;

                return;
            }
        }

        {
            int centerId = 0;
            int nearestHandle = 0;
            long nearestDist = Long.MAX_VALUE;
            long radiusSq = (long) radius * radius;

            for (int py = 0; py < h; py++)
            {
                for (int px = 0; px < w; px++)
                {
                    int base = (py * w + px) * 4;

                    if ((int) (floats.get(base + 3) * 255F) < 1)
                    {
                        continue;
                    }

                    int id = (int) (floats.get(base) * 255F)
                        | ((int) (floats.get(base + 1) * 255F) << 8)
                        | ((int) (floats.get(base + 2) * 255F) << 16);
                    int fx = x0 + px;
                    int fy = y0 + py;

                    if (fx == x && fy == y)
                    {
                        centerId = id;
                    }

                    if (id >= 1 && id <= handleMax)
                    {
                        long dx = fx - x;
                        long dy = fy - y;
                        long dist = dx * dx + dy * dy;

                        if (dist <= radiusSq && dist < nearestDist)
                        {
                            nearestDist = dist;
                            nearestHandle = id;
                        }
                    }
                }
            }

            this.index = nearestHandle != 0 ? nearestHandle : centerId;
        }
    }

    public void unbind(StencilMap map)
    {
        this.unbind();

        this.indexMap.clear();
        this.indexMap.putAll(map.indexMap);
    }

    public void unbind()
    {
        activePickTarget = null;
        if (this.previousState != null)
        {
            this.previousState.close();
            this.previousState = null;
        }
    }

    public void clearPicking()
    {
        this.index = 0;
        this.indexMap.clear();
    }

    /** Nothing under the cursor, while what the pass drew stays known (for {@link #indexOf}). */
    public void clearIndex()
    {
        this.index = 0;
    }

    public boolean hasPicked()
    {
        return this.index > 0;
    }

    private boolean readRenderPearlRegion(int x0, int y0, int w, int h, FloatBuffer out)
    {
        if (this.framebuffer == null)
        {
            return false;
        }

        Texture texture = this.framebuffer.getMainTexture();

        if (texture == null || !texture.isValid() || x0 < 0 || y0 < 0 || x0 + w > texture.width || y0 + h > texture.height)
        {
            return false;
        }

        GpuDevice device = RenderSystem.tryGetDevice();
        GpuTexture gpuTexture = texture.getGpuTexture();

        if (device == null || gpuTexture == null || gpuTexture.isClosed())
        {
            return false;
        }

        int srcY = Math.max(0, Math.min(texture.height - h, texture.height - y0 - h));
        long byteSize = (long) w * h * 4L;

        try (GpuBuffer staging = device.createBuffer(() -> "bbs:stencil_pick_readback", GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_MAP_READ, byteSize))
        {
            CommandEncoder encoder = device.createCommandEncoder();

            encoder.copyTextureToBuffer(gpuTexture, staging, 0L, 0, x0, srcY, w, h);

            try (GpuFence fence = encoder.createFence())
            {
                encoder.submit();
                fence.awaitCompletion(Long.MAX_VALUE);
            }

            try (GpuBufferSlice.MappedView mapped = staging.map(true, false))
            {
                ByteBuffer bytes = mapped.data();

                for (int py = 0; py < h; py++)
                {
                    int srcRow = h - 1 - py;

                    for (int px = 0; px < w; px++)
                    {
                        int srcIdx = (srcRow * w + px) * 4;
                        int dstIdx = (py * w + px) * 4;

                        out.put(dstIdx, (bytes.get(srcIdx) & 0xFF) / 255F);
                        out.put(dstIdx + 1, (bytes.get(srcIdx + 1) & 0xFF) / 255F);
                        out.put(dstIdx + 2, (bytes.get(srcIdx + 2) & 0xFF) / 255F);
                        out.put(dstIdx + 3, (bytes.get(srcIdx + 3) & 0xFF) / 255F);
                    }
                }
            }

            return true;
        }
    }
}
