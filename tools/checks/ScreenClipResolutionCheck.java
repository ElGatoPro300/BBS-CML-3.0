import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.camera.clips.hud.BossBarClip;
import mchorse.bbs_mod.camera.clips.hud.HotbarClip;
import mchorse.bbs_mod.camera.clips.misc.ImageClip;
import mchorse.bbs_mod.camera.clips.misc.ImageOverlay;
import mchorse.bbs_mod.camera.clips.misc.OverlayBox;
import mchorse.bbs_mod.camera.clips.misc.ScreenCanvas;
import mchorse.bbs_mod.camera.clips.misc.Subtitle;
import mchorse.bbs_mod.camera.clips.misc.SubtitleClip;
import mchorse.bbs_mod.client.hud.BossBarRenderer;
import mchorse.bbs_mod.client.hud.HotbarRenderer;
import mchorse.bbs_mod.client.hud.HudRenderScope;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.AnchorForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.renderers.FramebufferFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.graphics.PixelReadScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.film.UIImageRenderer;
import mchorse.bbs_mod.ui.film.UISubtitleRenderer;
import mchorse.bbs_mod.ui.film.gizmo.ImageOverlayPlaceable;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.util.math.MatrixStack;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.stb.STBImageWrite;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Unsaved GPU checks for screen placement, intrinsic subtitle rasterization and animated growth. */
public final class ScreenClipResolutionCheck implements BBSAddonMod
{
    private boolean tested;

    private record Bounds(double x, double y, double width, double height)
    {}

    private record Foreground(long mask, int count, long alpha)
    {}

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static Bounds bounds(OverlayBox box)
    {
        require(box.isValid(), "Missing rendered overlay bounds");
        return new Bounds(box.x / box.unitWidth, box.y / box.unitHeight, box.w / box.unitWidth, box.h / box.unitHeight);
    }

    private static void clear(Framebuffer target)
    {
        mchorse.bbs_mod.graphics.Framebuffer.bindMinecraft(target);
        GlStateManager._disableScissorTest();
        GlStateManager._colorMask(true, true, true, true);
        GL11.glClearColor(0F, 0F, 0F, 0F);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        mchorse.bbs_mod.graphics.Framebuffer.bindMinecraft(target);
    }

    private static long rasterHash(Texture texture)
    {
        Pixels pixels = Texture.pixelsFromTexture(texture);
        require(pixels != null, "No subtitle raster");
        try
        {
            ByteBuffer bytes = pixels.getBuffer();
            long hash = 1L;
            for (int i = 0; i < bytes.capacity(); i++)
            {
                hash = 31L * hash + bytes.get(i);
            }
            return hash;
        }
        finally
        {
            pixels.delete();
        }
    }

    private static int visibleWidth(Framebuffer target, String capture) throws Exception
    {
        int width = target.textureWidth;
        int height = target.textureHeight;
        ByteBuffer pixels = MemoryUtil.memAlloc(width * height * 4);
        try (PixelReadScope read = new PixelReadScope())
        {
            mchorse.bbs_mod.graphics.Framebuffer.bindMinecraft(target);
            GL11.glReadPixels(0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            int min = width;
            int max = -1;
            for (int y = 0; y < height; y++)
            {
                for (int x = 0; x < width; x++)
                {
                    if (Byte.toUnsignedInt(pixels.get((x + y * width) * 4 + 3)) > 32)
                    {
                        min = Math.min(min, x);
                        max = Math.max(max, x);
                    }
                }
            }
            require(max >= min, "Overlay rendered no visible pixels");
            if (capture != null)
            {
                Path folder = Path.of("../build/screen-clip-resolution-check/captures");
                Files.createDirectories(folder);
                STBImageWrite.stbi_flip_vertically_on_write(true);
                require(STBImageWrite.stbi_write_png(folder.resolve(capture + ".png").toString(), width, height, 4, pixels, width * 4),
                    "Failed to capture frame");
                STBImageWrite.stbi_flip_vertically_on_write(false);
            }
            return max - min + 1;
        }
        finally
        {
            MemoryUtil.memFree(pixels);
            mchorse.bbs_mod.graphics.Framebuffer.bindMinecraft(target);
        }
    }

    private static void resolutionChecks(Framebuffer target, Batcher2D batcher) throws Exception
    {
        SubtitleClip clip = new SubtitleClip();
        clip.duration.set(100);
        clip.content.text.value.set("Resolution\nstable subtitle");
        clip.content.background.value.set(Color.rgba(0xAA102040));
        clip.layout.uniform.x.set(100D);
        clip.layout.uniform.y.set(-40D);
        Subtitle subtitle = clip.getSubtitle();
        subtitle.clip = clip;
        subtitle.tick = 20F;
        BossBarClip boss = new BossBarClip();
        boss.layout.uniform.x.set(-80D);
        HotbarClip hotbar = new HotbarClip();
        hotbar.layout.uniform.x.set(75D);
        ImageOverlay image = new ImageOverlay();
        image.texture = Link.bbs("resolution_fixture");
        image.color.set(1F, 1F, 1F, 1F);
        image.updateLayout(120F, -50F, 25F, 10F, 0.5F, 0.5F, 0.5F, 0.5F, 1F);
        BBSModClient.getTextures().textures.put(image.texture, BBSModClient.getTextures().getError());
        Bounds[] expected = new Bounds[4];
        int referencePixels = 0;
        try
        {
            for (int[] resolution : List.of(new int[] {1280, 720}, new int[] {1920, 1080}, new int[] {2560, 1440}, new int[] {3840, 2160}))
            {
                target.resize(resolution[0], resolution[1]);
                require(UISubtitleRenderer.getCanvasWidth() == 960 && UISubtitleRenderer.getCanvasHeight() == 540, "Resolution changed logical coordinates");
                clear(target);
                UISubtitleRenderer.renderSubtitle(new MatrixStack(), batcher, subtitle);
                Bounds[] actual = new Bounds[4];
                actual[0] = bounds(clip.layout.overlay.box);
                int pixels = visibleWidth(target, "subtitle-" + resolution[1]);
                if (referencePixels == 0)
                {
                    referencePixels = pixels;
                }
                require(Math.abs(pixels * 720D / resolution[1] - referencePixels) < 3D, "Subtitle size drifted with resolution");
                Area viewport = new Area(0, 0, 960, 540);
                Area gizmo = new ImageOverlayPlaceable(clip, null).getScreenBounds(viewport, 960, 540);
                require(gizmo.x == Math.round(clip.layout.overlay.box.x) && gizmo.y == Math.round(clip.layout.overlay.box.y), "Gizmo and rendered placement diverged");
                clear(target);
                UIImageRenderer.renderImage(new MatrixStack(), batcher, image);
                actual[1] = bounds(image.box);
                visibleWidth(target, null);
                clear(target);
                boss.layout.evaluate(20F, 1F);
                BossBarRenderer.renderFrame(new MatrixStack(), batcher, new BossBarClip.Frame(boss, 20F, 0));
                actual[2] = bounds(boss.layout.overlay.box);
                visibleWidth(target, null);
                clear(target);
                hotbar.layout.evaluate(20F, 1F);
                HotbarRenderer.renderFrame(new MatrixStack(), batcher, new HotbarClip.Frame(hotbar, 20F, 20F, 0), null);
                actual[3] = bounds(hotbar.layout.overlay.box);
                visibleWidth(target, null);
                for (int i = 0; i < actual.length; i++)
                {
                    if (expected[i] == null)
                    {
                        expected[i] = actual[i];
                    }
                    require(expected[i].equals(actual[i]), "Overlay placement drifted: " + i);
                }
            }
        }
        finally
        {
            BBSModClient.getTextures().textures.remove(image.texture);
        }
        require(ScreenCanvas.forResolution(2560, 1080).width() == 1280, "Ultrawide aspect ratio was lost");
        require(ScreenCanvas.forResolution(1080, 1920).width() == 960, "Portrait canvas did not contain the reference frame");
    }

    private static void renderImage(Framebuffer target, Batcher2D batcher, ImageClip clip)
    {
        clear(target);
        clip.getOverlay().updateLayout((float) clip.uniform.x.get().doubleValue(), (float) clip.uniform.y.get().doubleValue(),
            (float) clip.uniform.width.get().doubleValue(), (float) clip.uniform.height.get().doubleValue(),
            (float) clip.uniform.anchorX.get().doubleValue(), (float) clip.uniform.anchorY.get().doubleValue(),
            (float) clip.uniform.windowX.get().doubleValue(), (float) clip.uniform.windowY.get().doubleValue(), 1F);
        UIImageRenderer.renderImage(new MatrixStack(), batcher, clip.getOverlay());
    }

    private static void formatChecks(Framebuffer target, Batcher2D batcher) throws Exception
    {
        ImageClip image = new ImageClip();
        image.uniform.width.set(60D);
        image.uniform.height.set(60D);
        image.getOverlay().texture = Link.bbs("format_fixture");
        image.getOverlay().color.set(1F, 1F, 1F, 1F);
        BBSModClient.getTextures().textures.put(image.getOverlay().texture, BBSModClient.getTextures().getError());
        ImageOverlayPlaceable placeable = new ImageOverlayPlaceable(image, null);
        SubtitleClip subtitleClip = new SubtitleClip();
        subtitleClip.duration.set(100);
        subtitleClip.content.text.value.set("Shorts keep proportions");
        subtitleClip.content.background.value.set(Color.rgba(0xAA102040));
        Subtitle subtitle = subtitleClip.getSubtitle();
        subtitle.clip = subtitleClip;
        subtitle.tick = 20F;
        BossBarClip boss = new BossBarClip();
        HotbarClip hotbar = new HotbarClip();
        try
        {
            for (int[] output : List.of(new int[] {1920, 1080}, new int[] {1080, 1920}, new int[] {1080, 1080},
                new int[] {2560, 1080}, new int[] {1920, 1080}))
            {
                target.resize(output[0], output[1]);
                renderImage(target, batcher, image);
                OverlayBox box = image.getOverlay().box;
                double aspect = box.w / box.unitWidth * output[0] / (box.h / box.unitHeight * output[1]);
                require(Math.abs(aspect - 16D / 9D) < 0.002D, "Format switch squashed image");
                require(box.w <= box.unitWidth && box.h <= box.unitHeight, "Image no longer fits output");
                require(Math.abs((box.x + box.w / 2F) / box.unitWidth - 0.5F) < 0.0001F
                    && Math.abs((box.y + box.h / 2F) / box.unitHeight - 0.5F) < 0.0001F, "Center anchor moved");
                require(image.uniform.width.get() == 60D && image.uniform.height.get() == 60D,
                    "Format switch rewrote authored dimensions");
                Area viewport = new Area(0, 0, output[0], output[1]);
                Area before = placeable.getScreenBounds(viewport, output[0], output[1]);
                placeable.setScreenBounds(before.x, before.y, before.w, before.h, viewport, output[0], output[1]);
                require(Math.abs(image.uniform.width.get() - 60D) < 0.3D
                    && Math.abs(image.uniform.height.get() - 60D) < 0.3D, "Portrait resize used output percentages");
                image.uniform.x.set(0D);
                image.uniform.y.set(0D);
                image.uniform.width.set(60D);
                image.uniform.height.set(60D);
                renderImage(target, batcher, image);
                placeable.setScreenPos(before.x + 30, before.y + 20, viewport, output[0], output[1]);
                renderImage(target, batcher, image);
                Area moved = placeable.getScreenBounds(viewport, output[0], output[1]);
                require(Math.abs(moved.x - before.x - 30) <= 1 && Math.abs(moved.y - before.y - 20) <= 1,
                    "Dragging after format switch moved by wrong amount");
                image.uniform.x.set(0D);
                image.uniform.y.set(0D);
                clear(target);
                UISubtitleRenderer.renderSubtitle(new MatrixStack(), batcher, subtitle);
                require(Math.abs(subtitleClip.layout.overlay.box.w / subtitleClip.layout.overlay.box.h - 4.8F) < 0.001F,
                    "Subtitle frame was squeezed in portrait");
                require(Math.abs(subtitleClip.layout.overlay.box.y + subtitleClip.layout.overlay.box.h
                    - UISubtitleRenderer.getCanvasHeight() + 24F) < 0.01F, "Bottom subtitle anchor detached");
                visibleWidth(target, "format-" + output[0] + "x" + output[1]);
                clear(target);
                boss.layout.evaluate(20F, 1F);
                BossBarRenderer.renderFrame(new MatrixStack(), batcher, new BossBarClip.Frame(boss, 20F, 0));
                require(Math.abs(boss.layout.overlay.box.w / boss.layout.overlay.box.h - 182F / 48F) < 0.001F,
                    "Boss bar squeezed in portrait");
                clear(target);
                hotbar.layout.evaluate(20F, 1F);
                HotbarRenderer.renderFrame(new MatrixStack(), batcher, new HotbarClip.Frame(hotbar, 20F, 20F, 0), null);
                require(Math.abs(hotbar.layout.overlay.box.w / hotbar.layout.overlay.box.h
                    - hotbar.layout.nativeWidth / (float) hotbar.layout.nativeHeight) < 0.001F, "Hotbar squeezed in portrait");
            }
        }
        finally
        {
            BBSModClient.getTextures().textures.remove(image.getOverlay().texture);
        }
        System.out.println("PASS: landscape/Shorts/square/ultrawide format switches retain proportions, edge anchors, authored sizes and gizmo edits");
    }

    private static void animationChecks(Framebuffer target, Batcher2D batcher) throws Exception
    {
        target.resize(1920, 1080);
        SubtitleClip clip = new SubtitleClip();
        clip.duration.set(100);
        clip.content.text.value.set("IIIIIIIIIIIIIIIIIIII");
        clip.content.maxWidth.value.set(0D);
        clip.layout.uniform.windowY.set(0.5D);
        clip.layout.uniform.anchorY.set(0.5D);
        clip.layout.uniform.y.set(0D);
        clip.animateContent.set(true);
        clip.content.size.track.insert(0F, 1D);
        clip.content.size.track.insert(10F, 8D);
        clip.content.size.track.get(0).getInterpolation().setInterp(Interpolations.HERMITE);
        Subtitle subtitle = clip.getSubtitle();
        subtitle.clip = clip;
        long expectedRaster = 0L;
        int previousWidth = 0;
        for (int i = 0; i <= 20; i++)
        {
            subtitle.tick = i / 2F;
            clear(target);
            UISubtitleRenderer.renderSubtitle(new MatrixStack(), batcher, subtitle);
            Texture texture = BBSModClient.getFramebuffers().framebuffers.get(Link.bbs("camera_subtitles")).getMainTexture();
            long hash = rasterHash(texture);
            if (i == 0)
            {
                expectedRaster = hash;
            }
            require(hash == expectedRaster, "Animating size changed intrinsic glyph raster");
            int width = visibleWidth(target, i == 0 || i == 20 ? "size-" + i : null);
            require(width >= previousWidth, "Hermite size animation reversed or shook");
            previousWidth = width;
        }
        require(clip.getSubtitle().surfaceWidth > clip.canvasWidth.get(), "Content was still constrained to native width");
        clip.legacyLayout.set(true);
        subtitle.tick = 5F;
        clear(target);
        UISubtitleRenderer.renderSubtitle(new MatrixStack(), batcher, subtitle);
        require(clip.layout.overlay.box.isValid(), "Legacy layout lost its bounds");
    }

    private static void framebufferMatrices()
    {
        for (int[] size : new int[][] {{1920, 1080}, {1080, 1920}, {512, 512}})
        {
            FramebufferForm form = new FramebufferForm();
            form.width.set(size[0]);
            form.height.set(size[1]);
            BodyPart part = new BodyPart("0");
            part.setForm(new AnchorForm());
            part.transform.get().translate.set(0.25D, 0.5D, 2D);
            part.transform.get().rotate.set(0.2D, 0.3D, 0.4D);
            form.parts.add(part);
            MatrixStack stack = new MatrixStack();
            stack.translate(0F, 0F, 3F);
            Matrix4f before = new Matrix4f(stack.peek().getPositionMatrix());
            MatrixCache matrices = new MatrixCache();
            new FramebufferFormRenderer(form).collectMatrices(new StubEntity(), stack, matrices, "frame", 0F);
            Matrix4f child = matrices.get("frame/0").matrix();
            require(child != null && Math.abs(child.determinant()) > 0.001F, "Framebuffer flattened the gizmo's rotation basis");
            float sx = 0.5F * Math.min(1F, size[0] / (float) size[1]);
            float sy = 0.5F * Math.min(1F, size[1] / (float) size[0]);
            require(Math.abs(child.m30() - 0.25F * sx) < 0.0001F && Math.abs(child.m31() - 0.5F * sy) < 0.0001F,
                "Framebuffer child does not match the displayed quad");
            require(Math.abs(child.m32() - 3F) < 0.0001F, "Framebuffer child depth was not projected onto the quad");
            require(stack.peek().getPositionMatrix().equals(before), "Framebuffer collection leaked its matrix stack");
        }
        System.out.println("PASS: framebuffer child paths, projected gizmo positions and intact rotation basis at landscape/portrait/square sizes");
    }

    private static Foreground foreground(Framebuffer target)
    {
        ByteBuffer pixels = MemoryUtil.memAlloc(target.textureWidth * target.textureHeight * 4);
        try (PixelReadScope read = new PixelReadScope())
        {
            mchorse.bbs_mod.graphics.Framebuffer.bindMinecraft(target);
            GL11.glReadPixels(0, 0, target.textureWidth, target.textureHeight, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            long mask = 1L;
            long alphaHash = 1L;
            int count = 0;
            for (int i = 0; i < pixels.capacity(); i += 4)
            {
                int alpha = Byte.toUnsignedInt(pixels.get(i + 3));
                alphaHash = 31L * alphaHash + alpha;
                if (alpha >= 250 && Byte.toUnsignedInt(pixels.get(i)) >= 250
                    && Byte.toUnsignedInt(pixels.get(i + 1)) >= 250 && Byte.toUnsignedInt(pixels.get(i + 2)) >= 250)
                {
                    mask = 31L * mask + i / 4;
                    count++;
                }
            }
            return new Foreground(mask, count, alphaHash);
        }
        finally
        {
            MemoryUtil.memFree(pixels);
            mchorse.bbs_mod.graphics.Framebuffer.bindMinecraft(target);
        }
    }

    private static void shadowChecks(Framebuffer target, Batcher2D batcher) throws Exception
    {
        target.resize(960, 540);
        for (int scene = 0; scene < 3; scene++)
        {
            SubtitleClip clip = new SubtitleClip();
            clip.duration.set(100);
            clip.content.text.value.set(scene == 2 ? "Mais si je quoicoubeh.\nStable glyphs" : "Mais si je quoicoubeh.");
            clip.content.size.value.set(scene == 0 ? 2.3D : 8.2D);
            clip.content.maxWidth.value.set(scene == 2 ? 52D : 0D);
            clip.layout.uniform.windowY.set(0.5D);
            clip.layout.uniform.anchorY.set(0.5D);
            clip.layout.uniform.y.set(0D);
            if (scene == 1)
            {
                clip.legacyLayout.set(true);
                clip.anchorX.set(1F);
                clip.anchorY.set(0F);
                clip.windowX.set(1F);
                clip.windowY.set(0F);
                clip.x.set(-30);
                clip.y.set(30);
            }
            else if (scene == 2)
            {
                clip.layout.uniform.rotation.set(11D);
                clip.layout.uniform.anchorX.set(1D);
                clip.layout.uniform.anchorY.set(1D);
                clip.layout.uniform.windowX.set(0.8D);
                clip.layout.uniform.windowY.set(0.8D);
            }
            Subtitle subtitle = clip.getSubtitle();
            subtitle.clip = clip;
            subtitle.tick = 20F;
            for (boolean opaque : new boolean[] {false, true})
            {
                clip.content.opaque.value.set(opaque);
                Foreground expected = null;
                Bounds expectedBounds = null;
                long expectedRaster = 0L;
                boolean changedShadow = false;
                for (int step = 0; step <= 50; step++)
                {
                    double radius = step < 49 ? step / 4D : step == 49 ? 32D : 0D;
                    clip.content.shadow.value.set(radius);
                    clear(target);
                    UISubtitleRenderer.renderSubtitle(new MatrixStack(), batcher, subtitle);
                    Foreground actual = foreground(target);
                    Texture texture = BBSModClient.getFramebuffers().framebuffers.get(Link.bbs("camera_subtitles")).getMainTexture();
                    long raster = rasterHash(texture);
                    if (expected == null)
                    {
                        expected = actual;
                        expectedBounds = bounds(clip.layout.overlay.box);
                        expectedRaster = raster;
                        require(actual.count() > 10, "No white text to verify shadow stability");
                    }
                    require(actual.mask() == expected.mask() && actual.count() == expected.count(),
                        "Shadow moved or distorted glyphs: scene=" + scene + " opaque=" + opaque + " radius=" + radius);
                    require(raster == expectedRaster, "Shadow changed intrinsic text raster");
                    require(bounds(clip.layout.overlay.box).equals(expectedBounds), "Shadow changed placement bounds or anchors");
                    changedShadow |= actual.alpha() != expected.alpha();
                    if (step == 0 || step == 32) visibleWidth(target, "shadow-" + scene + "-" + opaque + "-" + step);
                }
                require(changedShadow, "Shadow effect was disabled instead of stabilized");
            }
        }
        System.out.println("PASS: 306 fractional shadow changes preserve exact foreground pixels, intrinsic raster and anchors in soft/solid, legacy and rotated multiline layouts");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
        {
            if (this.tested || client.getOverlay() != null)
            {
                return;
            }
            this.tested = true;
            Framebuffer target = client.getFramebuffer();
            int originalWidth = target.textureWidth;
            int originalHeight = target.textureHeight;
            boolean shaders = Iris.getIrisConfig().areShadersEnabled();
            String pack = Iris.getIrisConfig().getShaderPackName().orElse(null);
            RenderSystem.getModelViewStack().pushMatrix();
            RenderSystem.getModelViewStack().identity();
            try (HudRenderScope scope = new HudRenderScope())
            {
                framebufferMatrices();
                Batcher2D batcher = new Batcher2D(new DrawContext(client, new GuiRenderState(), width, height));
                /* Submit the title screen before clearing the diagnostic target. */
                batcher.flush();
                resolutionChecks(target, batcher);
                animationChecks(target, batcher);
                formatChecks(target, batcher);
                shadowChecks(target, batcher);
                System.out.println("PASS: screen overlays at 720p/1080p/1440p/4K, gizmo bounds, Hermite size raster stability and unrestricted subtitle growth");
                if (Boolean.getBoolean("bbs.screenCheck.shaders"))
                {
                    Iris.getIrisConfig().setShaderPackName("ComplementaryReimagined_r5.9.3.zip");
                    Iris.getIrisConfig().setShadersEnabled(true);
                    Iris.getPipelineManager().destroyPipeline();
                    Iris.loadShaderpack();
                    Iris.getPipelineManager().preparePipeline(new NamespacedId("minecraft", "overworld"));
                    require(Iris.getCurrentPack().isPresent() && !Iris.isFallback(), "Shader pack did not load");
                    resolutionChecks(target, batcher);
                    animationChecks(target, batcher);
                    formatChecks(target, batcher);
                    shadowChecks(target, batcher);
                    System.out.println("PASS: screen overlay checks with Complementary shader pipeline loaded");
                }
            }
            catch (Throwable error)
            {
                System.err.println("FAIL: screen overlay resolution regression");
                error.printStackTrace();
            }
            finally
            {
                Iris.getIrisConfig().setShaderPackName(pack);
                Iris.getIrisConfig().setShadersEnabled(shaders);
                target.resize(originalWidth, originalHeight);
                mchorse.bbs_mod.graphics.Framebuffer.bindMinecraft(target);
                RenderSystem.getModelViewStack().popMatrix();
                client.scheduleStop();
            }
        }));
    }
}
