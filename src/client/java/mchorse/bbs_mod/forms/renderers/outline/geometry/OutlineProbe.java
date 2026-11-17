package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.Pair;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;

import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

import javax.imageio.ImageIO;

/**
 * TEMPORARY measurement (to be removed): renders the tree of a form that has body parts once more with the picking pass (a throwaway {@link StencilMap}) into a mask target, and writes to
 * the output how long it took, which forms it drew, how much of the screen the silhouette covers and whether the GL complained. It only runs when the file {@code outline_probe.on} exists in the
 * game folder, at most once a second, and it draws nothing on the screen.
 */
public final class OutlineProbe
{
    private static boolean running;
    private static long lastRun;
    private static long lastCheck;
    private static boolean enabled;
    private static int dumped;

    private OutlineProbe()
    {}

    private static boolean enabled()
    {
        long now = System.nanoTime();

        if (now - lastCheck > 2_000_000_000L)
        {
            lastCheck = now;
            enabled = new File(MinecraftClient.getInstance().runDirectory, "outline_probe.on").exists();
        }

        return enabled;
    }

    public static void maybeRun(FormRenderer<?> renderer, Form form, FormRenderingContext context)
    {
        if (running || context.stencilMap != null || form.parts.getAllTyped().isEmpty() || !enabled())
        {
            return;
        }

        long now = System.nanoTime();

        if (now - lastRun < 1_000_000_000L)
        {
            return;
        }

        lastRun = now;
        running = true;

        FormRenderingContext probe = context.probeCopy();
        StencilMap map = new StencilMap();

        map.setup();
        probe.stencilMap = map;

        int errorBefore = GL11.glGetError();
        Throwable error = null;
        int mask = 0;
        long time = 0L;

        try
        {
            GL11.glFinish();

            long start = System.nanoTime();

            mask = OutlineBodyMask.render(() -> renderer.render(probe));

            GL11.glFinish();
            time = System.nanoTime() - start;
        }
        catch (Throwable e)
        {
            error = e;
        }
        finally
        {
            running = false;
        }

        int errorAfter = GL11.glGetError();
        Set<String> tree = new LinkedHashSet<>();
        Set<String> drawn = new LinkedHashSet<>();

        collect(form, tree);

        for (Pair<Form, String> pair : map.indexMap.values())
        {
            if (pair != null && pair.a != null)
            {
                drawn.add(pair.a.getClass().getSimpleName());
            }
        }

        System.out.println("[BBS outline probe] form=" + form.getClass().getSimpleName() + " ms=" + String.format("%.2f", time / 1.0E6D) + " tree=" + tree + " picked=" + drawn
            + " coverage=" + (mask == 0 ? "no mask" : coverage(mask)) + " glBefore=" + errorBefore + " glAfter=" + errorAfter + (error == null ? "" : " ERROR=" + error));

        if (error != null)
        {
            error.printStackTrace();
        }
    }

    private static void collect(Form form, Collection<String> into)
    {
        into.add(form.getClass().getSimpleName());

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                collect(part.getForm(), into);
            }
        }
    }

    /** Writes the mask as a picture (white where the silhouette is) in the folder outline_probe of the game folder. */
    private static void dump(ByteBuffer buffer, int w, int h)
    {
        try
        {
            BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);

            for (int y = 0; y < h; y++)
            {
                for (int x = 0; x < w; x++)
                {
                    boolean on = (buffer.get((y * w + x) * 4 + 3) & 255) > 0;

                    image.setRGB(x, h - 1 - y, on ? 0xFFFFFF : 0x000000);
                }
            }

            File folder = new File(MinecraftClient.getInstance().runDirectory, "outline_probe");

            folder.mkdirs();
            ImageIO.write(image, "png", new File(folder, "mask_" + dumped + ".png"));
            dumped++;
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** @return the share of the screen the mask covers and its box, read back from the texture */
    private static String coverage(int texture)
    {
        Framebuffer main = MinecraftClient.getInstance().getFramebuffer();
        int w = main.textureWidth;
        int h = main.textureHeight;
        ByteBuffer buffer = MemoryUtil.memAlloc(w * h * 4);
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        try
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);

            long covered = 0L;
            int minX = w;
            int minY = h;
            int maxX = -1;
            int maxY = -1;

            for (int y = 0; y < h; y++)
            {
                for (int x = 0; x < w; x++)
                {
                    if ((buffer.get((y * w + x) * 4 + 3) & 255) > 0)
                    {
                        covered++;
                        minX = Math.min(minX, x);
                        minY = Math.min(minY, y);
                        maxX = Math.max(maxX, x);
                        maxY = Math.max(maxY, y);
                    }
                }
            }

            if (covered > 0L && dumped < 15)
            {
                dump(buffer, w, h);
            }

            return String.format("%.3f%% of %dx%d, box=[%d,%d..%d,%d]", 100D * covered / (w * (double) h), w, h, minX, minY, maxX, maxY);
        }
        finally
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
            MemoryUtil.memFree(buffer);
        }
    }
}
