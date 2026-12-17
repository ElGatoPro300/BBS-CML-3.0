package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.FullscreenPass;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The silhouette of the image of a flat form grown by the width, as a texture whose alpha is the coverage: 1 within the width of an opaque texel, 0 past
 * it, and a ramp of one pixel at the edge whose 0.1 (the level the programs cut at) is exactly at the width.
 *
 * <p>It is made from a <b>field of the nearest opaque texel</b>: a pass marks every opaque texel as its own nearest one and about ten passes of jump
 * flooding spread it, each pixel taking the nearest of the nine a jump away (the distance is the larger of the two axes, so the grown outline has square
 * corners). The width is only read afterwards, by one cheap pass that turns the distance into the alpha, so the cost does not depend on the width and a
 * width that moves (an animation) repeats only that pass. The distance is measured to the edge of the texel and read with a linear filter, so a width of
 * 1.25 pixels is not the one of 1 or 2, and there is no limit on the width but the margin the field has around the image (a wider outline is made on a
 * coarser field).</p>
 *
 * <p>The field of an image that does not change is kept (a few of them); the one of a video or a framebuffer is made again every time it is asked for.
 * Render thread only; the result is valid until the next call.</p>
 */
public final class OutlineFlatField
{
    /**
     * The edge, in pixels, the image is given in the field. A larger image is looked at with a coarser step and a <b>smaller one with a finer one</b>: a
     * 16 pixel sprite has texels so large that a field of its own size would round the corners (the distance is read with a linear filter across texels
     * that wide) and move the width in jumps of a texel. The field of an image that does not change is made once, so the finer step costs nothing per frame.
     */
    private static final int TARGET_EDGE = 512;
    /** The most pixels of margin the field has around the image, which is the most pixels of width: a wider outline is made on a coarser field. */
    private static final int MAX_MARGIN = 128;
    private static final int MARGIN_STEP = 32;
    private static final int KEPT = 3;

    /** The fields of the images that do not change, the one used longest ago first. */
    private static final Map<Key, Field> KEPT_FIELDS = new LinkedHashMap<>(KEPT, 0.75F, true);

    private static Field scratch;
    private static Framebuffer range;

    private record Key(int texture, int imageWidth, int imageHeight, int columns, int rows, int margin, float[] crop)
    {
        @Override
        public boolean equals(Object object)
        {
            return object instanceof Key key && this.texture == key.texture && this.imageWidth == key.imageWidth && this.imageHeight == key.imageHeight
                && this.columns == key.columns && this.rows == key.rows && this.margin == key.margin && Arrays.equals(this.crop, key.crop);
        }

        @Override
        public int hashCode()
        {
            return 31 * (31 * (31 * this.texture + this.columns) + this.rows + this.margin) + Arrays.hashCode(this.crop);
        }
    }

    /** The two buffers of the flooding and which of them holds the finished field. */
    private static final class Field
    {
        private final Framebuffer first;
        private final Framebuffer second;
        private final int width;
        private final int height;
        private Framebuffer done;

        private Field(int width, int height)
        {
            this.width = width;
            this.height = height;
            this.first = target(width, height, TextureFormat.RGBA_F16, GL11.GL_NEAREST);
            this.second = target(width, height, TextureFormat.RGBA_F16, GL11.GL_NEAREST);
        }

        private void close()
        {
            this.first.delete();
            this.second.delete();
        }
    }

    /**
     * @param texture the id of the texture of the result
     * @param width   of the texture: the image at the step the field was made at, plus the margin on each side
     * @param radius  the margin, in pixels of the result, on each side of the image
     * @param columns how many pixels of the result are the image along the width
     * @param rows    the same along the height
     */
    public record Result(int texture, int width, int height, int radius, int columns, int rows)
    {
        /** @return the u of the result at the u of the source (the source runs 0 to 1 over the image, and goes past it over the margin) */
        public float u(float sourceU)
        {
            return (sourceU * this.columns + this.radius) / this.width;
        }

        public float v(float sourceV)
        {
            return (sourceV * this.rows + this.radius) / this.height;
        }
    }

    private OutlineFlatField()
    {}

    /** @return whether the programs of the field loaded */
    public static boolean available()
    {
        if (!GlState.isOpenGl())
        {
            return BBSShaders.outlineSeedPipeline != null && BBSShaders.outlineFloodPipeline != null && BBSShaders.outlineRangePipeline != null;
        }

        return BBSShaders.getOutlineSeed() != null && BBSShaders.getOutlineFlood() != null && BBSShaders.getOutlineRange() != null;
    }

    /**
     * @param uvXY           the UV of the corners of the rectangle of the form (top left, top right, bottom left, bottom right): the part of the image
     *                       that is drawn, so what lies outside it does not grow into the silhouette
     * @param texelsPerBlock how many texels of the image fit in one unit of the rectangle (the width in the units of the rectangle becomes texels by it)
     * @param grow           the width, in the units of the rectangle
     * @param still          whether the image never changes (its field is kept), or it is a video or a framebuffer (made every time)
     * @param colored        whether the result carries the color of the nearest opaque texel (an outline that shows the image), or is white
     * @param hollow         whether the pixels of the image itself have no coverage, so only the ring past its silhouette is left (a translucent form)
     * @return the grown silhouette, or {@code null} when it cannot be made (no programs, an empty image, no width)
     */
    public static Result grow(OutlineFlatImage source, float[] uvXY, float texelsPerBlock, float grow, boolean still, boolean colored, boolean hollow)
    {
        if (!available() || source == null || source.width <= 0 || source.height <= 0 || grow <= 0F || texelsPerBlock <= 0F)
        {
            return null;
        }

        /* The step puts the image in about TARGET_EDGE pixels, whatever its size; a very wide outline halves it, so the margin holds the width */
        float reach = grow * texelsPerBlock;
        float step = TARGET_EDGE / (float) Math.max(source.width, source.height);

        /* Only by halves: a step that followed the width would make a field of another size, and so a new one, with every value of it */
        while (step > (MAX_MARGIN - 1F) / reach)
        {
            step *= 0.5F;
        }

        int columns = Math.max(1, Math.round(source.width * step));
        int rows = Math.max(1, Math.round(source.height * step));
        float radius = reach * step;
        int margin = Math.min(MAX_MARGIN, Math.max(MARGIN_STEP, ((int) Math.ceil(radius + 1F) + MARGIN_STEP - 1) / MARGIN_STEP * MARGIN_STEP));
        float[] crop = {
            Math.min(Math.min(uvXY[0], uvXY[2]), Math.min(uvXY[4], uvXY[6])),
            Math.min(Math.min(uvXY[1], uvXY[3]), Math.min(uvXY[5], uvXY[7])),
            Math.max(Math.max(uvXY[0], uvXY[2]), Math.max(uvXY[4], uvXY[6])),
            Math.max(Math.max(uvXY[1], uvXY[3]), Math.max(uvXY[5], uvXY[7]))
        };
        int outWidth = columns + 2 * margin;
        int outHeight = rows + 2 * margin;

        /* Under a shader pack the passes are drawn as offscreen work, as the passes of the glow are: otherwise the pack takes them for part of the scene and
         * changes their program and their buffers, and the field comes out empty (the outline vanishes) */
        Result[] made = new Result[1];

        BBSRendering.renderOffscreen(() -> made[0] = make(source, still, colored, hollow, columns, rows, margin, crop, outWidth, outHeight, radius));

        return made[0];
    }

    private static Result make(OutlineFlatImage source, boolean still, boolean colored, boolean hollow, int columns, int rows, int margin, float[] crop, int outWidth, int outHeight, float radius)
    {
        /* The state is taken before any buffer is made: making one binds textures and a framebuffer, and putting those back at the end would leave the
         * rest of the frame drawing into the wrong buffer */
        try (RenderPassState state = new RenderPassState())
        {
            GlState._disableScissorTest();
            GlState._disableDepthTest();
            GlState._depthMask(false);
            GlState._disableBlend(0);
            GlState._disableCull();
            GlState._colorMask(15);
            /* Inside a framebuffer form the extra attachments stay closed for what is not the program of the model (see FramebufferEmission) */
            FramebufferEmission.afterDraw();
            if (GlState.isOpenGl())
            {
                GL11.glDisable(GL11.GL_STENCIL_TEST);
            }

            Field field = still ? kept(new Key(source.id, source.width, source.height, columns, rows, margin, crop), outWidth, outHeight, source, columns, rows, margin, crop)
                : fresh(outWidth, outHeight, source, columns, rows, margin, crop);

            /* The width is the only thing that changes while it is animated: this is the one pass that is repeated */
            if (range == null || range.getMainTexture().width != outWidth || range.getMainTexture().height != outHeight)
            {
                if (range != null)
                {
                    range.delete();
                }

                range = target(outWidth, outHeight, TextureFormat.RGBA_U8, GL11.GL_LINEAR);
            }

            range.apply();
            clearTarget(range, 0F, 0F, 0F, 0F);
            ShaderDrawScope.setShaderTexture(0, field.done.getMainTexture().id);
            ShaderDrawScope.setShaderTexture(1, source.id);

            GlProgram program = BBSShaders.getOutlineRange();

            BBSShaders.uniform(program, "Radius", radius);
            BBSShaders.uniformInt(program, "Colored", colored ? 1 : 0);
            BBSShaders.uniformInt(program, "Hollow", hollow ? 1 : 0);
            BBSShaders.uniform(program, "Grid", (float) columns, (float) rows, (float) margin);
            FullscreenPass.draw(BBSShaders.outlineRangePipeline, program);

            return new Result(range.getMainTexture().id, outWidth, outHeight, margin, columns, rows);
        }
    }

    private static Field kept(Key key, int outWidth, int outHeight, OutlineFlatImage source, int columns, int rows, int margin, float[] crop)
    {
        Field field = KEPT_FIELDS.get(key);

        if (field == null)
        {
            field = new Field(outWidth, outHeight);
            flood(field, source, columns, rows, margin, crop);
            KEPT_FIELDS.put(key, field);

            Iterator<Field> iterator = KEPT_FIELDS.values().iterator();

            while (KEPT_FIELDS.size() > KEPT && iterator.hasNext())
            {
                iterator.next().close();
                iterator.remove();
            }
        }

        return field;
    }

    private static Field fresh(int outWidth, int outHeight, OutlineFlatImage source, int columns, int rows, int margin, float[] crop)
    {
        if (scratch == null || scratch.width != outWidth || scratch.height != outHeight)
        {
            if (scratch != null)
            {
                scratch.close();
            }

            scratch = new Field(outWidth, outHeight);
        }

        flood(scratch, source, columns, rows, margin, crop);

        return scratch;
    }

    /** The seed pass and the passes of jump flooding, from the largest jump to 1 (and once more at 1, which mends the few pixels the jumps miss). */
    private static void flood(Field field, OutlineFlatImage source, int columns, int rows, int margin, float[] crop)
    {
        GlProgram seed = BBSShaders.getOutlineSeed();
        GlProgram flood = BBSShaders.getOutlineFlood();

        field.first.apply();
        clearTarget(field.first, -1F, -1F, 0F, 0F);
        ShaderDrawScope.setShaderTexture(0, source.id);
        BBSShaders.uniform(seed, "Scale", (float) field.width / columns, (float) field.height / rows);
        BBSShaders.uniform(seed, "Offset", -(float) margin / columns, -(float) margin / rows);
        BBSShaders.uniform(seed, "Crop", crop[0], crop[1], crop[2], crop[3]);
        FullscreenPass.draw(BBSShaders.outlineSeedPipeline, seed);

        Framebuffer from = field.first;
        Framebuffer to = field.second;

        for (int jump = Integer.highestOneBit(Math.max(field.width, field.height)); jump >= 1; jump /= 2)
        {
            Framebuffer swap = flood(flood, from, to, jump);

            to = from;
            from = swap;
        }

        Framebuffer swap = flood(flood, from, to, 1);

        field.done = swap;
    }

    /** @return the buffer that holds the result */
    private static Framebuffer flood(GlProgram program, Framebuffer from, Framebuffer to, int jump)
    {
        to.apply();
        clearTarget(to, -1F, -1F, 0F, 0F);
        ShaderDrawScope.setShaderTexture(0, from.getMainTexture().id);
        BBSShaders.uniformInt(program, "Jump", jump);
        FullscreenPass.draw(BBSShaders.outlineFloodPipeline, program);

        return to;
    }

    private static void clearTarget(Framebuffer buffer, float r, float g, float b, float a)
    {
        if (GlState.isOpenGl())
        {
            GL11.glClearColor(r, g, b, a);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);

            return;
        }

        GpuDevice device = RenderSystem.tryGetDevice();
        GpuTexture color = buffer.getMainTexture().getGpuTexture();

        if (device != null && color != null && !color.isClosed())
        {
            device.createCommandEncoder().clearColorTexture(color, new Vector4f(r, g, b, a));
        }
    }

    private static Framebuffer target(int width, int height, TextureFormat format, int filter)
    {
        Framebuffer buffer = new Framebuffer().deleteTextures();

        buffer.attach(OffscreenTextures.create(width, height, format, filter), GL30.GL_COLOR_ATTACHMENT0);
        OffscreenTextures.check();

        /* The edge of a buffer is empty: what is read past it is nothing, not the other side */
        buffer.getMainTexture().setParameter(GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        buffer.getMainTexture().setParameter(GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

        return buffer;
    }

    /** Frees every buffer (a resource reload or the end of the session); they are made again when a form asks. */
    public static void release()
    {
        for (Field field : KEPT_FIELDS.values())
        {
            field.close();
        }

        KEPT_FIELDS.clear();

        if (scratch != null)
        {
            scratch.close();
            scratch = null;
        }

        if (range != null)
        {
            range.delete();
            range = null;
        }
    }
}
