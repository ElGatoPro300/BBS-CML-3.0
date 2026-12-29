import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.effects.color.render.ColorLayerUniformScope;
import mchorse.bbs_mod.effects.color.render.ColorMaskUniformScope;
import mchorse.bbs_mod.effects.color.render.iris.ColorMaskShaderTransformer;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskLayer;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskOp;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskShape;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskSpace;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskVolume;

import org.joml.Matrix4d;
import org.joml.Matrix4f;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.util.List;

/**
 * Real transformed GLSL for the colour modifiers: a 2x2 target with a red texture, a tint or a grade drawn with masks of
 * every shape and operation, and the count restored when the scope closes. It does not claim shader-pack validation.
 */
public final class ColorLayersShaderCheck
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
        in vec2 texCoord;
        out vec4 fragColor;
        void main() { vec4 color = texture(tex, texCoord); fragColor = color; }
        """;

    private static final int[] RED = {255, 0, 0};
    private static final int[] GREEN = {0, 255, 0};
    private static final int[] BLUE = {0, 0, 255};

    private static int failures;

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + message);
        }
    }

    private static int compile(int type, String source)
    {
        int shader = GL20.glCreateShader(type);

        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);

        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == 0)
        {
            throw new AssertionError(GL20.glGetShaderInfoLog(shader));
        }

        return shader;
    }

    private static ColorMaskVolume box(double px, double py, double pz, double sx, double sy, double sz)
    {
        return new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.MODEL, px, py, pz, 0D, 0D, 0D, sx, sy, sz, 0F, false);
    }

    private static ColorMaskLayer layer(ColorMaskVolume volume, ColorMaskOp op, boolean invert, float strength)
    {
        return new ColorMaskLayer(volume, op, invert, strength);
    }

    private static ColorPassPlan tint(float r, float g, float b, float strength, ColorPassPlan.TintMode mode, ColorMaskLayer... masks)
    {
        return new ColorPassPlan(List.of(new ColorPassPlan.Step(ColorPassPlan.Kind.TINT, r, g, b, strength, mode, List.of(masks))));
    }

    /** Pixel order of glReadPixels: bottom-left, bottom-right, top-left, top-right. */
    private static void expect(String name, int program, ColorPassPlan plan, int[]... colors) throws Exception
    {
        expectIn(name, program, plan, null, colors);
    }

    private static void expectIn(String name, int program, ColorPassPlan plan, ColorBounds bounds, int[]... colors) throws Exception
    {
        try (ColorLayerUniformScope scope = new ColorLayerUniformScope(null, plan, bounds, new Matrix4f()))
        {
            HiddenGl.upload(program);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);

            ByteBuffer pixels = BufferUtils.createByteBuffer(16);

            GL11.glReadPixels(0, 0, 2, 2, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);

            for (int pixel = 0; pixel < 4; pixel++)
            {
                for (int channel = 0; channel < 3; channel++)
                {
                    int actual = Byte.toUnsignedInt(pixels.get(pixel * 4 + channel));

                    require(Math.abs(actual - colors[pixel][channel]) <= 1, name + ": pixel " + pixel + " channel " + channel + " was " + actual + ", expected " + colors[pixel][channel]);
                }

                require(Byte.toUnsignedInt(pixels.get(pixel * 4 + 3)) == 128, name + ": alpha preserved");
            }
        }
    }

    /** A redraw of the form for a modifier (mode 2 a glow, mode 3 a luminous paint): raw RGBA, since alpha carries the weight; where the weight is 0 the fragment is discarded and the cleared pixel stays. */
    private static void expectSurface(String name, int program, SurfaceColor surface, int mode, ColorPassPlan layers, int[]... rgba) throws Exception
    {
        try (ColorMaskUniformScope legacy = new ColorMaskUniformScope(new ColorEffects(0F, 1F, 0F, 1F, SpatialColorMask.DISABLED), new Matrix4f(), surface, mode);
            ColorLayerUniformScope scope = new ColorLayerUniformScope(null, layers, null, new Matrix4f()))
        {
            HiddenGl.upload(program);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);

            ByteBuffer pixels = BufferUtils.createByteBuffer(16);

            GL11.glReadPixels(0, 0, 2, 2, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);

            for (int pixel = 0; pixel < 4; pixel++)
            {
                for (int channel = 0; channel < 4; channel++)
                {
                    int actual = Byte.toUnsignedInt(pixels.get(pixel * 4 + channel));

                    require(Math.abs(actual - rgba[pixel][channel]) <= 1, name + ": pixel " + pixel + " channel " + channel + " was " + actual + ", expected " + rgba[pixel][channel]);
                }
            }
        }
    }

    public static void main(String[] args) throws Exception
    {
        ColorMaskShaderTransformer.Sources sources = ColorMaskShaderTransformer.transform(VERTEX, FRAGMENT);

        try (HiddenGl context = new HiddenGl("Layers check", 2))
        {
            run(sources);

            /* The same expectations with the arrays at the size of a higher limit: the strides of the masks change */
            ColorLimits.compile(new ColorLimits(8, 8));
            BBSUniforms.rebuildColorFx(8, 8);
            run(ColorMaskShaderTransformer.transform(VERTEX, FRAGMENT));
            ColorLimits.compile(ColorLimits.DEFAULT);
        }

        if (failures != 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("Color layers GPU: tints, grades, shapes, operations, strength, invert and cleanup passed.");
    }

    private static void run(ColorMaskShaderTransformer.Sources sources) throws Exception
    {
        int vertex = compile(GL20.GL_VERTEX_SHADER, sources.vertex());
        int fragment = compile(GL20.GL_FRAGMENT_SHADER, sources.fragment());
        int program = GL20.glCreateProgram();

        GL20.glAttachShader(program, vertex);
        GL20.glAttachShader(program, fragment);
        GL20.glBindAttribLocation(program, 0, "iris_Position");
        GL20.glLinkProgram(program);

        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == 0)
        {
            throw new AssertionError(GL20.glGetProgramInfoLog(program));
        }

        require(ColorLayerUniformScope.supports(HiddenGl.wrap(program)), "the layer uniforms exist in the transformed program");

        int vao = GL30.glGenVertexArrays();
        int buffer = GL15.glGenBuffers();

        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, new float[] {-1F, -1F, 0F, 1F, -1F, 0F, 1F, 1F, 0F, -1F, -1F, 0F, 1F, 1F, 0F, -1F, 1F, 0F}, GL15.GL_STATIC_DRAW);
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
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glViewport(0, 0, 2, 2);
        GL11.glDisable(GL11.GL_DITHER);
        GL20.glUseProgram(program);
        GL20.glUniformMatrix4fv(GL20.glGetUniformLocation(program, "iris_ModelViewMat"), false, new Matrix4f().get(new float[16]));

        ColorMaskLayer left = layer(box(-0.5D, 0D, 0D, 1D, 4D, 4D), ColorMaskOp.UNION, false, 1F);
        ColorMaskLayer right = layer(box(0.5D, 0D, 0D, 1D, 4D, 4D), ColorMaskOp.UNION, false, 1F);
        ColorMaskLayer top = layer(box(0D, 0.5D, 0D, 4D, 1D, 4D), ColorMaskOp.INTERSECT, false, 1F);

        expect("no plan", program, ColorPassPlan.EMPTY, RED, RED, RED, RED);
        expect("an unmasked tint (multiply by green)", program, tint(0F, 1F, 0F, 1F, ColorPassPlan.TintMode.MULTIPLY), new int[] {0, 0, 0}, new int[] {0, 0, 0}, new int[] {0, 0, 0}, new int[] {0, 0, 0});
        expect("a tint replaced by blue, on the left", program, tint(0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, left), BLUE, RED, BLUE, RED);
        expect("a tint with half strength", program, tint(0F, 0F, 1F, 0.5F, ColorPassPlan.TintMode.REPLACE, left), new int[] {128, 0, 128}, RED, new int[] {128, 0, 128}, RED);
        expect("a tint added", program, tint(0F, 0.5F, 0F, 1F, ColorPassPlan.TintMode.ADD, right), RED, new int[] {255, 128, 0}, RED, new int[] {255, 128, 0});
        expect("two masks, union", program, tint(0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, left, right), BLUE, BLUE, BLUE, BLUE);
        expect("two masks, intersection with the top", program, tint(0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, left, top), RED, RED, BLUE, RED);
        expect("two masks, subtraction", program, tint(0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE,
            layer(box(0D, 0D, 0D, 4D, 4D, 4D), ColorMaskOp.UNION, false, 1F), layer(box(0.5D, 0D, 0D, 1D, 4D, 4D), ColorMaskOp.SUBTRACT, false, 1F)), BLUE, RED, BLUE, RED);
        expect("an inverted mask", program, tint(0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, layer(box(-0.5D, 0D, 0D, 1D, 4D, 4D), ColorMaskOp.UNION, true, 1F)), RED, BLUE, RED, BLUE);
        expect("a mask with half strength", program, tint(0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, layer(box(-0.5D, 0D, 0D, 1D, 4D, 4D), ColorMaskOp.UNION, false, 0.5F)), new int[] {128, 0, 128}, RED, new int[] {128, 0, 128}, RED);

        /* Paint, before lighting: positive blends toward the colour, negative darkens by the amount and toward the colour */
        ColorPassPlan paintLeft = new ColorPassPlan(List.of(new ColorPassPlan.Step(ColorPassPlan.Kind.PAINT, 0F, 0F, 1F, 0.5F, ColorPassPlan.TintMode.MULTIPLY, List.of(left))));
        ColorPassPlan paintFull = new ColorPassPlan(List.of(new ColorPassPlan.Step(ColorPassPlan.Kind.PAINT, 0F, 0F, 1F, 1F, ColorPassPlan.TintMode.MULTIPLY, List.of(left))));
        ColorPassPlan darken = new ColorPassPlan(List.of(new ColorPassPlan.Step(ColorPassPlan.Kind.PAINT, 0F, 0F, 0F, -0.5F, ColorPassPlan.TintMode.MULTIPLY, List.of(right))));

        expect("a paint at half intensity on the left", program, paintLeft, new int[] {128, 0, 128}, RED, new int[] {128, 0, 128}, RED);
        expect("a paint at full intensity on the left", program, paintFull, BLUE, RED, BLUE, RED);
        expect("a negative paint darkens on the right", program, darken, RED, new int[] {64, 0, 0}, RED, new int[] {64, 0, 0});

        ColorMaskVolume triangle = new ColorMaskVolume(ColorMaskShape.TRIANGLE, ColorMaskSpace.MODEL, 0D, 0D, 0D, 0D, 0D, 0D, 2D, 2D, 2D, 0F, false);

        expect("a triangle mask (the base is in, the apex side is out)", program, tint(0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, layer(triangle, ColorMaskOp.UNION, false, 1F)), BLUE, BLUE, RED, RED);

        /* The pivot: a box of 2 turned 90 degrees around a point 1 block to its right ends up at (1, -1), covering the bottom right pixel only */
        ColorMaskVolume pivoted = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.MODEL, 0D, 0D, 0D, 0D, 0D, 90D, 2D, 2D, 4D, 0F, false, 1D, 0D, 0D);

        expect("a mask turned around a pivot", program, tint(0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, layer(pivoted, ColorMaskOp.UNION, false, 1F)), RED, BLUE, RED, RED);

        /* The WORLD space: the view is 10 blocks east of the world origin, so the right half of the quad is x 10 to 11 */
        ColorMaskVolume worldRight = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.WORLD, 10.5D, 0D, 0D, 0D, 0D, 0D, 1D, 4D, 4D, 0F, false);

        try (ColorLayerUniformScope world = new ColorLayerUniformScope(null, tint(0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, layer(worldRight, ColorMaskOp.UNION, false, 1F)), null, new Matrix4f(), () -> new Matrix4d().translate(10D, 0D, 0D)))
        {
            HiddenGl.upload(program);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);

            ByteBuffer pixels = BufferUtils.createByteBuffer(16);

            GL11.glReadPixels(0, 0, 2, 2, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);

            int[][] expected = {RED, BLUE, RED, BLUE};

            for (int pixel = 0; pixel < 4; pixel++)
            {
                for (int channel = 0; channel < 3; channel++)
                {
                    require(Math.abs(Byte.toUnsignedInt(pixels.get(pixel * 4 + channel)) - expected[pixel][channel]) <= 1, "a WORLD mask follows the world, not the view: pixel " + pixel + " channel " + channel);
                }
            }
        }

        /* The Texture shape: a 2x2 image with only its top-left texel white masks only the top-left pixel */
        int image = GL11.glGenTextures();

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, image);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 2, 2, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, new int[] {0xFFFFFFFF, 0xFF000000, 0xFF000000, 0xFF000000});
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);

        Link heart = Link.create("bbs:test/heart.png");
        ColorMaskVolume picture = new ColorMaskVolume(ColorMaskShape.TEXTURE, ColorMaskSpace.MODEL, 0D, 0D, 0D, 0D, 0D, 0D, 2D, 2D, 2D, 0F, false);
        ColorMaskLayer picked = new ColorMaskLayer(picture, ColorMaskOp.UNION, false, 1F, heart);

        try (ColorLayerUniformScope images = new ColorLayerUniformScope(null, tint(0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, picked), null, new Matrix4f(), null, (link) -> link == heart ? image : 0))
        {
            /* The scope only gives the image to a program of the game: what it does then */
            BBSUniforms.colorFx().setVecAt("bbsFxShape", 0, ColorMaskShape.TEXTURE.ordinal(), 0F, 1F);
            GL13.glActiveTexture(GL13.GL_TEXTURE5);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, image);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL20.glUniform1i(GL20.glGetUniformLocation(program, "bbsMaskTexture"), 5);
            HiddenGl.upload(program);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);

            ByteBuffer pixels = BufferUtils.createByteBuffer(16);

            GL11.glReadPixels(0, 0, 2, 2, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);

            int[][] expected = {RED, RED, BLUE, RED};

            for (int pixel = 0; pixel < 4; pixel++)
            {
                for (int channel = 0; channel < 3; channel++)
                {
                    require(Math.abs(Byte.toUnsignedInt(pixels.get(pixel * 4 + channel)) - expected[pixel][channel]) <= 1, "a Texture mask follows the white of its image: pixel " + pixel + " channel " + channel);
                }
            }
        }

        ColorMaskLayer missing = new ColorMaskLayer(picture, ColorMaskOp.UNION, false, 1F);

        expect("a Texture mask with no image masks nothing", program, tint(0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, missing), RED, RED, RED, RED);
        GL11.glDeleteTextures(image);

        ColorMaskVolume lowerHalf = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.MODEL, 0D, -1D, 0D, 0D, 0D, 0D, 4D, 1D, 4D, 0F, true);

        expect("a mask anchored to the bottom stands on its position", program, tint(0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, layer(lowerHalf, ColorMaskOp.UNION, false, 1F)), BLUE, BLUE, RED, RED);

        ColorBounds tall = new ColorBounds(-1D, -1D, -1D, 1D, 1D, 1D);
        ColorBounds wide = new ColorBounds(-4D, -0.25D, -4D, 4D, 0.25D, 4D);
        ColorMaskVolume formLeft = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.FORM, -0.25D, 0D, 0D, 0D, 0D, 0D, 0.5D, 1D, 1D, 0F, false);
        ColorMaskVolume formFloor = new ColorMaskVolume(ColorMaskShape.BOX, ColorMaskSpace.FORM, 0D, 0D, 0D, 0D, 0D, 0D, 1D, 0.5D, 1D, 0F, true);
        ColorMaskLayer formWhole = layer(ColorMaskVolume.WHOLE_FORM, ColorMaskOp.UNION, false, 1F);

        expectIn("a FORM mask covers the whole form by default", program, tint(0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, formWhole), tall, BLUE, BLUE, BLUE, BLUE);
        expectIn("a FORM mask moves by fractions of the bounds", program, tint(0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, layer(formLeft, ColorMaskOp.UNION, false, 1F)), tall, BLUE, RED, BLUE, RED);
        expectIn("a FORM mask follows a wide, flat form", program, tint(0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, layer(formLeft, ColorMaskOp.UNION, false, 1F)), wide, RED, RED, RED, RED);
        expectIn("a FORM mask anchored to the bottom stands on the bounds", program, tint(0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, layer(formFloor, ColorMaskOp.UNION, false, 1F)), tall, BLUE, BLUE, RED, RED);

        ColorMaskVolume ball = new ColorMaskVolume(ColorMaskShape.ELLIPSOID, ColorMaskSpace.MODEL, 0D, 0D, 0D, 0D, 0D, 0D, 1.2D, 1.2D, 4D, 0F, false);

        expect("an ellipsoid mask (the corners of its box are out)", program, tint(0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, layer(ball, ColorMaskOp.UNION, false, 1F)), RED, RED, RED, RED);

        ColorPassPlan grade = new ColorPassPlan(List.of(new ColorPassPlan.Step(ColorPassPlan.Kind.GRADE, 0F, 1F, 120F, 1F, ColorPassPlan.TintMode.MULTIPLY, List.of(right))));

        expect("a grade (hue 120 turns red to green) on the right", program, grade, RED, GREEN, RED, GREEN);

        ColorPassPlan both = new ColorPassPlan(List.of(
            new ColorPassPlan.Step(ColorPassPlan.Kind.TINT, 0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, List.of(left)),
            new ColorPassPlan.Step(ColorPassPlan.Kind.GRADE, 0F, 1F, 120F, 1F, ColorPassPlan.TintMode.MULTIPLY, List.of(right))
        ));

        expect("a tint and a grade together", program, both, BLUE, GREEN, BLUE, GREEN);

        ColorPassPlan.Step blue = new ColorPassPlan.Step(ColorPassPlan.Kind.TINT, 0F, 0F, 1F, 1F, ColorPassPlan.TintMode.REPLACE, List.of());
        ColorPassPlan.Step turned = new ColorPassPlan.Step(ColorPassPlan.Kind.GRADE, 0F, 1F, 120F, 1F, ColorPassPlan.TintMode.MULTIPLY, List.of());

        expect("a tint above a grade: the grade turns the blue of the tint", program, new ColorPassPlan(List.of(blue, turned)), RED, RED, RED, RED);
        expect("a grade above a tint: the tint replaces what the grade left", program, new ColorPassPlan(List.of(turned, blue)), BLUE, BLUE, BLUE, BLUE);

        /* The redraws: the weight of the masks of the effect lands in the alpha */
        SurfaceColor green = new SurfaceColor(0F, 1F, 0F, 1F, SpatialColorMask.DISABLED);
        ColorPassPlan onLeft = ColorPassPlan.of(new ColorPassPlan.Step(ColorPassPlan.Kind.LUMINOUS, 0F, 1F, 0F, 1F, ColorPassPlan.TintMode.MULTIPLY, List.of(left)));
        ColorPassPlan onRight = ColorPassPlan.of(new ColorPassPlan.Step(ColorPassPlan.Kind.GLOW, 0F, 1F, 0F, 1F, ColorPassPlan.TintMode.MULTIPLY, List.of(right)));
        ColorPassPlan everywhere = ColorPassPlan.of(new ColorPassPlan.Step(ColorPassPlan.Kind.LUMINOUS, 0F, 1F, 0F, 1F, ColorPassPlan.TintMode.MULTIPLY, List.of()));

        expectSurface("a luminous paint on the left", program, green, 3, onLeft, new int[] {0, 255, 0, 128}, new int[] {0, 0, 0, 0}, new int[] {0, 255, 0, 128}, new int[] {0, 0, 0, 0});
        expectSurface("a luminous paint without masks", program, green, 3, everywhere, new int[] {0, 255, 0, 128}, new int[] {0, 255, 0, 128}, new int[] {0, 255, 0, 128}, new int[] {0, 255, 0, 128});
        expectSurface("a glow on the right (the texture times the colour)", program, new SurfaceColor(1F, 1F, 1F, 1F, SpatialColorMask.DISABLED), 2, onRight,
            new int[] {0, 0, 0, 0}, new int[] {255, 0, 0, 128}, new int[] {0, 0, 0, 0}, new int[] {255, 0, 0, 128});

        /* The count is back to zero outside the scope */
        HiddenGl.upload(program);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);

        ByteBuffer pixels = BufferUtils.createByteBuffer(16);

        GL11.glReadPixels(0, 0, 2, 2, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);

        for (int pixel = 0; pixel < 4; pixel++)
        {
            require(Byte.toUnsignedInt(pixels.get(pixel * 4)) == 255 && Byte.toUnsignedInt(pixels.get(pixel * 4 + 1)) == 0, "no effect stays active after the scope");
        }

        require(GL11.glGetError() == GL11.GL_NO_ERROR, "OpenGL error");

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
