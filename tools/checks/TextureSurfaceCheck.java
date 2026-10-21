import mchorse.bbs_mod.textures.PixelRegion;
import mchorse.bbs_mod.textures.TextureProject;
import mchorse.bbs_mod.ui.dashboard.textures.TextureCanvasSurface;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.Arrays;

/** Real GPU checks for partial uploads and caller pixel-store state preservation. */
public class TextureSurfaceCheck
{
    public static void main(String[] args)
    {
        if (!GLFW.glfwInit())
        {
            throw new AssertionError("GLFW initialization failed");
        }
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        long window = GLFW.glfwCreateWindow(32, 32, "texture-check", 0L, 0L);
        if (window == 0L)
        {
            throw new AssertionError("Hidden GL context creation failed");
        }
        GLFW.glfwMakeContextCurrent(window);
        GL.createCapabilities();
        RenderSystem.initRenderThread();
        TextureCanvasSurface surface = new TextureCanvasSurface();
        ByteBuffer bytes = MemoryUtil.memAlloc(4 * 4 * 4);
        try
        {
            TextureProject project = new TextureProject();
            int[] pixels = new int[16];
            Arrays.fill(pixels, 0xff112233);
            project.initialize(4, 4, pixels, "test");
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 9);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 2);
            GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 3);
            surface.update(project);
            require(GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH) == 9, "Initial upload changed row length");
            pixels[5] = 0xffaabbcc;
            pixels[6] = 0x80102030;
            surface.invalidate(new PixelRegion(1, 1, 2, 1));
            surface.update(project);
            require(GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS) == 2, "Partial upload changed skip rows");
            require(GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS) == 3, "Partial upload changed skip pixels");
            surface.texture().bind();
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, bytes);
            require((bytes.get(20) & 255) == 0xaa && (bytes.get(21) & 255) == 0xbb && (bytes.get(22) & 255) == 0xcc,
                "Partial upload used incorrect row offset");
            require((bytes.get(27) & 255) == 128, "GPU lost alpha");
            require((bytes.get(16) & 255) == 0x11 && (bytes.get(32) & 255) == 0x11, "Partial upload changed unrelated pixels");
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "GL error during partial upload");
            System.out.println("PASS: real GPU allocation, partial row upload, RGBA and pixel-store restoration");
        }
        finally
        {
            surface.close();
            MemoryUtil.memFree(bytes);
            GLFW.glfwDestroyWindow(window);
            GLFW.glfwTerminate();
        }
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
