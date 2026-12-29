import org.lwjgl.BufferUtils;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Exercises shipped visibility and halo kernels in a hidden GL context. */
public final class GlowShaderCheck
{
    private static final int SIZE = 32;

    private static void require(boolean valid, String message)
    {
        if (!valid) throw new AssertionError(message);
    }

    private static int program(String fragment) throws Exception
    {
        String vertex = "#version 150\nin vec3 Position; out vec2 uv; void main(){uv=Position.xy*0.5+0.5;gl_Position=vec4(Position,1.0);}";
        String source = Files.readString(Path.of("src/main/resources/assets/bbs/shaders/core", fragment + ".fsh"));
        for (String include : new String[] {"outline_visibility", "glow_blur"})
        {
            source = source.replace("#moj_import <bbs:" + include + ".glsl>",
                Files.readString(Path.of("src/main/resources/assets/bbs/shaders/include", include + ".glsl")));
        }
        int result = GL20.glCreateProgram();
        for (int i = 0; i < 2; i++)
        {
            int shader = GL20.glCreateShader(i == 0 ? GL20.GL_VERTEX_SHADER : GL20.GL_FRAGMENT_SHADER);
            GL20.glShaderSource(shader, i == 0 ? vertex : source);
            GL20.glCompileShader(shader);
            require(GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) != 0, GL20.glGetShaderInfoLog(shader));
            GL20.glAttachShader(result, shader);
            GL20.glDeleteShader(shader);
        }
        GL20.glBindAttribLocation(result, 0, "Position");
        GL20.glLinkProgram(result);
        require(GL20.glGetProgrami(result, GL20.GL_LINK_STATUS) != 0, GL20.glGetProgramInfoLog(result));
        return result;
    }

    private static int texture(FloatBuffer pixels)
    {
        int id = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, SIZE, SIZE, 0, GL11.GL_RGBA, GL11.GL_FLOAT, pixels);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL13.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL13.GL_CLAMP_TO_EDGE);
        return id;
    }

    private static FloatBuffer constant(float value)
    {
        FloatBuffer pixels = BufferUtils.createFloatBuffer(SIZE * SIZE * 4);
        while (pixels.hasRemaining()) pixels.put(value);
        return pixels.flip();
    }

    private static FloatBuffer draw(int shader, int target, int... sources)
    {
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, target, 0);
        require(GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE, "FBO complete");
        GL20.glUseProgram(shader);
        for (int i = 0; i < sources.length; i++)
        {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + i);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, sources[i]);
            GL20.glUniform1i(GL20.glGetUniformLocation(shader, "Sampler" + i), i);
        }
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        FloatBuffer pixels = BufferUtils.createFloatBuffer(SIZE * SIZE * 4);
        GL11.glReadPixels(0, 0, SIZE, SIZE, GL11.GL_RGBA, GL11.GL_FLOAT, pixels);
        require(GL11.glGetError() == 0, "GL error");
        return pixels;
    }

    public static void main(String[] args) throws Exception
    {
        require(GLFW.glfwInit(), "GLFW");
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        long window = GLFW.glfwCreateWindow(SIZE, SIZE, "Glow check", 0L, 0L);
        require(window != 0L, "Window");
        GLFW.glfwMakeContextCurrent(window);
        GL.createCapabilities();
        int vao = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vao);
        int vbo = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, new float[] {-1F,-1F,0F,1F,-1F,0F,1F,1F,0F,-1F,-1F,0F,1F,1F,0F,-1F,1F,0F}, GL15.GL_STATIC_DRAW);
        GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 0, 0L);
        GL20.glEnableVertexAttribArray(0);
        int visibility = program("glow_visibility");
        int blur = program("glow_blur");
        int composite = program("glow_composite");
        FloatBuffer input = constant(0F);
        input.put((16 * SIZE + 16) * 4, 4F);
        int source = texture(input);
        int behind = texture(constant(0.6F));
        int scene = texture(constant(0.4F));
        int front = texture(constant(0.2F));
        int output = texture(null);
        int horizontal = texture(null);
        int fbo = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL11.glViewport(0, 0, SIZE, SIZE);
        FloatBuffer hidden = draw(visibility, output, source, behind, scene);
        for (int i = 0; i < hidden.capacity(); i++) require(hidden.get(i) == 0F, "Occluded emission rejected");
        FloatBuffer visible = draw(visibility, output, source, front, scene);
        require(visible.get((16 * SIZE + 16) * 4) == 4F, "HDR source preserved");
        for (float radius : new float[] {4F, 12F})
        {
            GL20.glUseProgram(blur);
            GL20.glUniform2f(GL20.glGetUniformLocation(blur, "Direction"), radius / SIZE, 0F);
            draw(blur, horizontal, output);
            GL20.glUseProgram(composite);
            GL20.glUniform2f(GL20.glGetUniformLocation(composite, "Direction"), 0F, radius / SIZE);
            GL20.glUniform1f(GL20.glGetUniformLocation(composite, "Fade"), 1F);
            FloatBuffer halo = draw(composite, output, horizontal);
            require(halo.get((16 * SIZE + 16) * 4) > 0F, "Halo center");
            float distant = halo.get((16 * SIZE + 23) * 4);
            require(radius == 4F ? distant == 0F : distant > 0F, "Authored radius changes halo reach");
            for (int i = 0; i < halo.capacity(); i++) require(Float.isFinite(halo.get(i)), "Finite output");
            draw(visibility, output, source, front, scene);
        }
        for (int id : new int[] {source, behind, scene, front, output, horizontal}) GL11.glDeleteTextures(id);
        for (int id : new int[] {visibility, blur, composite}) GL20.glDeleteProgram(id);
        GL30.glDeleteFramebuffers(fbo);
        GL15.glDeleteBuffers(vbo);
        GL30.glDeleteVertexArrays(vao);
        GLFW.glfwDestroyWindow(window);
        GLFW.glfwTerminate();
        System.out.println("Glow GPU: occlusion, HDR capture, finite output and independent radius passed.");
    }
}
