import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask.Shape;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask.Vector;
import mchorse.bbs_mod.effects.color.render.ColorMaskUniformScope;
import mchorse.bbs_mod.effects.color.render.iris.ColorMaskShaderTransformer;

import org.joml.Matrix4f;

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

/** Real transformed GLSL and scoped uniform checks; does not claim full shader-pack validation. */
public final class ColorMaskShaderCheck
{
    private static final String VERTEX = """
        #version 150
        in vec3 iris_Position;
        uniform mat4 iris_ModelViewMat;
        out vec2 texCoord;
        void main() { texCoord = vec2(0.5); gl_Position = vec4(iris_Position, 1.0); }
        """;
    private static final String FRAGMENT = """
        #version 150
        uniform sampler2D tex;
        uniform sampler2D normals;
        in vec2 texCoord;
        out vec4 fragColor;
        vec4 unrelated() { return texture(normals, texCoord); }
        void main() { vec4 color = texture(tex, texCoord); fragColor = color; }
        """;

    private static int compile(int type, String source)
    {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);
        require(GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) != 0, GL20.glGetShaderInfoLog(shader));

        return shader;
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static void pixels(boolean masked)
    {
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        ByteBuffer pixels = BufferUtils.createByteBuffer(16);
        GL11.glReadPixels(0, 0, 2, 2, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);

        for (int pixel = 0; pixel < 4; pixel++)
        {
            boolean green = masked && pixel % 2 == 0;
            require(Byte.toUnsignedInt(pixels.get(pixel * 4)) == (green ? 0 : 255), "Red channel / overlapping UV isolation");
            require(Byte.toUnsignedInt(pixels.get(pixel * 4 + 1)) == (green ? 255 : 0), "Green channel / mask position");
            require(Byte.toUnsignedInt(pixels.get(pixel * 4 + 3)) == 128, "Alpha preserved");
        }
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "OpenGL error");
    }

    public static void main(String[] args) throws Exception
    {
        ColorMaskShaderTransformer.Sources sources = ColorMaskShaderTransformer.transform(VERTEX, FRAGMENT);
        String dynamicVertex = VERTEX.replace("#version 150", "#version 330")
            .replace("uniform mat4 iris_ModelViewMat;", """
                layout(std140) uniform iris_DynamicTransforms {
                    mat4 ModelViewMat;
                    vec4 ColorModulator;
                    vec3 ModelOffset;
                    mat4 TextureMat;
                } iris_transforms;
                """);
        ColorMaskShaderTransformer.Sources dynamic = ColorMaskShaderTransformer.transform(dynamicVertex, FRAGMENT);
        require(dynamic.vertex().contains("iris_transforms.ModelViewMat * vec4(iris_Position"), "Iris dynamic model-view missing");
        String offsetVertex = dynamicVertex.replace("void main()", "mat4 _iris_internal_translate(vec3 offset) { return mat4(1.0); } void main()");
        ColorMaskShaderTransformer.Sources offset = ColorMaskShaderTransformer.transform(offsetVertex, FRAGMENT);
        require(offset.vertex().contains("iris_Position + iris_transforms.ModelOffset"), "Iris chunk offset missing");
        String bslFragment = FRAGMENT.replace("sampler2D tex;", "sampler2D gtexture;")
            .replace("vec4 color = texture(tex, texCoord); fragColor = color;",
                "vec4 albedo = texture(gtexture, texCoord) * vec4(1.0); fragColor = albedo;");
        ColorMaskShaderTransformer.Sources bsl = ColorMaskShaderTransformer.transform(VERTEX, bslFragment, true);
        require(bsl.equals(ColorMaskShaderTransformer.transform(VERTEX, bslFragment)), "Albedo layout was not detected automatically");
        require(bsl.fragment().contains("bbsApplyColorMask(texture(gtexture"), "BSL albedo was not patched");
        require(bsl.fragment().contains("texture(normals"), "BSL normal-map sample changed");
        String bslParallax = bslFragment.replace("fragColor = albedo;",
            "albedo = textureGrad(gtexture, texCoord, vec2(0.0), vec2(0.0)) * vec4(1.0); fragColor = albedo;");
        ColorMaskShaderTransformer.Sources parallax = ColorMaskShaderTransformer.transform(VERTEX, bslParallax, true);
        require(parallax.equals(ColorMaskShaderTransformer.transform(VERTEX, bslParallax)), "Parallax layout was not detected automatically");
        require(parallax.fragment().contains("bbsApplyColorMask(textureGrad(gtexture"), "BSL parallax albedo was not patched");
        require(sources.fragment().contains("texture(normals"), "Normal-map sample changed");

        try
        {
            ColorMaskShaderTransformer.transform(VERTEX, FRAGMENT.replace("texture(tex, texCoord)", "texture(normals, texCoord)"));
            throw new AssertionError("Unsupported albedo accepted");
        }
        catch (IllegalArgumentException expected)
        {}

        require(GLFW.glfwInit(), "GLFW unavailable");
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 2);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
        long window = GLFW.glfwCreateWindow(2, 2, "Mask check", 0L, 0L);
        require(window != 0L, "OpenGL context unavailable");

        try
        {
            GLFW.glfwMakeContextCurrent(window);
            GL.createCapabilities();
            checkRealProgram(dynamic);
            checkRealProgram(offset);
            checkGPU(sources);
            checkGPU(bsl);
            checkGPU(parallax);

            if (args.length == 2)
            {
                checkRealProgram(ColorMaskShaderTransformer.transform(Files.readString(Path.of(args[0])), Files.readString(Path.of(args[1]))));
            }
        }
        finally
        {
            GLFW.glfwDestroyWindow(window);
            GLFW.glfwTerminate();
        }
        System.out.println("Color mask GPU: AST recognition, overlapping UVs, alpha, nested scopes and cleanup passed.");
    }

    private static void checkRealProgram(ColorMaskShaderTransformer.Sources sources)
    {
        int vertex = compile(GL20.GL_VERTEX_SHADER, sources.vertex());
        int fragment = compile(GL20.GL_FRAGMENT_SHADER, sources.fragment());
        int program = GL20.glCreateProgram();
        GL20.glAttachShader(program, vertex);
        GL20.glAttachShader(program, fragment);
        GL20.glLinkProgram(program);
        require(GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) != 0, GL20.glGetProgramInfoLog(program));
        require(ColorMaskUniformScope.supports(program), "Real shader mask uniforms missing");
        GL20.glDeleteProgram(program);
        GL20.glDeleteShader(vertex);
        GL20.glDeleteShader(fragment);
        System.out.println("Real Iris entity shader compiled and linked with active mask uniforms.");
    }

    private static void checkGPU(ColorMaskShaderTransformer.Sources sources)
    {
        int vertex = compile(GL20.GL_VERTEX_SHADER, sources.vertex());
        int fragment = compile(GL20.GL_FRAGMENT_SHADER, sources.fragment());
        int program = GL20.glCreateProgram();
        GL20.glAttachShader(program, vertex);
        GL20.glAttachShader(program, fragment);
        GL20.glBindAttribLocation(program, 0, "iris_Position");
        GL20.glLinkProgram(program);
        require(GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) != 0, GL20.glGetProgramInfoLog(program));
        require(ColorMaskUniformScope.supports(program), "Mask uniforms missing");
        int vao = GL30.glGenVertexArrays();
        int buffer = GL15.glGenBuffers();
        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, new float[] {-1F,-1F,0F, 1F,-1F,0F, 1F,1F,0F, -1F,-1F,0F, 1F,1F,0F, -1F,1F,0F}, GL15.GL_STATIC_DRAW);
        GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 0, 0L);
        GL20.glEnableVertexAttribArray(0);
        int texture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        ByteBuffer red = BufferUtils.createByteBuffer(4).put((byte) 255).put((byte) 0).put((byte) 0).put((byte) 128);
        red.flip();
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 1, 1, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, red);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        int target = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, target);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 2, 2, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
        int fbo = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, target, 0);
        require(GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE, "Incomplete FBO");
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glViewport(0, 0, 2, 2);
        GL11.glDisable(GL11.GL_DITHER);
        GL20.glUseProgram(program);
        GL20.glUniformMatrix4fv(GL20.glGetUniformLocation(program, "iris_ModelViewMat"), false, new Matrix4f().get(new float[16]));
        SpatialColorMask mask = new SpatialColorMask(true, Shape.BOX, new Vector(-0.5F, 0F, 0F), Vector.ZERO, new Vector(1F, 2F, 2F), 0F);
        ColorEffects effects = new ColorEffects(0F, 1F, 120F, 1F, mask);
        pixels(false);
        try (ColorMaskUniformScope scope = new ColorMaskUniformScope(program, effects, new Matrix4f()))
        {
            pixels(true);
            try (ColorMaskUniformScope nested = new ColorMaskUniformScope(program, new ColorEffects(0F, 1F, 0F, 1F, mask), new Matrix4f()))
            {
                pixels(false);
                throw new IllegalStateException("Expected test exception");
            }
            catch (IllegalStateException expected)
            {}
            pixels(true);
        }
        pixels(false);
        SpatialColorMask rightMask = new SpatialColorMask(true, Shape.BOX, new Vector(0.5F, 0F, 0F),
            Vector.ZERO, new Vector(1F, 2F, 2F), 0F);
        SurfaceColor paint = new SurfaceColor(0F, 0F, 1F, 1F, rightMask);
        ColorEffects independent = new ColorEffects(0F, 1F, 120F, 1F, mask, paint, SurfaceColor.DISABLED);

        try (ColorMaskUniformScope scope = new ColorMaskUniformScope(program, independent, new Matrix4f()))
        {
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
            ByteBuffer colored = BufferUtils.createByteBuffer(16);
            GL11.glReadPixels(0, 0, 2, 2, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, colored);

            for (int pixel = 0; pixel < 4; pixel++)
            {
                require(Byte.toUnsignedInt(colored.get(pixel * 4)) == 0, "Paint/grade isolated red");
                require(Byte.toUnsignedInt(colored.get(pixel * 4 + 1)) == (pixel % 2 == 0 ? 255 : 0), "Left grade mask");
                require(Byte.toUnsignedInt(colored.get(pixel * 4 + 2)) == (pixel % 2 == 0 ? 0 : 255), "Right paint mask");
                require(Byte.toUnsignedInt(colored.get(pixel * 4 + 3)) == 128, "Independent paint alpha preserved");
            }
        }
        pixels(false);
        GL30.glDeleteFramebuffers(fbo);
        GL11.glDeleteTextures(texture);
        GL11.glDeleteTextures(target);
        GL15.glDeleteBuffers(buffer);
        GL30.glDeleteVertexArrays(vao);
        GL20.glDeleteProgram(program);
        GL20.glDeleteShader(vertex);
        GL20.glDeleteShader(fragment);
    }
}
