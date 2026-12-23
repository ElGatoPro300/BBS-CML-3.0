package mchorse.bbs_mod.spike;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.soft.PostCompositeDepth;
import mchorse.bbs_mod.cubic.render.vao.Attributes;
import mchorse.bbs_mod.effects.color.render.ColorLayerUniformScope;
import mchorse.bbs_mod.effects.color.render.ColorWorldView;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.utils.iris.IrisVertexAttributes;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryStack;

import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Temporary test of the clip-position bridge (docs/architecture/shader-modifiers-research.md, section 14.3). Not to be merged. It only runs with the environment variable
 * BBS_SHADER_SPIKE, on model forms whose name starts with "spike-holes" (holes), "spike-gold" (a new base colour, mode G) or
 * "spike-all" (both, with a bright edge drawn over the lit form, mode F). The clip positions the bound program computes (the one of the shader pack too) are captured, the holes are
 * cut in the depth with them, and the program draws where its depth is equal.
 */
public final class ShaderSpike
{
    public static final boolean ON = System.getenv("BBS_SHADER_SPIKE") != null;

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int UNIT = 15;
    private static final double LOOP_SECONDS = 10D;

    private static final String VERTEX = """
        #version 150
        in vec3 aPos;
        in vec4 aClip;
        in vec2 aUv;
        out vec3 vPos;
        out vec2 vUv;
        void main()
        {
            vPos = aPos;
            vUv = aUv;
            gl_Position = aClip;
        }
        """;

    private static final String NOISE = """
        #version 150
        uniform sampler2D uTexture;
        uniform float uCut;
        in vec3 vPos;
        in vec2 vUv;
        float hash(vec3 p)
        {
            p = fract(p * 0.3183099 + 0.1) * 17.0;
            return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
        }
        float noise(vec3 x)
        {
            vec3 i = floor(x);
            vec3 f = fract(x);
            f = f * f * (3.0 - 2.0 * f);
            return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x), mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
                mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x), mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
        }
        float left()
        {
            return noise(vPos * 7.0 + 40.0) * 0.7 + noise(vPos * 19.0 + 40.0) * 0.3 - uCut;
        }
        """;

    private static final String CUT = NOISE + """
        void main()
        {
            if (texture(uTexture, vUv).a <= 0.1) discard;
            if (left() < 0.0) discard;
        }
        """;

    /** The new base colour: gold with darker veins. */
    private static final String GOLD = """
        uniform float uGold;
        out vec4 color;
        void main()
        {
            vec4 albedo = texture(uTexture, vUv);
            if (albedo.a <= 0.1) discard;
            if (left() < 0.0) discard;
            /* The colour modifiers below the gold */
            albedo = clamp(bbsApplyEffects(albedo), 0.0, 1.0);
            float vein = smoothstep(0.55, 0.95, sin(vPos.x * 16.0 + noise(vPos * 9.0 + 40.0) * 9.0));
            float brush = 0.92 + 0.08 * noise(vec3(vPos.x * 6.0, vPos.y * 90.0, vPos.z * 6.0) + 40.0);
            vec3 gold = mix(vec3(0.98, 0.72, 0.2), vec3(0.55, 0.3, 0.06), vein) * brush;
            color = vec4(mix(albedo.rgb, gold, uGold), 1.0);
        }
        """;

    /** The edge of the holes, over what is already lit: burnt, then bright. */
    private static final String EDGE = NOISE + """
        uniform sampler2D uScene;
        uniform float uGlow;
        out vec4 color;
        void main()
        {
            if (texture(uTexture, vUv).a <= 0.1) discard;
            float d = left();
            if (d < 0.0 || d > 0.08) discard;
            vec3 lit = texelFetch(uScene, ivec2(gl_FragCoord.xy), 0).rgb;
            vec3 edge = mix(lit * 0.15, vec3(1.0, 0.35, 0.05) * uGlow, 1.0 - smoothstep(0.015, 0.035, d));
            color = vec4(mix(edge, lit, smoothstep(0.045, 0.08, d)), 1.0);
        }
        """;

    /** Only the bright line of the edge: what a pack that lights in its last passes draws with full light. */
    private static final String BAND = NOISE + """
        out vec4 color;
        void main()
        {
            if (texture(uTexture, vUv).a <= 0.1) discard;
            float d = left();
            if (d < 0.0 || d > 0.03) discard;
            color = vec4(1.0, 0.45, 0.08, 1.0);
        }
        """;

    /** Draws where the pack will read: w = 1, as the pack interpolates a UV in that same way. */
    private static final String PAINT_VERTEX = """
        #version 150
        in vec3 aPos;
        in vec2 aUv;
        in vec3 aScreen;
        uniform vec2 uShift;
        uniform mat4 uModelView;
        out vec3 vPos;
        out vec2 vUv;
        out vec3 bbsColorViewPosition;
        void main()
        {
            vPos = aPos;
            vUv = aUv;
            bbsColorViewPosition = (uModelView * vec4(aPos, 1.0)).xyz;
            gl_Position = vec4(aScreen.xy * 2.0 - 1.0 + uShift, aScreen.z, 1.0);
        }
        """;

    /**
     * Where the colour of a vertex goes in the buffer. A triangle on the screen keeps its place in the lower half. One that passes behind the camera, leaves the screen or is too
     * slanted has no good place there (it was stretched when looking from very near), so it gets a cell of its own in the upper half.
     */
    private static final String UV_VERTEX = """
        #version 150
        uniform samplerBuffer uClip;
        uniform int uTriangles;
        uniform vec2 uSize;
        out vec3 screenUv;
        void main()
        {
            int triangle = gl_VertexID / 3;
            int corner = gl_VertexID % 3;
            vec4 v[3];
            float low = 1.0e9;
            float high = -1.0e9;
            bool cell = false;
            for (int i = 0; i < 3; i++)
            {
                v[i] = texelFetch(uClip, triangle * 3 + i);
                low = min(low, v[i].w);
                high = max(high, v[i].w);
                cell = cell || abs(v[i].x) > v[i].w || abs(v[i].y) > v[i].w;
            }
            if (cell || low < 0.05 || high > low * 1.5)
            {
                int side = int(ceil(sqrt(float(uTriangles))));
                vec2 size = uSize / float(side);
                vec2 at = vec2(corner == 1 ? size.x - 5.0 : 1.5, corner == 2 ? size.y - 5.0 : 1.5);
                vec2 uv = (vec2(triangle % side, triangle / side) * size + max(at, vec2(0.5))) / uSize;
                screenUv = vec3(uv.x, 0.5 + 0.5 * uv.y, -0.999);
            }
            else
            {
                vec4 clip = v[corner];
                vec2 uv = clip.xy / clip.w * 0.5 + 0.5;
                screenUv = vec3(uv.x, uv.y * 0.5, clip.z / clip.w);
            }
            gl_Position = vec4(0.0);
        }
        """;

    /** A limb whose edge is drawn once the scene is lit. */
    private static final class Edge
    {
        private int clip;
        private int capacity;
        private int positions;
        private int uvs;
        private int texture;
        private int first;
        private int count;
        private float cut;
        /** The picture the pack was drawing this limb into, 0 without a pack. */
        private int target;
        /** Whether that picture is the scene of the pack, which its deferred passes write again. */
        private boolean scene;
    }

    /** Programs linked with the capture, by name. */
    private static final Map<Integer, String> PROGRAMS = new HashMap<>();
    private static final Set<String> LOGGED = new HashSet<>();

    private static String active = "";
    private static String full = "";
    /** How many colour effects of the stack are below the gold (the number after the + in the name). */
    private static int position;
    private static ColorPassPlan below = ColorPassPlan.EMPTY;
    private static ColorBounds belowBounds;
    private static Matrix4f belowView = new Matrix4f();
    private static final Matrix4f MODEL_VIEW = new Matrix4f();
    private static final Map<String, Integer> CHECKS = new HashMap<>();
    private static final List<Edge> EDGES = new ArrayList<>();
    private static int edges;

    private static int cutProgram;
    private static int goldProgram;
    private static int edgeProgram;
    private static int uvProgram;
    private static int bandProgram;
    private static int clipTexture;
    private static int vao;
    private static int clipBuffer;
    private static int uvBuffer;
    private static int capacity;

    private static int goldFramebuffer;
    private static int goldTexture;
    private static int goldDepth;
    private static int goldWidth;
    private static int goldHeight;

    private static int sceneFramebuffer;
    private static int copyFramebuffer;
    private static int copyTexture;
    private static int copyWidth;
    private static int copyHeight;

    private ShaderSpike()
    {}

    /** Declares the capture before a program is linked. A program with a geometry or tessellation stage is left alone. */
    public static void beforeLink(int id)
    {
        PROGRAMS.remove(id);

        if (onlyVertexAndFragment(id))
        {
            GL30.glTransformFeedbackVaryings(id, new CharSequence[] {"gl_Position"}, GL30.GL_INTERLEAVED_ATTRIBS);
        }
    }

    public static void afterLink(int id, String name)
    {
        if (!onlyVertexAndFragment(id))
        {
            log("link:" + name, "Program {} has extra stages: no capture", name);

            return;
        }

        if (GL20.glGetProgrami(id, GL20.GL_LINK_STATUS) == GL11.GL_FALSE)
        {
            /* Never the reason a program is missing: link it again as it was */
            GL30.glTransformFeedbackVaryings(id, new CharSequence[0], GL30.GL_INTERLEAVED_ATTRIBS);
            GL20.glLinkProgram(id);
            log("link:" + name, "Program {} did not link with the capture", name);

            return;
        }

        PROGRAMS.put(id, name);
    }

    private static boolean onlyVertexAndFragment(int id)
    {
        try (MemoryStack stack = MemoryStack.stackPush())
        {
            IntBuffer count = stack.mallocInt(1);
            IntBuffer shaders = stack.mallocInt(8);

            GL20.glGetAttachedShaders(id, count, shaders);

            for (int i = 0; i < count.get(0); i++)
            {
                int type = GL20.glGetShaderi(shaders.get(i), GL20.GL_SHADER_TYPE);

                if (type != GL20.GL_VERTEX_SHADER && type != GL20.GL_FRAGMENT_SHADER)
                {
                    return false;
                }
            }

            return count.get(0) > 0;
        }
    }

    /** @return the name that was active, for {@link #end} */
    public static String begin(Form form, boolean picking)
    {
        String previous = full;
        String name = form == null || picking ? "" : form.name.get().trim();

        /* The outer form is put back by end(), with its position in its name */
        activate(name.startsWith("spike-") ? name : "");

        if (!active.isEmpty())
        {
            SpikeTimer.form(kind());
        }

        return previous;
    }

    public static void end(String previous)
    {
        activate(previous);
    }

    private static void activate(String name)
    {
        int plus = name.indexOf('+');

        position = 0;
        full = name;
        active = plus < 0 ? name : name.substring(0, plus);

        if (plus >= 0)
        {
            try
            {
                position = Integer.parseInt(name.substring(plus + 1).trim());
            }
            catch (NumberFormatException ignored)
            {}
        }
    }

    private static String kind()
    {
        String[] parts = active.split("-");

        return (parts.length > 1 ? parts[1] : "?") + (BBSRendering.isIrisShadowPass() ? " shadow" : "");
    }

    public static void setModelView(MatrixStack stack)
    {
        MODEL_VIEW.set(RenderSystem.getModelViewMatrix()).mul(stack.peek().getPositionMatrix());
    }

    /** @return whether some colour effects of this draw are below the gold */
    public static boolean splits(ColorPassPlan plan)
    {
        return position > 0 && !plan.isEmpty() && !BBSRendering.isIrisShadowPass() && gold() > 0F;
    }

    /** Runs a draw with the effects above the gold only; the ones below are worked out in the colour the gold is mixed with. */
    public static void split(ColorPassPlan plan, ColorBounds bounds, MatrixStack root, Consumer<ColorPassPlan> draw)
    {
        int first = Math.min(position, plan.steps().size());

        below = new ColorPassPlan(plan.steps().subList(0, first));
        belowBounds = bounds;
        belowView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(root.peek().getPositionMatrix());
        log("split" + full, "{}: {} colour effects below the gold, {} above", full, first, plan.steps().size() - first);

        try
        {
            draw.accept(new ColorPassPlan(plan.steps().subList(first, plan.steps().size())));
        }
        finally
        {
            below = ColorPassPlan.EMPTY;
        }
    }

    private static double phase()
    {
        return (System.nanoTime() / 1.0E9D) % LOOP_SECONDS / LOOP_SECONDS;
    }

    private static float ramp(double from, double to, double value)
    {
        double x = Math.max(0D, Math.min(1D, (value - from) / (to - from)));

        return (float) (x * x * (3D - 2D * x));
    }

    /** Below 0 there are no holes. */
    private static float cut()
    {
        if (active.startsWith("spike-gold") || active.startsWith("spike-base"))
        {
            return -1F;
        }

        if (active.endsWith("still"))
        {
            return 0.42F;
        }

        double phase = phase();

        if (active.startsWith("spike-all"))
        {
            float progress = ramp(0.35D, 0.7D, phase) - ramp(0.75D, 0.98D, phase);

            return progress <= 0F ? -1F : 0.8F * progress;
        }

        return (float) (0.15D + 0.7D * (0.5D - 0.5D * Math.cos(phase * Math.PI * 2D)));
    }

    private static float gold()
    {
        if (active.contains("half"))
        {
            return 0.5F;
        }

        if (active.startsWith("spike-holes") || active.startsWith("spike-base"))
        {
            return 0F;
        }

        return active.startsWith("spike-gold") || active.endsWith("still") ? 1F : ramp(0.05D, 0.25D, phase()) - ramp(0.9D, 0.99D, phase());
    }

    /**
     * Draws a run of vertices of the limb whose VAO and program are bound.
     *
     * @return false when the caller has to draw it as always
     */
    public static boolean draw(int first, int count)
    {
        if (active.isEmpty())
        {
            return false;
        }

        SpikeTimer.time(kind(), () ->
        {
            if (!drawEffects(first, count))
            {
                GL11.glDrawArrays(GL11.GL_TRIANGLES, first, count);
            }
        });

        return true;
    }

    private static boolean drawEffects(int first, int count)
    {
        if (active.isEmpty() || count <= 0 || !GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK) || !GL11.glIsEnabled(GL11.GL_DEPTH_TEST))
        {
            return false;
        }

        boolean shadow = BBSRendering.isIrisShadowPass();
        int bound = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        String name = PROGRAMS.get(bound);
        String pass = shadow ? "shadow" : "main";

        if (name == null)
        {
            log("skip:" + bound + pass, "No capture for program {} in the {} pass: the form is drawn whole", bound, pass);

            return false;
        }

        float cut = cut();
        float gold = shadow ? 0F : gold();

        if (cut < 0F && gold <= 0F)
        {
            return false;
        }

        if (cutProgram == 0)
        {
            create();
        }

        String key = name + " #" + bound + " in the " + pass + " pass";
        boolean check = CHECKS.merge(key, 1, Integer::sum) <= 200;

        log(key + (cut >= 0F) + (gold > 0F), "Drawing with {}: holes {}, gold {}", key, cut >= 0F, gold > 0F);

        if (check)
        {
            clearErrors();
        }

        int modelVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int arrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        int positions = GL20.glGetVertexAttribi(Attributes.POSITION, GL15.GL_VERTEX_ATTRIB_ARRAY_BUFFER_BINDING);
        int uvs = GL20.glGetVertexAttribi(Attributes.TEXTURE_UV, GL15.GL_VERTEX_ATTRIB_ARRAY_BUFFER_BINDING);
        int mids = GL20.glGetVertexAttribi(IrisVertexAttributes.MID_TEXTURE_UV, GL15.GL_VERTEX_ATTRIB_ARRAY_BUFFER_BINDING);
        int albedo = RenderSystem.getShaderTexture(0);

        reserve(first + count);
        feedback(clipBuffer, 0L, count * 16L, first, count);

        if (gold > 0F)
        {
            place(positions, uvs, first, count);
            paint(goldProgram, albedo, cut, gold, count);
        }

        stamp(positions, uvs, albedo, cut, first, count);

        GL20.glUseProgram(bound);
        GL30.glBindVertexArray(modelVao);
        GL11.glDepthMask(false);
        GL11.glDepthFunc(GL11.GL_EQUAL);

        List<Integer> units = null;

        if (gold > 0F)
        {
            attribute(Attributes.TEXTURE_UV, uvBuffer);

            if (mids != 0)
            {
                attribute(IrisVertexAttributes.MID_TEXTURE_UV, uvBuffer);
            }

            units = swapTexture(albedo, goldTexture, null);

            if (units.isEmpty())
            {
                log("unit:" + key, "The texture of the form is in no unit with {}: no gold", key);
            }
        }

        GL11.glDrawArrays(GL11.GL_TRIANGLES, first, count);

        boolean edge = cut > 0F && !shadow && active.startsWith("spike-all") && BBSRendering.isRenderingWorld() && !BBSRendering.isRenderingOffscreen();
        int target = edge && BBSRendering.isIrisShadersEnabled() ? boundTarget() : 0;
        boolean scene = target != 0 && SpikeIrisTarget.isScene(target);

        if (gold > 0F && target != 0 && !isFloat(target))
        {
            /* A pack that lights in its last passes: it draws the bright line itself, with full light, so the line is seen through the water. The rest of the buffer has no alpha */
            paint(bandProgram, albedo, cut, gold, count);
            GL20.glUseProgram(bound);
            GL30.glBindVertexArray(modelVao);
            GL30.glVertexAttribI2i(Attributes.LIGHTMAP_UV, 240, 240);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, first, count);
            log("band:" + key, "The pack draws the bright line itself with {}", key);
        }

        if (gold > 0F)
        {
            swapTexture(goldTexture, albedo, units);
            attribute(Attributes.TEXTURE_UV, uvs);

            if (mids != 0)
            {
                attribute(IrisVertexAttributes.MID_TEXTURE_UV, mids);
            }
        }

        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, arrayBuffer);
        GL11.glDepthFunc(depthFunc);
        GL11.glDepthMask(true);

        if (edge)
        {
            keepEdge(positions, uvs, albedo, cut, first, count, target, scene);
        }

        if (check)
        {
            reportErrors(key);
        }

        return true;
    }

    private static void clearErrors()
    {
        for (int i = 0; i < 16 && GL11.glGetError() != GL11.GL_NO_ERROR; i++)
        {}
    }

    private static void reportErrors(String key)
    {
        int error = GL11.glGetError();

        if (error != GL11.GL_NO_ERROR)
        {
            log("error:" + error + key, "GL error {} with {}", error, key);
        }
    }

    private static void attribute(int index, int buffer)
    {
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
        GL20.glVertexAttribPointer(index, 2, GL11.GL_FLOAT, false, buffer == uvBuffer ? 12 : 0, 0L);
    }

    /** The texture the first output of the bound program goes to, or 0. Asked to OpenGL, so it is the same for every pack. */
    private static int boundTarget()
    {
        int attachment = GL11.glGetInteger(GL20.GL_DRAW_BUFFER0);

        if (attachment < GL30.GL_COLOR_ATTACHMENT0 || attachment > GL30.GL_COLOR_ATTACHMENT15)
        {
            return 0;
        }

        int type = GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER, attachment, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);

        return type == GL11.GL_TEXTURE ? GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER, attachment, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME) : 0;
    }

    /** Gives every vertex its place in the colour buffer. */
    private static void place(int positions, int uvs, int first, int count)
    {
        int[] viewport = new int[4];
        int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + UNIT);

        int previous = GL11.glGetInteger(GL31.GL_TEXTURE_BINDING_BUFFER);

        GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, clipTexture);
        GL20.glUseProgram(uvProgram);
        GL20.glUniform1i(GL20.glGetUniformLocation(uvProgram, "uClip"), UNIT);
        GL20.glUniform1i(GL20.glGetUniformLocation(uvProgram, "uTriangles"), count / 3);
        GL20.glUniform2f(GL20.glGetUniformLocation(uvProgram, "uSize"), viewport[2], viewport[3]);
        source(clipBuffer, positions, uvs, first);
        /* The buffer cannot be an input while it is written */
        GL20.glDisableVertexAttribArray(3);
        feedback(uvBuffer, first * 12L, count * 12L, 0, count);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, uvBuffer);
        GL20.glVertexAttribPointer(3, 3, GL11.GL_FLOAT, false, 0, first * 12L);
        GL20.glEnableVertexAttribArray(3);
        GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, previous);
        GL13.glActiveTexture(unit);
    }

    /** Puts a texture in every unit that has the other one (or in the given units). */
    private static List<Integer> swapTexture(int from, int to, List<Integer> given)
    {
        int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        List<Integer> units = given == null ? new ArrayList<>() : given;

        for (int i = 0; i < 16; i++)
        {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + i);

            if (given == null ? GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D) == from : given.contains(i))
            {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, to);

                if (given == null)
                {
                    units.add(i);
                }
            }
        }

        GL13.glActiveTexture(unit);

        return units;
    }

    private static void reserve(int count)
    {
        if (capacity >= count)
        {
            return;
        }

        int previous = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);

        capacity = Math.max(count, 4096);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, clipBuffer);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, capacity * 16L, GL15.GL_STREAM_COPY);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, uvBuffer);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, capacity * 12L, GL15.GL_STREAM_COPY);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previous);
    }

    /** Binds the VAO of the test: positions, clip positions and UV of a run of vertices. */
    private static void source(int clip, int positions, int uvs, int first)
    {
        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, positions);
        GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 0, first * 12L);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, clip);
        GL20.glVertexAttribPointer(1, 4, GL11.GL_FLOAT, false, 0, 0L);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, uvs);
        GL20.glVertexAttribPointer(2, 2, GL11.GL_FLOAT, false, 0, first * 8L);
    }

    /** The bound program runs over the vertices and its output goes to the buffer; nothing is drawn. */
    private static void feedback(int buffer, long offset, long size, int first, int count)
    {
        int generic = GL11.glGetInteger(GL30.GL_TRANSFORM_FEEDBACK_BUFFER_BINDING);
        int indexed = GL30.glGetIntegeri(GL30.GL_TRANSFORM_FEEDBACK_BUFFER_BINDING, 0);

        GL30.glBindBufferRange(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, buffer, offset, size);
        GL11.glEnable(GL30.GL_RASTERIZER_DISCARD);
        GL30.glBeginTransformFeedback(GL11.GL_POINTS);
        GL11.glDrawArrays(GL11.GL_POINTS, first, count);
        GL30.glEndTransformFeedback();
        GL11.glDisable(GL30.GL_RASTERIZER_DISCARD);
        GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, indexed);
        GL15.glBindBuffer(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, generic);
    }

    /** Runs with a program of the test, its texture in a unit of its own, and puts back what it touched. */
    private static void with(int program, int albedo, float cut, Runnable draw)
    {
        int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);

        GL13.glActiveTexture(GL13.GL_TEXTURE0 + UNIT);

        int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int sampler = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);

        GL33.glBindSampler(UNIT, 0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, albedo);
        GL20.glUseProgram(program);
        GL20.glUniform1i(GL20.glGetUniformLocation(program, "uTexture"), UNIT);
        GL20.glUniform1f(GL20.glGetUniformLocation(program, "uCut"), cut);
        draw.run();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL33.glBindSampler(UNIT, sampler);
        GL13.glActiveTexture(unit);
    }

    /** Writes the depth of what is left of the limb, at the captured positions. */
    private static void stamp(int positions, int uvs, int albedo, float cut, int first, int count)
    {
        source(clipBuffer, positions, uvs, first);

        with(cutProgram, albedo, cut, () ->
        {
            try (MemoryStack stack = MemoryStack.stackPush())
            {
                ByteBuffer mask = stack.malloc(4);

                GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, mask);
                GL11.glColorMask(false, false, false, false);
                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, count);
                GL11.glColorMask(mask.get(0) != 0, mask.get(1) != 0, mask.get(2) != 0, mask.get(3) != 0);
            }
        });
    }

    /** Draws the new colour of the limb into the screen-size buffer (the VAO of the test is bound). */
    private static void paint(int program, int albedo, float cut, float gold, int count)
    {
        GL30.glBindVertexArray(vao);

        int[] viewport = new int[4];

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);

        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        boolean blend = GL30.glIsEnabledi(GL11.GL_BLEND, 0);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);

        /* The lower half is the screen, the upper one the cells of UV_VERTEX */
        resizeGold(viewport[2], viewport[3] * 2);

        try (MemoryStack stack = MemoryStack.stackPush())
        {
            ByteBuffer mask = stack.malloc(4);

            GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, mask);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, goldFramebuffer);
            GL11.glViewport(0, 0, viewport[2], viewport[3] * 2);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDepthMask(true);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL30.glDisablei(GL11.GL_BLEND, 0);
            GL11.glColorMask(true, true, true, true);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            /* A pixel of the border that nothing covers reads this: a plain gold, never a hole */
            GL30.glClearBufferfv(GL11.GL_COLOR, 0, program == goldProgram ? new float[] {0.9F, 0.64F, 0.17F, 1F} : new float[] {0F, 0F, 0F, 0F});
            GL30.glClearBufferfv(GL11.GL_DEPTH, 0, new float[] {1F});

            with(program, albedo, cut, () ->
            {
                try (MemoryStack matrices = MemoryStack.stackPush())
                {
                    GL20.glUniformMatrix4fv(GL20.glGetUniformLocation(program, "uModelView"), false, MODEL_VIEW.get(matrices.mallocFloat(16)));
                }

                GL20.glUniform1f(GL20.glGetUniformLocation(program, "uGold"), gold);

                int shift = GL20.glGetUniformLocation(program, "uShift");

                try (ColorLayerUniformScope layers = program == goldProgram && !below.isEmpty() ? new ColorLayerUniformScope(program, below, belowBounds, belowView, ColorWorldView::current) : null)
                {
                    if (program == goldProgram)
                    {
                        /* One texel of colour past every edge: the pack reads there on the border of a triangle, and it was a thin line along the diagonal of a face */
                        for (int i = 0; i < 4; i++)
                        {
                            GL20.glUniform2f(shift, ((i & 1) == 0 ? -2F : 2F) / goldWidth, ((i & 2) == 0 ? -2F : 2F) / goldHeight);
                            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, count);
                        }

                        GL30.glClearBufferfv(GL11.GL_DEPTH, 0, new float[] {1F});
                    }

                    GL20.glUniform2f(shift, 0F, 0F);
                    GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, count);
                }
            });

            GL11.glColorMask(mask.get(0) != 0, mask.get(1) != 0, mask.get(2) != 0, mask.get(3) != 0);
        }

        GL11.glDepthFunc(depthFunc);
        GL11.glDepthMask(depthMask);
        toggle(GL11.GL_CULL_FACE, cull);

        if (blend)
        {
            GL30.glEnablei(GL11.GL_BLEND, 0);
        }

        if (scissor)
        {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
        }

        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        GL11.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
    }

    private static int texture(int format, int width, int height, int type)
    {
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int id = GL11.glGenTextures();

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, format, width, height, 0, GL11.GL_RGBA, type, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAX_LEVEL, 0);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);

        return id;
    }

    private static void resizeGold(int width, int height)
    {
        if (goldWidth == width && goldHeight == height)
        {
            return;
        }

        GL11.glDeleteTextures(goldTexture);
        GL30.glDeleteRenderbuffers(goldDepth);
        goldWidth = width;
        goldHeight = height;
        goldTexture = texture(GL11.GL_RGBA8, width, height, GL11.GL_UNSIGNED_BYTE);
        goldDepth = GL30.glGenRenderbuffers();

        int previous = GL11.glGetInteger(GL30.GL_RENDERBUFFER_BINDING);

        GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, goldDepth);
        GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, GL30.GL_DEPTH_COMPONENT32F, width, height);
        GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, previous);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, goldFramebuffer);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, goldTexture, 0);
        GL30.glFramebufferRenderbuffer(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_RENDERBUFFER, goldDepth);
    }

    /* The bright edge (mode F) */

    private static void keepEdge(int positions, int uvs, int albedo, float cut, int first, int count, int target, boolean scene)
    {
        if (edges >= 4096)
        {
            return;
        }

        if (edges == EDGES.size())
        {
            Edge added = new Edge();

            added.clip = GL15.glGenBuffers();
            EDGES.add(added);
        }

        Edge edge = EDGES.get(edges);
        int read = GL11.glGetInteger(GL31.GL_COPY_READ_BUFFER);
        int write = GL11.glGetInteger(GL31.GL_COPY_WRITE_BUFFER);

        edges += 1;
        GL15.glBindBuffer(GL31.GL_COPY_READ_BUFFER, clipBuffer);
        GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, edge.clip);

        if (edge.capacity < count)
        {
            edge.capacity = count;
            GL15.glBufferData(GL31.GL_COPY_WRITE_BUFFER, count * 16L, GL15.GL_STREAM_COPY);
        }

        GL31.glCopyBufferSubData(GL31.GL_COPY_READ_BUFFER, GL31.GL_COPY_WRITE_BUFFER, 0L, 0L, count * 16L);
        GL15.glBindBuffer(GL31.GL_COPY_READ_BUFFER, read);
        GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, write);
        edge.positions = positions;
        edge.uvs = uvs;
        edge.texture = albedo;
        edge.cut = cut;
        edge.target = target;
        edge.scene = scene;
        edge.first = first;
        edge.count = count;
    }

    /** Before the water: the scene is lit without a pack, and with one that lights before its translucents. */
    public static void beforeTranslucents()
    {
        if (!BBSRendering.isIrisShadowPass())
        {
            SpikeTimer.frame();
        }

        SpikeTimer.time("all", ShaderSpike::edgesBeforeTranslucents);
    }

    private static void edgesBeforeTranslucents()
    {
        if (edges == 0 || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        if (!BBSRendering.isIrisShadersEnabled())
        {
            Framebuffer main = MinecraftClient.getInstance().getFramebuffer();

            drawEdges(main.getColorAttachment(), main.getDepthAttachment(), 1.2F, "no pack, before the water", 0);
            edges = 0;

            return;
        }

        int[] scene = SpikeIrisTarget.scene();

        if (scene == null)
        {
            return;
        }

        /* The scene of the pack is read after its deferred passes; a forward program (Sildur's) keeps its forms lit in a picture of its own, and the water goes over it */
        Set<Integer> targets = new HashSet<>();

        for (int i = 0; i < edges; i++)
        {
            targets.add(EDGES.get(i).target);
        }

        boolean late = false;

        for (int target : targets)
        {
            int color = target;

            for (int i = 0; i < edges; i++)
            {
                if (EDGES.get(i).target == target && EDGES.get(i).scene)
                {
                    color = scene[0];
                }
            }

            if (color != 0 && isFloat(color))
            {
                drawEdges(color, scene[1], 4F, "pack, before the water, in " + (color == target ? "the picture of the form" : "the scene"), target);
            }
            else
            {
                late = true;
                log("late" + color, "This pack has no lit picture before the water: the edge goes after the pack");
            }
        }

        if (!late)
        {
            edges = 0;
        }
    }

    /** After the pack composed the frame: what could not be drawn before the water. */
    public static void afterPack()
    {
        if (edges > 0 && BBSRendering.isIrisShadersEnabled())
        {
            Framebuffer main = MinecraftClient.getInstance().getFramebuffer();
            boolean depth = new PostCompositeDepth().restoreInto(main);

            log("depth" + depth, "Depth of the pack put back for the edge: {}", depth);
            SpikeTimer.time("all", () -> drawEdges(main.getColorAttachment(), main.getDepthAttachment(), 1.2F, "pack, after it", -1));
        }

        edges = 0;
    }

    private static boolean isFloat(int texture)
    {
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);

        int type = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL30.GL_TEXTURE_RED_TYPE);

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);

        return type == GL11.GL_FLOAT;
    }

    private static void drawEdges(int color, int depth, float glow, String where, int target)
    {
        boolean check = CHECKS.merge("edge " + where, 1, Integer::sum) <= 200;

        if (check)
        {
            clearErrors();
        }

        int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int modelVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int arrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        boolean blend = GL30.glIsEnabledi(GL11.GL_BLEND, 0);
        int[] viewport = new int[4];

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + UNIT - 1);

        int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int sampler = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);

        GL33.glBindSampler(UNIT - 1, 0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, color);

        int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, sceneFramebuffer);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, color, 0);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depth, 0);

        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);

        log("edge:" + where + color, "Edge drawn: {} ({}x{}, framebuffer complete: {})", where, width, height, status == GL30.GL_FRAMEBUFFER_COMPLETE);

        if (status == GL30.GL_FRAMEBUFFER_COMPLETE)
        {
            try (MemoryStack stack = MemoryStack.stackPush())
            {
                ByteBuffer mask = stack.malloc(4);

                GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, mask);
                GL11.glColorMask(true, true, true, true);
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
                resizeCopy(width, height);
                GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, sceneFramebuffer);
                GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copyFramebuffer);
                GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, sceneFramebuffer);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, copyTexture);
                GL11.glViewport(0, 0, width, height);
                GL30.glDisablei(GL11.GL_BLEND, 0);
                GL11.glDisable(GL11.GL_CULL_FACE);
                GL11.glEnable(GL11.GL_DEPTH_TEST);
                GL11.glDepthFunc(GL11.GL_LEQUAL);
                GL11.glDepthMask(false);

                for (int i = 0; i < edges; i++)
                {
                    Edge edge = EDGES.get(i);

                    if (target != -1 && edge.target != target)
                    {
                        continue;
                    }

                    source(edge.clip, edge.positions, edge.uvs, edge.first);
                    with(edgeProgram, edge.texture, edge.cut, () ->
                    {
                        GL20.glUniform1i(GL20.glGetUniformLocation(edgeProgram, "uScene"), UNIT - 1);
                        GL20.glUniform1f(GL20.glGetUniformLocation(edgeProgram, "uGlow"), glow);
                        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, edge.count);
                    });
                }

                GL11.glColorMask(mask.get(0) != 0, mask.get(1) != 0, mask.get(2) != 0, mask.get(3) != 0);
            }
        }

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, sceneFramebuffer);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, 0, 0);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, 0, 0);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL33.glBindSampler(UNIT - 1, sampler);
        GL13.glActiveTexture(unit);
        GL20.glUseProgram(program);
        GL30.glBindVertexArray(modelVao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, arrayBuffer);
        GL11.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        GL11.glDepthFunc(depthFunc);
        GL11.glDepthMask(depthMask);
        toggle(GL11.GL_DEPTH_TEST, depthTest);
        toggle(GL11.GL_CULL_FACE, cull);
        toggle(GL11.GL_SCISSOR_TEST, scissor);

        if (blend)
        {
            GL30.glEnablei(GL11.GL_BLEND, 0);
        }

        if (check)
        {
            reportErrors("edge " + where);
        }
    }

    private static void toggle(int state, boolean on)
    {
        if (on)
        {
            GL11.glEnable(state);
        }
        else
        {
            GL11.glDisable(state);
        }
    }

    private static void resizeCopy(int width, int height)
    {
        if (copyWidth == width && copyHeight == height)
        {
            return;
        }

        GL11.glDeleteTextures(copyTexture);
        copyWidth = width;
        copyHeight = height;
        copyTexture = texture(GL30.GL_RGBA16F, width, height, GL11.GL_FLOAT);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, copyFramebuffer);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, copyTexture, 0);
    }

    private static int link(String vertex, String fragment, String output)
    {
        int id = GL20.glCreateProgram();

        GL20.glAttachShader(id, shader(GL20.GL_VERTEX_SHADER, vertex));

        if (fragment != null)
        {
            GL20.glAttachShader(id, shader(GL20.GL_FRAGMENT_SHADER, fragment));
        }

        GL20.glBindAttribLocation(id, 0, "aPos");
        GL20.glBindAttribLocation(id, 1, "aClip");
        GL20.glBindAttribLocation(id, 2, "aUv");
        GL20.glBindAttribLocation(id, 3, "aScreen");

        if (output != null)
        {
            GL30.glTransformFeedbackVaryings(id, new CharSequence[] {output}, GL30.GL_INTERLEAVED_ATTRIBS);
        }

        GL20.glLinkProgram(id);

        if (GL20.glGetProgrami(id, GL20.GL_LINK_STATUS) == GL11.GL_FALSE)
        {
            throw new IllegalStateException(GL20.glGetProgramInfoLog(id));
        }

        return id;
    }

    private static void create()
    {
        int previousVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);

        ColorLimits limits = ColorLimits.compiled();
        String mask = include("bbs_color_mask").replace("const int BBS_FX = 4;", "const int BBS_FX = " + limits.shaderEffects() + ";")
            .replace("const int BBS_FX_MASKS = 4;", "const int BBS_FX_MASKS = " + limits.masksPerEffect() + ";");

        goldProgram = link(PAINT_VERTEX, NOISE + include("bbs_color_adjustments") + include("bbs_surface_color") + mask + GOLD, null);
        edgeProgram = link(VERTEX, EDGE, null);
        bandProgram = link(PAINT_VERTEX, BAND, null);
        uvProgram = link(UV_VERTEX, null, "screenUv");
        vao = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vao);

        for (int i = 0; i < 4; i++)
        {
            GL20.glEnableVertexAttribArray(i);
        }

        GL30.glBindVertexArray(previousVao);
        clipBuffer = GL15.glGenBuffers();
        uvBuffer = GL15.glGenBuffers();
        goldFramebuffer = GL30.glGenFramebuffers();
        sceneFramebuffer = GL30.glGenFramebuffers();
        copyFramebuffer = GL30.glGenFramebuffers();
        reserve(4096);

        int previousTexture = GL11.glGetInteger(GL31.GL_TEXTURE_BINDING_BUFFER);

        clipTexture = GL11.glGenTextures();
        GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, clipTexture);
        GL31.glTexBuffer(GL31.GL_TEXTURE_BUFFER, GL30.GL_RGBA32F, clipBuffer);
        GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, previousTexture);
        cutProgram = link(VERTEX, CUT, null);
    }

    private static String include(String name)
    {
        try (InputStream stream = ShaderSpike.class.getResourceAsStream("/assets/bbs/shaders/include/" + name + ".glsl"))
        {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8) + "\n";
        }
        catch (IOException e)
        {
            throw new IllegalStateException(e);
        }
    }

    private static int shader(int type, String source)
    {
        int id = GL20.glCreateShader(type);

        GL20.glShaderSource(id, source);
        GL20.glCompileShader(id);

        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE)
        {
            throw new IllegalStateException(GL20.glGetShaderInfoLog(id));
        }

        return id;
    }

    private static void log(String key, String message, Object... values)
    {
        if (LOGGED.add(key))
        {
            LOGGER.info("[ShaderSpike] " + message, values);
        }
    }
}
