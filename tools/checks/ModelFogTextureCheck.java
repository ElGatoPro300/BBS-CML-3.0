import mchorse.bbs_mod.utils.resources.ImageFormats;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.awt.Transparency;
import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.ColorModel;
import java.awt.image.ComponentColorModel;
import java.awt.image.DataBuffer;
import java.io.OutputStream;
import javax.imageio.ImageIO;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Runs the actual model shaders and the STB decoder without opening a game world. */
public class ModelFogTextureCheck
{
    public static void main(String[] args) throws Exception
    {
        System.setProperty("java.awt.headless", "true");
        writeImages(Path.of(args[0]));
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

    /** Solid 5x3 images in every supported format; TGA and PNM have no ImageIO writer. */
    private static void writeImages(Path folder) throws Exception
    {
        for (String suffix : new String[] {"png", "jpg", "jpeg", "bmp", "gif"})
        {
            writeImage(folder.resolve("rgb." + suffix), suffix, solid(BufferedImage.TYPE_INT_RGB, 0xff141e));
        }

        writeImage(folder.resolve("rgba.png"), "png", solid(BufferedImage.TYPE_INT_ARGB, 0xffff141e));

        BufferedImage gray = new BufferedImage(5, 3, BufferedImage.TYPE_BYTE_GRAY);
        ColorModel model = new ComponentColorModel(ColorSpace.getInstance(ColorSpace.CS_GRAY), true, false, Transparency.TRANSLUCENT, DataBuffer.TYPE_BYTE);
        BufferedImage grayAlpha = new BufferedImage(model, model.createCompatibleWritableRaster(5, 3), false, null);

        for (int i = 0; i < 15; i++)
        {
            gray.getRaster().setSample(i % 5, i / 5, 0, 240);
            grayAlpha.getRaster().setPixel(i % 5, i / 5, new int[] {240, 255});
        }

        writeImage(folder.resolve("gray.png"), "png", gray);
        writeImage(folder.resolve("gray_alpha.png"), "png", grayAlpha);

        /* Uncompressed true color TGA, top-left origin, pixels stored as BGR */
        byte[] header = {0, 0, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 5, 0, 3, 0, 24, 32};

        writeRaw(folder.resolve("rgb.tga"), header, new byte[] {30, 20, (byte) 255});

        for (String suffix : new String[] {"pnm", "ppm"})
        {
            writeRaw(folder.resolve("rgb." + suffix), "P6\n5 3\n255\n".getBytes(StandardCharsets.US_ASCII), new byte[] {(byte) 255, 20, 30});
        }

        writeRaw(folder.resolve("gray.pgm"), "P5\n5 3\n255\n".getBytes(StandardCharsets.US_ASCII), new byte[] {(byte) 240});
    }

    private static BufferedImage solid(int type, int color)
    {
        BufferedImage image = new BufferedImage(5, 3, type);

        for (int i = 0; i < 15; i++)
        {
            image.setRGB(i % 5, i / 5, color);
        }

        return image;
    }

    private static void writeImage(Path file, String suffix, BufferedImage image) throws Exception
    {
        require(ImageIO.write(image, suffix, file.toFile()), "No image writer: " + file);
    }

    private static void writeRaw(Path file, byte[] header, byte[] pixel) throws Exception
    {
        try (OutputStream stream = Files.newOutputStream(file))
        {
            stream.write(header);

            for (int i = 0; i < 15; i++)
            {
                stream.write(pixel);
            }
        }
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
        JsonObject config;

        try (InputStream stream = ModelFogTextureCheck.class.getResourceAsStream("/assets/bbs/shaders/core/" + name + ".json"))
        {
            config = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }

        require(config.getAsJsonArray("uniforms").asList().stream().anyMatch(value -> value.getAsJsonObject().get("name").getAsString().equals("ViewRotationMat")), name + " view uniform registration");
        String vertex = config.get("vertex").getAsString();
        String fragment = config.get("fragment").getAsString();
        int vs = compile(GL20.GL_VERTEX_SHADER, vertex + ".vsh");
        int fs = compile(GL20.GL_FRAGMENT_SHADER, fragment + ".fsh");
        int program = GL20.glCreateProgram();
        GL20.glAttachShader(program, vs);
        GL20.glAttachShader(program, fs);
        GL30.glTransformFeedbackVaryings(program, new String[] {"vertexDistance"}, GL30.GL_INTERLEAVED_ATTRIBS);
        GL20.glLinkProgram(program);
        require(GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) != 0, GL20.glGetProgramInfoLog(program));
        GL20.glUseProgram(program);
        int vao = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vao);
        int buffer = GL15.glGenBuffers();
        GL15.glBindBuffer(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, buffer);
        GL15.glBufferData(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 4L, GL15.GL_STREAM_READ);
        GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, buffer);
        GL11.glEnable(GL30.GL_RASTERIZER_DISCARD);

        for (int shape = 0; shape < 2; shape++)
        {
            for (float pitch : new float[] {0F, 0.9F})
            {
                Matrix4f view = new Matrix4f().rotateX(pitch).rotateY(0.4F);
                Matrix3f inverseView = new Matrix3f(view).invert();
                GL20.glUniformMatrix3fv(GL20.glGetUniformLocation(program, "ViewRotationMat"), false, inverseView.get(new float[9]));
                GL20.glUniform1i(GL20.glGetUniformLocation(program, "FogShape"), shape);
                GL20.glUniformMatrix4fv(GL20.glGetUniformLocation(program, "ProjMat"), false, new Matrix4f().get(new float[16]));

                for (Matrix4f model : new Matrix4f[] {new Matrix4f().translation(2F, 1F, -4F).scale(0.001F), new Matrix4f().translation(300F, 200F, -400F).scale(0.1F)})
                {
                    Vector3f position = new Vector3f(1000F, 500F, -700F);
                    Vector3f world = model.transformPosition(new Vector3f(position));
                    float expected = shape == 0 ? world.length() : Math.max((float) Math.hypot(world.x, world.z), Math.abs(world.y));
                    GL20.glUniformMatrix4fv(GL20.glGetUniformLocation(program, "ModelViewMat"), false, new Matrix4f(view).mul(model).get(new float[16]));
                    GL20.glVertexAttrib3f(GL20.glGetAttribLocation(program, "Position"), position.x, position.y, position.z);
                    GL30.glBeginTransformFeedback(GL11.GL_POINTS);
                    GL11.glDrawArrays(GL11.GL_POINTS, 0, 1);
                    GL30.glEndTransformFeedback();
                    float[] result = new float[1];
                    GL15.glGetBufferSubData(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 0L, result);
                    require(Math.abs(result[0] - expected) < 0.001F, vertex + " fog: " + result[0] + " expected " + expected);
                }
            }
        }

        require(GL11.glGetError() == GL11.GL_NO_ERROR, "OpenGL errors: " + fragment);
        GL11.glDisable(GL30.GL_RASTERIZER_DISCARD);
        GL20.glUseProgram(0);
        GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, 0);
        GL15.glDeleteBuffers(buffer);
        GL30.glDeleteVertexArrays(vao);
        GL20.glDeleteProgram(program);
        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);
    }

    private static int compile(int type, String file) throws Exception
    {
        String source = expand("bbs", "core/" + file, new HashSet<>());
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
