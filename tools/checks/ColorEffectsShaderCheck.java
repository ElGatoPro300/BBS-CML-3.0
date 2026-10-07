import org.lwjgl.BufferUtils;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Executes the shipped fragment shader in a hidden GL context and checks pixels, not a CPU replica. */
public final class ColorEffectsShaderCheck
{
    private static int compile(int type, String name) throws Exception
    {
        int shader = GL20.glCreateShader(type);

        String source = Files.readString(Path.of("src/main/resources/assets/bbs/shaders/core", name));
        source = source.replace("#moj_import <bbs:bbs_color_adjustments.glsl>",
            Files.readString(Path.of("src/main/resources/assets/bbs/shaders/include/bbs_color_adjustments.glsl")));
        source = source.replace("#moj_import <bbs:bbs_surface_color.glsl>",
            Files.readString(Path.of("src/main/resources/assets/bbs/shaders/include/bbs_surface_color.glsl")));
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);

        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE)
        {
            throw new AssertionError(GL20.glGetShaderInfoLog(shader));
        }

        return shader;
    }

    private static ByteBuffer draw(int adjustments, float brightness, float contrast, float hue, float saturation)
    {
        GL20.glUniform4f(adjustments, brightness, contrast, hue, saturation);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        ByteBuffer result = BufferUtils.createByteBuffer(16);

        GL11.glReadPixels(0, 0, 2, 2, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, result);

        if (GL11.glGetError() != GL11.GL_NO_ERROR)
        {
            throw new AssertionError("OpenGL error during grading");
        }

        return result;
    }

    private static void near(ByteBuffer pixels, int index, int expected)
    {
        int actual = Byte.toUnsignedInt(pixels.get(index));

        if (Math.abs(actual - expected) > 1)
        {
            throw new AssertionError("Channel " + index + ": expected " + expected + ", received " + actual);
        }
    }

    public static void main(String[] args) throws Exception
    {
        if (!GLFW.glfwInit())
        {
            throw new AssertionError("GLFW could not initialize");
        }

        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 2);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_FORWARD_COMPAT, GLFW.GLFW_TRUE);
        long window = GLFW.glfwCreateWindow(2, 2, "Color effects check", 0L, 0L);

        if (window == 0L)
        {
            GLFW.glfwTerminate();
            throw new AssertionError("OpenGL 3.2 context unavailable");
        }

        try
        {
            GLFW.glfwMakeContextCurrent(window);
            GL.createCapabilities();
            checkShader();
        }
        finally
        {
            GLFW.glfwDestroyWindow(window);
            GLFW.glfwTerminate();
        }
    }

    private static void checkShader() throws Exception
    {
        int vertex = compile(GL20.GL_VERTEX_SHADER, "outline_screen.vsh");
        int fragment = compile(GL20.GL_FRAGMENT_SHADER, "color_effects.fsh");
        int program = GL20.glCreateProgram();

        GL20.glAttachShader(program, vertex);
        GL20.glAttachShader(program, fragment);
        GL20.glBindAttribLocation(program, 0, "Position");
        GL20.glLinkProgram(program);

        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE)
        {
            throw new AssertionError(GL20.glGetProgramInfoLog(program));
        }

        int vao = GL30.glGenVertexArrays();
        int buffer = GL15.glGenBuffers();

        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, new float[] {-1F, -1F, 0F, 1F, -1F, 0F, 1F, 1F, 0F, -1F, -1F, 0F, 1F, 1F, 0F, -1F, 1F, 0F}, GL15.GL_STATIC_DRAW);
        GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 0, 0L);
        GL20.glEnableVertexAttribArray(0);

        int source = GL11.glGenTextures();
        int target = GL11.glGenTextures();
        int framebuffer = GL30.glGenFramebuffers();
        int[] input = {255, 0, 0, 128, 0, 255, 0, 64, 0, 0, 255, 0, 128, 128, 128, 255};
        ByteBuffer pixels = BufferUtils.createByteBuffer(16);

        for (int channel : input)
        {
            pixels.put((byte) channel);
        }

        pixels.flip();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, source);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 2, 2, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, target);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 2, 2, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, target, 0);

        if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE)
        {
            throw new AssertionError("Incomplete target");
        }

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, source);
        GL11.glViewport(0, 0, 2, 2);
        GL11.glDisable(GL11.GL_DITHER);
        GL20.glUseProgram(program);
        GL20.glUniform1i(GL20.glGetUniformLocation(program, "Sampler0"), 0);
        int adjustments = GL20.glGetUniformLocation(program, "Adjustments");

        ByteBuffer neutral = draw(adjustments, 0F, 1F, 0F, 1F);

        for (int i = 0; i < input.length; i++)
        {
            near(neutral, i, input[i]);
        }

        ByteBuffer gray = draw(adjustments, 0F, 1F, 0F, 0F);
        near(gray, 0, 54);
        near(gray, 1, 54);
        near(gray, 2, 54);
        ByteBuffer green = draw(adjustments, 0F, 1F, 1F / 3F, 1F);
        near(green, 0, 0);
        near(green, 1, 255);
        near(green, 2, 0);
        ByteBuffer midpoint = draw(adjustments, 0F, 0F, 0F, 1F);
        near(midpoint, 0, 128);
        near(midpoint, 1, 128);
        ByteBuffer bright = draw(adjustments, 1F, 1F, 0F, 1F);
        near(bright, 0, 255);
        near(bright, 1, 255);
        near(bright, 2, 255);

        ByteBuffer dark = draw(adjustments, -0.25F, 1F, 0F, 1F);
        near(dark, 0, 191);
        near(dark, 1, 0);
        ByteBuffer invertedContrast = draw(adjustments, 0F, -1F, 0F, 1F);
        near(invertedContrast, 0, 0);
        near(invertedContrast, 1, 255);
        near(invertedContrast, 2, 255);
        ByteBuffer invertedSaturation = draw(adjustments, 0F, 1F, 0F, -1F);
        near(invertedSaturation, 0, 0);
        near(invertedSaturation, 1, 108);
        near(invertedSaturation, 2, 108);

        for (ByteBuffer result : new ByteBuffer[] {gray, green, midpoint, bright, dark, invertedContrast, invertedSaturation})
        {
            for (int i = 3; i < input.length; i += 4)
            {
                near(result, i, input[i]);
            }
        }

        ByteBuffer reset = draw(adjustments, 0F, 1F, -2F, 1F);
        GL20.glUniform4f(GL20.glGetUniformLocation(program, "SurfaceTint"), 0F, 0F, 1F, 1F);
        ByteBuffer painted = draw(adjustments, 0F, 1F, 0F, 1F);
        near(painted, 0, 0);
        near(painted, 1, 0);
        near(painted, 2, 255);
        near(painted, 3, 128);
        GL20.glUniform1i(GL20.glGetUniformLocation(program, "SurfaceMode"), 2);
        GL20.glUniform4f(GL20.glGetUniformLocation(program, "SurfaceTint"), 1F, 1F, 1F, 0.5F);
        ByteBuffer emitted = draw(adjustments, 0F, 1F, 0F, 1F);
        near(emitted, 0, 255);
        near(emitted, 3, 64);
        GL20.glUniform1i(GL20.glGetUniformLocation(program, "SurfaceMode"), 0);
        GL20.glUniform4f(GL20.glGetUniformLocation(program, "SurfaceTint"), 1F, 1F, 1F, 0F);
        GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);

        for (int i = 0; i < input.length; i++)
        {
            near(reset, i, input[i]);
            near(pixels, i, input[i]);
        }

        GL30.glDeleteFramebuffers(framebuffer);
        GL11.glDeleteTextures(source);
        GL11.glDeleteTextures(target);
        GL15.glDeleteBuffers(buffer);
        GL30.glDeleteVertexArrays(vao);
        GL20.glDeleteProgram(program);
        GL20.glDeleteShader(vertex);
        GL20.glDeleteShader(fragment);
        System.out.println("Color effects GPU: neutral, hue, saturation, contrast, brightness, alpha and source preservation passed.");
    }
}
