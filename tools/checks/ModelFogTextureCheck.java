import mchorse.bbs_mod.utils.resources.ImageFormats;
import mchorse.bbs_mod.utils.resources.Pixels;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Runs the actual model shaders and the STB decoder without opening a game world. */
public class ModelFogTextureCheck
{
    public static void main(String[] args) throws Exception
    {
        checkImages(Path.of(args[0]));
        require(GLFW.glfwInit(), "GLFW initialization");
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
        long window = GLFW.glfwCreateWindow(8, 8, "Model fog check", 0L, 0L);
        require(window != 0L, "Hidden GL context");
        GLFW.glfwMakeContextCurrent(window);
        GL.createCapabilities();

        try
        {
            checkShader("model");
            checkShader("surface_emission");
            checkShader("surface_darkening");
            checkShader("glow_capture");
        }
        finally
        {
            GLFW.glfwDestroyWindow(window);
            GLFW.glfwTerminate();
        }

        System.out.println("PASS: scaled/translated models, both fog shapes, camera rotation, emission/darkening/glow shader linkage and texture decoding");
    }

    private static void checkImages(Path folder) throws Exception
    {
        try (Stream<Path> files = Files.list(folder))
        {
            for (Path file : files.toList())
            {
                require(ImageFormats.isImage(file.toString()), "Texture extension: " + file);
                require(ImageFormats.isImage(file.toString().toUpperCase() + "?cache=1#image"), "URL/case handling");

                try (InputStream stream = Files.newInputStream(file))
                {
                    Pixels pixels = Pixels.fromPNGStream(stream);

                    try
                    {
                        require(pixels.width == 5 && pixels.height == 3, "Dimensions: " + file);
                        require(pixels.getColor(14).r > 0.8F, "Pixel decoding: " + file);
                        require(pixels.getColor(14).a > 0.99F, "Opaque channel: " + file);
                    }
                    finally
                    {
                        pixels.delete();
                    }
                }
            }
        }

        for (String path : new String[] {"a.jpg.mcmeta", "a.png/", "folder.jpg/file.txt", "file.webp", "file.txt?name=a.jpg"})
        {
            require(!ImageFormats.isImage(path), "Unsupported path: " + path);
        }

        require(!ImageFormats.isImage(null), "Null path");
        System.out.println("PASS: PNG, JPG/JPEG, BMP, TGA, GIF, PNM/PPM/PGM and grayscale/alpha textures");
    }

    private static void checkShader(String name) throws Exception
    {
        String vertex = name.equals("model") ? "model" : "surface_emission";
        String fragment = name.equals("surface_darkening") ? "surface_emission" : name;
        String defines = name.equals("surface_darkening") ? "#define BBS_SURFACE_DARKENING\n" : "";
        int vs = compile(GL20.GL_VERTEX_SHADER, vertex + ".vsh", defines);
        int fs = compile(GL20.GL_FRAGMENT_SHADER, fragment + ".fsh", defines);
        int program = GL20.glCreateProgram();
        GL20.glAttachShader(program, vs);
        GL20.glAttachShader(program, fs);
        GL30.glTransformFeedbackVaryings(program, new String[] {"sphericalVertexDistance", "cylindricalVertexDistance"}, GL30.GL_INTERLEAVED_ATTRIBS);
        GL20.glLinkProgram(program);
        require(GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) != 0, GL20.glGetProgramInfoLog(program));
        GL20.glUseProgram(program);
        List<Integer> blocks = new ArrayList<>();
        int dynamic = bindBlock(program, "DynamicTransforms", blocks);
        int projection = bindBlock(program, "Projection", blocks);
        bindBlock(program, "Fog", blocks);
        bindBlock(program, "Lighting", blocks);
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, projection);
        GL15.glBufferSubData(GL31.GL_UNIFORM_BUFFER, 0L, new Matrix4f().get(new float[16]));
        int vao = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vao);
        int buffer = GL15.glGenBuffers();
        GL15.glBindBuffer(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, buffer);
        GL15.glBufferData(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 8L, GL15.GL_STREAM_READ);
        GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, buffer);
        GL11.glEnable(GL30.GL_RASTERIZER_DISCARD);

        for (int shape = 0; shape < 2; shape++)
        {
            for (float pitch : new float[] {0F, 0.9F})
            {
                Matrix4f view = new Matrix4f().rotateX(pitch).rotateY(0.4F);
                Matrix3f inverseView = new Matrix3f(view).invert();
                GL20.glUniformMatrix3fv(GL20.glGetUniformLocation(program, "ViewRotationMat"), false, inverseView.get(new float[9]));


                for (Matrix4f model : new Matrix4f[] {new Matrix4f().translation(2F, 1F, -4F).scale(0.001F), new Matrix4f().translation(300F, 200F, -400F).scale(0.1F)})
                {
                    Vector3f position = new Vector3f(1000F, 500F, -700F);
                    Vector3f world = model.transformPosition(new Vector3f(position));
                    float expected = shape == 0 ? world.length() : Math.max((float) Math.hypot(world.x, world.z), Math.abs(world.y));
                    GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, dynamic);
                    GL15.glBufferSubData(GL31.GL_UNIFORM_BUFFER, 0L, new Matrix4f(view).mul(model).get(new float[16]));
                    GL20.glVertexAttrib3f(GL20.glGetAttribLocation(program, "Position"), position.x, position.y, position.z);
                    GL30.glBeginTransformFeedback(GL11.GL_POINTS);
                    GL11.glDrawArrays(GL11.GL_POINTS, 0, 1);
                    GL30.glEndTransformFeedback();
                    float[] result = new float[2];
                    GL15.glGetBufferSubData(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 0L, result);
                    require(Math.abs(result[shape] - expected) < 0.001F, vertex + " fog: " + result[shape] + " expected " + expected);
                }
            }
        }

        require(GL11.glGetError() == GL11.GL_NO_ERROR, "OpenGL errors: " + fragment);
        GL11.glDisable(GL30.GL_RASTERIZER_DISCARD);
        GL20.glUseProgram(0);
        GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, 0);
        for (int block : blocks) GL15.glDeleteBuffers(block);
        GL15.glDeleteBuffers(buffer);
        GL30.glDeleteVertexArrays(vao);
        GL20.glDeleteProgram(program);
        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);
    }

    private static int bindBlock(int program, String name, List<Integer> blocks)
    {
        int index = GL31.glGetUniformBlockIndex(program, name);
        if (index == GL31.GL_INVALID_INDEX) return 0;
        int slot = blocks.size();
        int buffer = GL15.glGenBuffers();
        blocks.add(buffer);
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, buffer);
        GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, new float[GL31.glGetActiveUniformBlocki(program, index, GL31.GL_UNIFORM_BLOCK_DATA_SIZE) / 4], GL15.GL_DYNAMIC_DRAW);
        GL31.glUniformBlockBinding(program, index, slot);
        GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, slot, buffer);
        return buffer;
    }

    private static int compile(int type, String file, String defines) throws Exception
    {
        String[] location = file.split(":", 2);
        String namespace = location.length == 2 ? location[0] : "bbs";
        String path = location[location.length - 1];
        String source = expand(namespace, path.startsWith("core/") ? path : "core/" + path, new HashSet<>());
        source = source.replaceFirst("(#version[^\\r\\n]*\\R)", "$1" + defines);
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);
        require(GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) != 0, file + ": " + GL20.glGetShaderInfoLog(shader));

        return shader;
    }

    private static String expand(String namespace, String path, Set<String> seen) throws Exception
    {
        String resource = "/assets/" + namespace + "/shaders/" + path;

        if (!seen.add(resource))
        {
            return "";
        }

        String source;

        try (InputStream stream = ModelFogTextureCheck.class.getResourceAsStream(resource))
        {
            require(stream != null, "Shader resource: " + resource);
            source = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

        if (path.startsWith("include/"))
        {
            source = source.replaceAll("(?m)^#version[^\\r\\n]*", "");
        }

        Matcher matcher = Pattern.compile("#moj_import <([^>]+)>").matcher(source);
        StringBuffer output = new StringBuffer();

        while (matcher.find())
        {
            String[] parts = matcher.group(1).split(":", 2);
            String included = expand(parts.length == 2 ? parts[0] : "minecraft", "include/" + parts[parts.length - 1], seen);
            matcher.appendReplacement(output, Matcher.quoteReplacement(included));
        }

        matcher.appendTail(output);

        return output.toString();
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
