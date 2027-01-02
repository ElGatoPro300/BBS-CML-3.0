package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.misc.ImageOverlay;
import mchorse.bbs_mod.camera.clips.misc.ScreenCanvas;
import mchorse.bbs_mod.camera.clips.misc.Subtitle;
import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.hud.HudRenderScope;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.text.style.TextLayer;
import mchorse.bbs_mod.ui.film.views.FilmPreviewCanvas;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.Minecraft;

import org.joml.Matrix3x2fStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.List;

/** Subtitle orchestration shares offscreen state and overlay placement contracts. */
public final class UISubtitleRenderer
{
    private static final float RASTER_SCALE = 2F;
    private static final float MAX_SMOOTH_RASTER_SCALE = 8F;
    private static final float MAX_BLUR = 32F;
    /** As the game draws the shadow of a text. */
    private static final float TEXT_SHADOW_BRIGHTNESS = 0.25F;

    private static Framebuffer surface()
    {
        Link link = Link.bbs("camera_subtitles");
        return BBSModClient.getFramebuffers().getFramebuffer(link, framebuffer ->
        {
            Texture texture = BBSModClient.getTextures().createTexture(link);
            texture.setFilter(GL11.GL_NEAREST);
            texture.setWrap(GL13.GL_CLAMP_TO_EDGE);
            framebuffer.deleteTextures();
            framebuffer.attach(texture, GL30.GL_COLOR_ATTACHMENT0);
            framebuffer.unbind();
        });
    }

    public static int getCanvasWidth()
    {
        ScreenCanvas primary = FilmPreviewCanvas.primaryCanvas();

        if (primary != null)
        {
            return primary.width();
        }

        RenderTarget target = Minecraft.getInstance().getMainRenderTarget();

        return ScreenCanvas.forResolution(target.width, target.height).width();
    }

    public static int getCanvasHeight()
    {
        ScreenCanvas primary = FilmPreviewCanvas.primaryCanvas();

        if (primary != null)
        {
            return primary.height();
        }

        RenderTarget target = Minecraft.getInstance().getMainRenderTarget();

        return ScreenCanvas.forResolution(target.width, target.height).height();
    }

    public static void renderSubtitles(PoseStack stack, Batcher2D batcher, List<Subtitle> subtitles)
    {
        for (Subtitle subtitle : subtitles)
        {
            renderSubtitle(stack, batcher, subtitle);
        }
    }

    public static void renderSubtitle(PoseStack stack, Batcher2D batcher, Subtitle subtitle)
    {
        subtitle.clip.evaluate(subtitle);
        BBSRendering.renderOffscreen(() -> renderFrame(stack, batcher, subtitle));
    }

    private static void renderFrame(PoseStack stack, Batcher2D batcher, Subtitle subtitle)
    {
        batcher.flush();
        try (HudRenderScope scope = new HudRenderScope(stack))
        {
            FontRenderer font = BBSModClient.getFonts().getFontRenderer(subtitle.font);
            /* Letters with a style are not on whole pixels */
            boolean smooth = !subtitle.style.isPlain() || BBSModClient.getFonts().isSmoothFont(subtitle.font);
            SubtitleTextLayout measured = SubtitleTextLayout.measure(subtitle, font);
            boolean legacy = subtitle.clip.legacyLayout.get();
            /* Rasterize intrinsic content independently of animated display size. */
            float unitsW = measured.width() + measured.padding() * 2F;
            float unitsH = measured.height() + measured.padding() * 2F;
            subtitle.surfaceWidth = Math.max(legacy ? 0F : (float) subtitle.clip.nativeWidth(), unitsW * subtitle.size);
            subtitle.surfaceHeight = Math.max(legacy ? 0F : (float) subtitle.clip.nativeHeight(), unitsH * subtitle.size);
            int limit = Math.min(4096, GL11.glGetInteger(GL11.GL_MAX_TEXTURE_SIZE));
            float rasterScale = resolveRasterScale(smooth, subtitle.size, unitsW, unitsH, limit);
            /* Reserve the maximum shadow radius on a fixed texel grid, outside the placement frame. */
            float rasterW = rasterUnits(unitsW, rasterScale);
            float rasterH = rasterUnits(unitsH, rasterScale);
            int pixelsW = Math.max(1, Math.min(limit, (int) (rasterW * rasterScale)));
            int pixelsH = Math.max(1, Math.min(limit, (int) (rasterH * rasterScale)));
            Framebuffer framebuffer = surface();
            Texture texture = framebuffer.getMainTexture();
            if (texture.width != pixelsW || texture.height != pixelsH)
            {
                framebuffer.resize(pixelsW, pixelsH);
            }
            texture.bind();
            texture.setFilter(smooth ? GL11.GL_LINEAR : GL11.GL_NEAREST);
            GlStateManager._disableScissorTest();
            GlStateManager._disableDepthTest();
            GlStateManager._disableCull();
            GlStateManager._depthMask(false);
            GlStateManager._colorMask(true, true, true, true);
            GL11.glClearColor(0F, 0F, 0F, 0F);
            framebuffer.applyClear();
            BBSRendering.setProjectionMatrix(DepthConvention.ortho(new Matrix4f(), 0F, rasterW, 0F, rasterH, -1000F, 1000F), ProjectionType.ORTHOGRAPHIC);
            blend();
            scope.bindSurface(framebuffer);
            final float canvasWidth = rasterW;
            final float canvasHeight = rasterH;
            FormRenderCommands.get().getHudGui().render(framebuffer, rasterW, rasterH,
                local -> paint(local, font, subtitle, measured, canvasWidth, canvasHeight));
            scope.restoreTarget();
            ImageOverlay overlay = subtitle.clip.layout.overlay;
            if (legacy)
            {
                overlay.updateLayout(subtitle.x, subtitle.y, (float) ScreenCanvas.widthPercent(unitsW * subtitle.size),
                    (float) ScreenCanvas.heightPercent(unitsH * subtitle.size), subtitle.anchorX, subtitle.anchorY,
                    subtitle.windowX, subtitle.windowY, subtitle.factor);
            }
            compose(stack, batcher, subtitle, overlay, texture, rasterScale,
                rasterW * subtitle.size / subtitle.surfaceWidth, rasterH * subtitle.size / subtitle.surfaceHeight);
            batcher.flush();
        }
    }

    private static float resolveRasterScale(boolean smooth, float subtitleSize, float unitsW, float unitsH, int limit)
    {
        if (!smooth)
        {
            return RASTER_SCALE;
        }

        float desired = Math.max(RASTER_SCALE, Math.min(MAX_SMOOTH_RASTER_SCALE, subtitleSize * 2F));
        float maxW = Math.max(1F, limit - MAX_BLUR * 2F) / Math.max(1F, unitsW);
        float maxH = Math.max(1F, limit - MAX_BLUR * 2F) / Math.max(1F, unitsH);

        return Math.max(RASTER_SCALE, Math.min(desired, Math.min(maxW, maxH)));
    }

    private static float rasterUnits(float units, float rasterScale)
    {
        return (float) Math.ceil((units + MAX_BLUR / rasterScale * 2F) * rasterScale) / rasterScale;
    }

    private static void paint(Batcher2D batcher, FontRenderer font, Subtitle subtitle, SubtitleTextLayout measured, float width, float height)
    {
        float x = (width - measured.width()) / 2F;
        float y = (height - measured.height()) / 2F;
        float textX = x + (!subtitle.imageRight && measured.imageHeight() > 0F ? measured.imageWidth() + 6F : 0F);
        float textY = y + (measured.height() - measured.textHeight()) / 2F;
        float padding = subtitle.backgroundOffset;

        if (Colors.getA(subtitle.backgroundColor) > 0F && measured.art() != null)
        {
            batcher.quads(measured.art().getBackground(x, y, x + measured.width(), y + measured.height(), textX, textY, 0F, padding), subtitle.backgroundColor);
        }
        else if (Colors.getA(subtitle.backgroundColor) > 0F)
        {
            batcher.box(x - padding, y - padding, x + measured.width() + padding, y + measured.height() + padding, subtitle.backgroundColor);
        }
        if (measured.image() != null && measured.imageHeight() > 0F)
        {
            Texture image = measured.image();
            float imageX = subtitle.imageRight ? x + measured.width() - measured.imageWidth() : x;
            batcher.texturedBox(image, Colors.WHITE, imageX, y + (measured.height() - measured.imageHeight()) / 2F,
                measured.imageWidth(), measured.imageHeight(), 0F, 0F, image.width, image.height, image.width, image.height);
        }

        if (measured.art() != null)
        {
            for (TextLayer layer : TextLayer.of(subtitle.style))
            {
                batcher.textLayer(measured.art(), textX, textY, layer);
            }
        }

        if (measured.art() != null && Colors.getA(subtitle.color) > 3F / 255F)
        {
            if (subtitle.textShadow)
            {
                batcher.text(measured.art(), textX + 1F, textY + 1F, subtitle.color, TEXT_SHADOW_BRIGHTNESS);
            }

            batcher.textFill(measured.art(), textX, textY, subtitle.color);
        }

        for (String line : measured.lines())
        {
            /* Vanilla text rendering substitutes opaque alpha for values below four. */
            if (!line.isEmpty() && Colors.getA(subtitle.color) > 3F / 255F)
            {
                Matrix3x2fStack textStack = batcher.getContext().pose();
                textStack.pushMatrix();
                try
                {
                    textStack.translate(textX + (measured.textWidth() - font.getWidth(line)) * subtitle.alignment, textY);
                    batcher.text(font, line, 0F, 0F, subtitle.color, subtitle.textShadow);
                }
                finally
                {
                    textStack.popMatrix();
                }
            }
            textY += subtitle.lineHeight;
        }
    }

    private static void compose(PoseStack stack, Batcher2D batcher, Subtitle subtitle, ImageOverlay overlay, Texture texture,
        float rasterScale, float contentWidthRatio, float contentHeightRatio)
    {
        int width = getCanvasWidth();
        int height = getCanvasHeight();
        float fw = ScreenCanvas.overlayWidth(overlay.width);
        float fh = ScreenCanvas.overlayHeight(overlay.height);
        if (!subtitle.clip.legacyLayout.get())
        {
            /* Content size may grow beyond the authored frame without shrinking back to fit it. */
            fw *= subtitle.surfaceWidth / (float) subtitle.clip.nativeWidth();
            fh *= subtitle.surfaceHeight / (float) subtitle.clip.nativeHeight();
        }
        float x = overlay.windowX * width + overlay.x;
        float y = overlay.windowY * height + overlay.y;
        Transform transition = new Transform();
        transition.lerp(subtitle.transform, 1F - subtitle.factor);
        Matrix4f matrix = new Matrix4f().translate(x, y, 0F)
            .rotateXYZ((float) Math.toRadians(overlay.rotationX), (float) Math.toRadians(overlay.rotationY), (float) Math.toRadians(overlay.rotation));
        transition.setupMatrix(matrix);
        bounds(overlay, matrix, fw, fh, width, height);
        BBSRendering.setProjectionMatrix(DepthConvention.ortho(new Matrix4f(), 0F, width, height, 0F, -10000F, 10000F), ProjectionType.ORTHOGRAPHIC);
        GpuProgram program = BBSPrograms.getSubtitles();
        int blur = GL20.glGetUniformLocation(program.bbs$id(), "Blur");
        int size = GL20.glGetUniformLocation(program.bbs$id(), "TextureSize");
        if (blur >= 0)
        {
            BBSShaders.withProgram(program, bound -> GL20.glUniform2f(blur, Math.min(MAX_BLUR, subtitle.shadow * rasterScale / subtitle.size), subtitle.shadowOpaque ? 1F : 0F));
        }
        if (size >= 0)
        {
            BBSShaders.withProgram(program, bound -> GL20.glUniform2f(size, texture.width, texture.height));
        }
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA,
            GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        stack.pushPose();
        try
        {
            stack.mulPose(matrix);
            Draw.texturedQuad(stack, BBSShaders.subtitlesPipeline, program,
                texture.id, Colors.setA(Colors.WHITE, overlay.opacity),
                fw * ((1F - contentWidthRatio) / 2F - overlay.anchorX),
                fh * ((1F - contentHeightRatio) / 2F - overlay.anchorY),
                fw * contentWidthRatio, fh * contentHeightRatio, 0F, 1F, 1F, 0F);
        }
        finally
        {
            stack.popPose();
        }
    }

    private static void bounds(ImageOverlay overlay, Matrix4f matrix, float width, float height, int canvasW, int canvasH)
    {
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        for (int corner = 0; corner < 4; corner++)
        {
            Vector3f point = matrix.transformPosition(new Vector3f(((corner & 1) - overlay.anchorX) * width,
                ((corner >> 1) - overlay.anchorY) * height, 0F));
            minX = Math.min(minX, point.x);
            minY = Math.min(minY, point.y);
            maxX = Math.max(maxX, point.x);
            maxY = Math.max(maxY, point.y);
        }
        overlay.box.set(minX, minY, maxX - minX, maxY - minY, canvasW, canvasH);
    }

    private static void blend()
    {
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
            GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }
}
