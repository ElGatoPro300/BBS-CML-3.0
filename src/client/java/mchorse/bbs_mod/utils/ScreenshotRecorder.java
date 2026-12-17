package mchorse.bbs_mod.utils;

import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.OffscreenTarget;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.textures.GpuTexture;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.awt.Image;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.ClipboardOwner;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

/**
 * Screenshot recorder
 *
 * This class is responsible for taking a screenshot and saving it in
 * the screenshot's directory
 */
public class ScreenshotRecorder
{
    public File screenshots;

    public boolean take;
    public boolean toBuffer;

    public ScreenshotRecorder(File screenshots)
    {
        this.screenshots = screenshots;
        this.screenshots.mkdirs();
    }

    public File getScreenshots()
    {
        return this.screenshots;
    }

    public void takeScreenshot(File output, Texture texture)
    {
        this.takeScreenshot(output, texture.id, texture.width, texture.height);
    }

    /**
     * Take a screenshot from a texture and save it to designated file
     */
    public void takeScreenshot(File output, int texture, int width, int height)
    {
        this.saveScreenshot(this.readPixels(texture, width, height), output, width, height);
    }

    /** Take a screenshot from the current read framebuffer. */
    public void takeScreenshot(File output, int width, int height)
    {
        this.saveScreenshot(this.readPixels(-1, width, height), output, width, height);
    }

    private ByteBuffer readPixels(int texture, int width, int height)
    {
        if (width < 1 || height < 1)
        {
            throw new IllegalArgumentException("Screenshot dimensions must be positive");
        }

        if (!GlState.isOpenGl())
        {
            return this.readPixelsRenderPearl(texture, width, height);
        }

        ByteBuffer pixels = BufferUtils.createByteBuffer(Math.multiplyExact(Math.multiplyExact(width, height), 4));
        int binding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int packBuffer = GL11.glGetInteger(GL30.GL_PIXEL_PACK_BUFFER_BINDING);
        int[] parameters = {GL11.GL_PACK_ALIGNMENT, GL11.GL_PACK_ROW_LENGTH, GL11.GL_PACK_SKIP_PIXELS, GL11.GL_PACK_SKIP_ROWS};
        int[] saved = new int[parameters.length];
        for (int i = 0; i < parameters.length; i++)
        {
            saved[i] = GL11.glGetInteger(parameters[i]);
        }

        try
        {
            if (texture != -1)
            {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
                if (GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH) != width
                    || GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT) != height)
                {
                    throw new IllegalArgumentException("Screenshot dimensions do not match the source texture");
                }
            }

            GL30.glBindBuffer(GL30.GL_PIXEL_PACK_BUFFER, 0);
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
            GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, 0);
            GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, 0);
            if (texture == -1)
            {
                GL11.glReadPixels(0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            }
            else
            {
                GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            }
            return pixels;
        }
        finally
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, binding);
            GL30.glBindBuffer(GL30.GL_PIXEL_PACK_BUFFER, packBuffer);
            for (int i = 0; i < parameters.length; i++)
            {
                GL11.glPixelStorei(parameters[i], saved[i]);
            }
        }
    }

    private ByteBuffer readPixelsRenderPearl(int texture, int width, int height)
    {
        GpuTexture source = texture == -1 ? resolveCurrentColor() : GpuTextureRegistry.resolveTexture(texture);

        if (source == null || source.isClosed())
        {
            throw new IllegalStateException("Screenshot source texture is unavailable");
        }

        if (source.getWidth(0) != width || source.getHeight(0) != height)
        {
            throw new IllegalArgumentException("Screenshot dimensions do not match the source texture");
        }

        Pixels read = Texture.pixelsFromGpuTexture(source);

        if (read == null)
        {
            throw new IllegalStateException("Cannot read screenshot pixels from GPU texture");
        }

        try
        {
            ByteBuffer copy = BufferUtils.createByteBuffer(Math.multiplyExact(Math.multiplyExact(width, height), 4));

            copy.put(read.getBuffer());
            copy.flip();

            return copy;
        }
        finally
        {
            read.delete();
        }
    }

    private static GpuTexture resolveCurrentColor()
    {
        OffscreenTarget offscreen = OffscreenTarget.current();

        if (offscreen != null && offscreen.colorView() != null && !offscreen.colorView().isClosed())
        {
            return offscreen.colorView().texture();
        }

        Framebuffer fb = Framebuffer.current();

        if (fb != null && !fb.textures.isEmpty())
        {
            return fb.getMainTexture().getGpuTexture();
        }

        RenderTarget mcBound = Framebuffer.currentMinecraft();

        if (mcBound != null && mcBound.getColorTexture() != null && !mcBound.getColorTexture().isClosed())
        {
            return mcBound.getColorTexture();
        }

        Minecraft client = Minecraft.getInstance();
        RenderTarget main = client.gameRenderer != null ? client.gameRenderer.mainRenderTarget() : null;

        return main != null ? main.getColorTexture() : null;
    }

    private void saveScreenshot(ByteBuffer pixelData, File output, int width, int height)
    {
        int[] pixels = new int[width * height];
        for (int y = 0; y < height; ++y)
        {
            for (int x = 0; x < width; ++x)
            {
                int r = pixelData.get() & 255;
                int g = pixelData.get() & 255;
                int b = pixelData.get() & 255;
                int a = pixelData.get() & 255;
                pixels[(height - 1 - y) * width + x] = a << 24 | r << 16 | g << 8 | b;
            }
        }

        ScreenshotRunner runner = new ScreenshotRunner(width, height, pixels, output);
        new Thread(runner).start();
    }

    /**
     * Get screenshot file for a screenshot
     */
    public File getScreenshotFile()
    {
        return new File(this.screenshots, StringUtils.createTimestampFilename() + ".png");
    }

    /**
     * Screenshot runner
     * <p>
     * This dude right here is responsible for saving given RGB data to
     * a PNG file to given designated file.
     */
    public static class ScreenshotRunner implements Runnable, ClipboardOwner
    {
        public int width;
        public int height;

        public int[] data;
        public File destination;

        public ScreenshotRunner(int width, int height, int[] data, File destination)
        {
            this.width = width;
            this.height = height;
            this.data = data;
            this.destination = destination;
        }

        @Override
        public void lostOwnership(Clipboard clipboard, Transferable contents)
        {}

        @Override
        public void run()
        {
            try
            {
                if (this.destination == null)
                {
                    /* Windows only */
                    BufferedImage image = new BufferedImage(this.width, this.height, BufferedImage.TYPE_INT_ARGB);

                    image.setRGB(0, 0, this.width, this.height, this.data, 0, this.width);
                    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new TransferableImage(image), this);
                }
                else
                {
                    Pixels pixels = Pixels.fromIntArray(this.width, this.height, this.data);

                    PNGEncoder.writeToFile(pixels, this.destination);

                    pixels.delete();
                }

                Minecraft.getInstance().execute(UIUtils::playClick);
            }
            catch (IOException e)
            {
                e.printStackTrace();
            }
        }
    }

    public static class TransferableImage implements Transferable
    {
        private Image image;
        private DataFlavor flavor = DataFlavor.imageFlavor;

        public TransferableImage(Image image)
        {
            this.image = image;
        }

        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException
        {
            if (this.flavor.equals(flavor))
            {
                return this.image;
            }

            throw new UnsupportedFlavorException(flavor);
        }

        public DataFlavor[] getTransferDataFlavors()
        {
            return new DataFlavor[]{this.flavor};
        }

        public boolean isDataFlavorSupported(DataFlavor flavor)
        {
            return this.flavor.equals(flavor);
        }
    }
}
