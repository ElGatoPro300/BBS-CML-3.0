package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.cubic.render.ICubicRenderer;
import mchorse.bbs_mod.cubic.render.vao.BentVaos;
import mchorse.bbs_mod.cubic.render.vao.DeformedVaos;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.color.render.ModelColorBounds;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintAlphaMask;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.ShellSpace;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.AABB;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Draws the Outline (Geometry) of a cubic model: around the body, the shell of the cubes of every group, with the layers the
 * table gives that group (the ones of the Form scope and the ones that name its limb), nested from the outermost to the
 * innermost. It takes two passes around the draw of the body: the color of the shells before it, without writing depth, so the
 * body covers what is not the rim; and the depth of every layer of each group after it (the nearest wins), so a shader pack that reads the
 * depth buffer does not take the rim for the sky. The layers that go around every cube instead of the form are drawn after the
 * body (see {@link #showsOverBody}). All of it is skipped while the shadow map of a shader pack is drawn.
 */
public final class OutlineGeometryRenderer
{
    /** What a draw that is not one of the own passes asks of the shell. */
    public enum Redraw
    {
        /** Part of the first draw of the form, in the program of the color effects: the color and the light of each layer, times the tint. */
        FIRST,
        /** A paint or a glow: the color of each layer times the tint, with the light the effect gives. */
        PAINT,
        /** The glow of the outline: white geometry with the alpha of each layer, times the tint (the color of the glow), at full light. */
        GLOW,
        /** The glint: only the opacity of each layer; the color and the textures are the ones of the effect. */
        PLAIN
    }

    /** The emission a luminous layer gives the pack, in the units of its lighting; the glow adds its intensity to it. To be tuned in game. */
    private static final float LUMINOUS_EMISSION = 1F;

    private OutlineGeometryRenderer()
    {}

    /**
     * @return whether the entity program of the shader pack in use takes the emission boost: then a luminous outline (and its glow) is
     *         drawn in the pass of the pack and the pack makes its own bloom, in the color of the outline
     */
    public static boolean packEmission()
    {
        return VanillaFormColorPass.usesPack() && PackEmission.supports(BBSShaders.program(RenderPipelines.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL));
    }

    /** The boost of a layer: its luminous base and the intensity of its glow, when it is positive. */
    static float emissionOf(OutlineGeometryStyle style)
    {
        return (style.luminous() ? LUMINOUS_EMISSION : 0F) + Math.max(0F, style.glow());
    }

    /**
     * The boost of a layer drawn with this opacity: it follows the opacity, so a luminous outline that fades with its form does not stay as bright as at 100 % (the pack adds the boost to the light
     * of the pixel, which blends with the alpha but saturates, and the outline looked almost opaque). Full from an opacity of 1, none at 0.
     */
    static float emissionOf(OutlineGeometryStyle style, float opacity)
    {
        return emissionOf(style) * Math.max(0F, Math.min(1F, opacity));
    }

    /** @return whether the model has a shell: the cubes of a cubic model and the mesh of a BOBJ one get one */
    public static boolean supports(ModelInstance instance)
    {
        return instance != null && (instance.model instanceof Model || instance.model instanceof BOBJModel bobj && bobj.getVao() != null) && !BBSRendering.isIrisShadowPass() && BBSShaders.getOutlineGeometry() != null;
    }

    /**
     * Draws the color of the shells, outermost first.
     *
     * @param stack   the stack the body is drawn with
     * @param opacity the opacity of the form, which the alpha of every style is multiplied by
     * @param light   the light coordinates the form is drawn with, which an outline that is lit takes
     * @param texture the texture of the form, whose transparency the shells follow when the style asks for it; may be {@code null}
     */
    public static void drawColor(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, float opacity, int light, Link texture)
    {
        drawColor(instance, stack, table, opacity, light, texture, null, 0);
    }

    /**
     * The same limited to the layers the predicate accepts ({@code null} for all), and hidden where a mask of the silhouette of the body is
     * set ({@code mask} is the texture, 0 for none; only the own program reads it).
     */
    public static void drawColor(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, float opacity, int light, Link texture, Predicate<OutlineGeometryStyle> only, int mask)
    {
        if (table == null || table.isEmpty() || !supports(instance))
        {
            return;
        }

        OutlineGlState saved = OutlineGlState.capture();

        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11.GL_LEQUAL);
        GlStateManager._depthMask(false);
        GlStateManager._enableCull();

        try
        {
            BBSModClient.getSoftTransparency().getFade().during(opacity * table.lowestAlpha(), () -> draw(instance, stack, table, opacity, light, true, texture, only, mask));
        }
        finally
        {
            /* The emission with the own colors of the layers ends with them: what the program of the outline draws next (the depth pass of the shells) writes none */
            OutlineGeometryPaint.emissionOff(BBSShaders.getOutlineGeometry());
            saved.restore();
        }
    }

    /** @return whether the shells are drawn with the program of the shader pack in use: only a vanilla program goes through its pipeline */
    private static boolean usesPackProgram()
    {
        return VanillaFormColorPass.usesPack() && OutlineGroupShells.packReadsMask();
    }

    /** @return whether the outline of a layer shows over the body too, so it is drawn after the body and not before it */
    public static boolean showsOverBody(OutlineGeometryStyle style)
    {
        return OutlineGeometryPaint.overBody(style) > 0F;
    }

    /** @return whether the inner lines of a layer are fading, which needs the silhouette of the body */
    public static boolean fades(OutlineGeometryStyle style)
    {
        return OutlineGeometryPaint.fades(style);
    }

    /** Writes the depth of every layer of each group where the body is not in front of it, and no color. */
    public static void drawDepth(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, Link texture)
    {
        drawDepth(instance, stack, table, texture, 0);
    }

    /** The same hidden where a mask of the silhouette of the body is set ({@code mask} is the texture, 0 for none; only the own program reads it): only what stands outside of the body writes depth. */
    public static void drawDepth(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, Link texture, int mask)
    {
        if (table == null || table.isEmpty() || !supports(instance))
        {
            return;
        }

        OutlineGlState saved = OutlineGlState.capture();

        GlStateManager._disableBlend();
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11.GL_LEQUAL);
        GlStateManager._depthMask(true);
        GlStateManager._colorMask(false, false, false, false);
        GlStateManager._enableCull();

        try
        {
            draw(instance, stack, table, 1F, LightmapTextureManager.MAX_LIGHT_COORDINATE, false, texture, null, mask);
        }
        finally
        {
            GlStateManager._colorMask(true, true, true, true);
            /* Inside a framebuffer form the extra attachments stay closed for what is not the program of the model (see FramebufferEmission) */
            FramebufferEmission.afterDraw();
            saved.restore();
        }
    }

    /**
     * Draws the shell again for an effect that redraws the form (a luminous paint, a glow): every layer, outermost first, with the
     * program the effect gives, which is a vanilla-format one like the program of a shader pack, so each layer is one color (see
     * {@link OutlineGeometryPaint#flat}) times the tint of the effect, on the white image or the texture the style asks for. Whatever
     * the effect does to the body it does here through that program.
     *
     * @param tint    the color the effect draws with: its alpha is the opacity, the rest multiplies the color of each layer
     * @param light   the light coordinates the effect draws with
     * @param redraw  what the effect asks of the shell: see {@link Redraw}
     */
    public static void redraw(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, Supplier<ShaderProgram> program, Color tint, int light, Link texture, Redraw redraw)
    {
        redraw(instance, stack, table, program, tint, light, texture, redraw, null);
    }

    /**
     * Draws the halo of the outline: every distinct pair of intensity and radius that some layer asks for is one capture of the glow of
     * the mod (a halo target, filtered by the depth of the scene, blurred and added after the shader pack), with only the layers that
     * ask for it, each in its own color. Not the emission of the body: the outline is as bright as its own options say.
     */
    public static void glow(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, float opacity, Link texture, Supplier<ShaderProgram> program)
    {
        glow(instance, stack, table, opacity, texture, program, 0);
    }

    /** @param mask the silhouette of a translucent body, which hides the faces of the outline (and of its halo) where it is set; 0 for none */
    public static void glow(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, float opacity, Link texture, Supplier<ShaderProgram> program, int mask)
    {
        if (table == null || table.isEmpty() || !supports(instance))
        {
            return;
        }

        Set<List<Object>> keys = new LinkedHashSet<>();
        Set<List<Object>> luminousKeys = new LinkedHashSet<>();
        boolean packEmission = packEmission();

        for (String limb : limbsOf(instance))
        {
            for (OutlineGeometryLayer layer : table.layersOf(limb))
            {
                /* With the bloom of the pack the positive glow is the boost of the layer: only the darkening is the glow of the mod */
                if (layer.style().glow() != 0F && !(packEmission && layer.style().glow() > 0F) && !(FramebufferEmission.filling() && layer.style().glow() > 0F && OutlineGeometryPaint.varies(layer.style(), false)))
                {
                    keys.add(List.of(layer.style().glow(), layer.style().glowRadius(), layer.style().glowTint(), false));
                }

                /* A layer whose color varies over the model (a gradient, the rainbow over the model, the sides of cubes) has no emission here: the emission is one flat color, and the overlay that shows it
                 * would paint the whole outline with it */
                /* Inside a framebuffer form with a second attachment a luminous layer emits as a glow of its own base intensity, with no halo: the pack boost it gets in the world does not reach the attachment.
                 * Those go first, so a negative glow darkens the outline after it was lit instead of the light being added over the darkening */
                if (FramebufferEmission.filling() && layer.style().luminous() && !OutlineGeometryPaint.varies(layer.style(), false))
                {
                    luminousKeys.add(List.of(LUMINOUS_EMISSION, 0F, layer.style().glowTint(), true));
                }
            }
        }

        luminousKeys.addAll(keys);
        keys = luminousKeys;

        for (List<Object> key : keys)
        {
            float intensity = (Float) key.get(0);
            float radius = (Float) key.get(1);
            int glowTint = (Integer) key.get(2);
            boolean luminousBase = (Boolean) key.get(3);
            Predicate<OutlineGeometryStyle> only = luminousBase
                ? (style) -> style.luminous() && style.glowTint() == glowTint
                : (style) -> style.glow() == intensity && style.glowRadius() == radius && style.glowTint() == glowTint;
            ColorPassPlan.Step step = new ColorPassPlan.Step(ColorPassPlan.Kind.GLOW, 1F, 1F, 1F, intensity, radius, ColorPassPlan.TintMode.MULTIPLY, List.of());

            /* The glow of the color modifiers (the halo, and the redraw at full brightness, or the darkening when the intensity is negative),
             * with the geometry of the shell alone instead of the form */
            FramebufferEmission.emissionOnly(luminousBase);
            try
            {
                ModelSurfaceColorPass.renderAddedPasses(ColorPassPlan.of(step), ModelColorBounds.of(instance.model), stack, program, new Color().set(1F, 1F, 1F, opacity), (selected, tint, light) ->
                    redraw(instance, stack, table, selected, tint, light, texture, Redraw.GLOW, only, mask));
            }
            finally
            {
                FramebufferEmission.emissionOnly(false);
            }
        }
    }

    /** The ids of the limbs of a model: the groups of a cubic one, the bones of a BOBJ one. */
    private static List<String> limbsOf(ModelInstance instance)
    {
        List<String> limbs = new ArrayList<>();

        if (instance.model instanceof Model cubic)
        {
            for (ModelGroup group : cubic.getAllGroups())
            {
                limbs.add(LimbTarget.boneId(group.id));
            }
        }
        else if (instance.model instanceof BOBJModel bobj)
        {
            for (BOBJBone bone : bobj.getArmature().orderedBones)
            {
                limbs.add(LimbTarget.boneId(bone.name));
            }
        }

        return limbs;
    }

    /** A group that the walk found and that is drawn when it is over: the group, the matrices it is drawn with and its size for the order. */
    private record PendingGroup(ModelGroup group, Matrix4f position, Matrix3f normal, float size)
    {
        /** Puts the stack where a shell of the group is drawn: around it as the geometry modifiers leave it, and as thick as without them. */
        private void place(MatrixStack stack, ModelInstance instance, float inflate)
        {
            stack.peek().getPositionMatrix().set(this.position);
            stack.peek().getNormalMatrix().set(this.normal);

            AABB box = this.group.shape == null ? null : instance.getLimbBox(this.group);

            if (box != null)
            {
                ICubicRenderer.applyShape(stack, this.group.shape.around(box, inflate / 16F));
            }
        }
    }

    /** The layers of every limb of a cubic model, each once, the outermost first (the order a limb draws its own layers in). */
    private static List<OutlineGeometryLayer> layerOrder(OutlineGeometryTable table, ModelInstance instance)
    {
        List<OutlineGeometryLayer> layers = new ArrayList<>();

        for (String limb : limbsOf(instance))
        {
            for (OutlineGeometryLayer layer : table.drawOrder(limb))
            {
                if (!layers.contains(layer))
                {
                    layers.add(layer);
                }
            }
        }

        /* Stable: layers with the same distance keep the order a limb gives them */
        layers.sort((a, b) -> Float.compare(b.inflate(), a.inflate()));

        return layers;
    }

    /** Walks the model with the renderer: the groups of a cubic model, or the mesh of a BOBJ one, turned half a turn as its body is. */
    private static void walk(ShellRenderer renderer, ModelInstance instance, MatrixStack stack)
    {
        if (instance.model instanceof Model cubic)
        {
            List<OutlineGeometryLayer> layers = layerOrder(renderer.table, instance);

            if (layers.size() <= 1)
            {
                CubicRenderer.processRenderModel(renderer, null, stack, cubic);
                renderer.flush();

                return;
            }

            /* One walk per layer, the outermost first, so a layer is painted over every group before the next one is: the shells of two layers (two outlines) nest as a whole, and
             * the shells of a group do not end up over the inner layer of another group (the order of the groups would show as the lines of one outline crossing the other) */
            try
            {
                for (OutlineGeometryLayer layer : layers)
                {
                    renderer.onlyLayer = layer;
                    CubicRenderer.processRenderModel(renderer, null, stack, cubic);
                    renderer.flush();
                }
            }
            finally
            {
                renderer.onlyLayer = null;
            }
        }
        else if (instance.model instanceof BOBJModel bobj)
        {
            stack.push();
            stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F));

            try
            {
                renderer.renderBobj(stack, bobj);
            }
            finally
            {
                stack.pop();
            }
        }
    }

    /** The same limited to the layers the predicate accepts ({@code null} for all). */
    public static void redraw(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, Supplier<ShaderProgram> program, Color tint, int light, Link texture, Redraw redraw, Predicate<OutlineGeometryStyle> only)
    {
        redraw(instance, stack, table, program, tint, light, texture, redraw, only, 0);
    }

    /** @param mask the texture of the silhouette of the body that hides the faces of the outline where it is set (0 for none); only a program that reads it uses it (see {@link OutlineCut}) */
    public static void redraw(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, Supplier<ShaderProgram> program, Color tint, int light, Link texture, Redraw redraw, Predicate<OutlineGeometryStyle> only, int mask)
    {
        if (table == null || table.isEmpty() || !supports(instance))
        {
            return;
        }

        ShaderProgram shader = program.get();

        if (shader == null)
        {
            return;
        }

        Model model = instance.model instanceof Model cubic ? cubic : null;
        OutlineGlState saved = OutlineGlState.capture();
        int bound = ShaderDrawScope.getShaderTexture(0);

        GlStateManager._enableCull();

        /* The shells of the cubes are inverted boxes: the faces that show are the far ones, with the culling of a draw (the back faces). A redraw inside the passes of the faces of a soft form (the far
         * faces first) came with the culling of the front faces and drew the near side of the shell: the glint over the outline was on other faces, in another place. The hull of a BOBJ mesh sets its own */
        int cullFace = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);

        if (instance.model instanceof Model)
        {
            GL11.glCullFace(GL11.GL_BACK);
        }

        if (redraw == Redraw.FIRST)
        {
            /* Like the own pass of the color: it does not write depth (the depth pass does), and the body in front of it hides it */
            GlStateManager._enableDepthTest();
            GlStateManager._depthFunc(GL11.GL_LEQUAL);
            GlStateManager._depthMask(false);
        }

        /* The shells of the first draw and of a paint are drawn inside the pass of the color effects, whose program (a pack's) runs them on the sample: the outline has a white texture and its color
         * in the vertices, so they go on the whole color while bbsFxLate is on, as the outline of the other forms (see ColorMaskShaderTransformer) */
        boolean late = redraw == Redraw.FIRST || redraw == Redraw.PAINT;

        if (late)
        {
            OutlineMobEffects.late(shader.getGlRef(), 1);
        }

        try
        {
            ShellRenderer renderer = new ShellRenderer(shader, true, instance, model, table, tint.a, light, true, stack, texture, tint, redraw, only, mask);

            if (redraw == Redraw.PLAIN && instance.model instanceof BOBJModel)
            {
                /* The hull of a BOBJ mesh is not cut to the texels by its geometry (it is the whole mesh pushed out): the mask of the glint, the texture of the model, cuts it as it cuts the
                 * color of the outline, or the glint would show over the layers the texture leaves empty (the hoods) */
                walk(renderer, instance, stack);
            }
            else if (redraw == Redraw.PLAIN)
            {
                /* The glint over the shell: the shell is cut to its texels by its own geometry, so the mask of the glint (the texture of the model, in the slot 1 of the own program and
                 * in the mask of a shader pack) must not cut it again: the ring that goes past the texels would lose its glint */
                int slot = ShaderDrawScope.getShaderTexture(1);

                ShaderDrawScope.setShaderTexture(1, OutlineGeometryPaint.WHITE);

                try
                {
                    GlintAlphaMask.withoutMask(() -> walk(renderer, instance, stack));
                }
                finally
                {
                    ShaderDrawScope.setShaderTexture(1, slot);
                }
            }
            else
            {
                walk(renderer, instance, stack);
            }
        }
        finally
        {
            if (late)
            {
                OutlineMobEffects.late(shader.getGlRef(), 0);
            }

            GL11.glCullFace(cullFace);
            ShaderDrawScope.setShaderTexture(0, bound);
            saved.restore();
        }
    }

    private static void draw(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, float opacity, int light, boolean color, Link texture, Predicate<OutlineGeometryStyle> only, int mask)
    {
        Model model = instance.model instanceof Model cubic ? cubic : null;

        /* Under a shader pack only a vanilla program goes through the pipeline of the pack (the one the body of the model uses),
         * with a white texture for its color; the own program would draw outside of it, and nothing would show */
        boolean pack = usesPackProgram();
        boolean opaque = !color || OutlineGeometryPaint.isOpaque(table, opacity, only);
        ShaderProgram program = pack ? OutlineGeometryPaint.packProgram(opaque) : BBSShaders.getOutlineGeometry();

        if (program == null)
        {
            return;
        }

        int bound = ShaderDrawScope.getShaderTexture(0);

        try
        {
            walk(new ShellRenderer(program, pack, instance, model, table, opacity, light, color, stack, texture, null, null, only, mask), instance, stack);
        }
        finally
        {
            /* The body is drawn with the texture it had bound before */
            ShaderDrawScope.setShaderTexture(0, bound);
        }
    }

    /**
     * Draws the shell of each group with the matrix of the group, the same way the body draws its VAO: for a group, one draw per
     * layer of its limb, each at the distance of the layer.
     */
    private static final class ShellRenderer implements ICubicRenderer
    {
        private final ShaderProgram program;
        /** Whether the program is the vanilla one of a shader pack: no uniforms of its own, so the color is the one of the vertices. */
        private final boolean pack;
        private final ModelInstance instance;
        private final Model model;
        private final OutlineGeometryTable table;
        private final float opacity;
        private final int light;
        /** The color an effect that redraws the form draws with, or {@code null} for the own passes of the outline. */
        private final Color tint;
        private final Redraw redraw;
        /** The texture of the mask of the silhouette of the body the outline is hidden by, or 0. */
        private final int mask;
        /** The layers a redraw is limited to, or {@code null} for all. */
        private final Predicate<OutlineGeometryStyle> only;
        /** The one layer this walk draws (see {@link #walk}), or {@code null} for the layers of each group. */
        private OutlineGeometryLayer onlyLayer;
        /** The groups of the walk in course, noted until {@link #flush}. */
        private final List<PendingGroup> pending = new ArrayList<>();
        private final boolean color;
        private final Link texture;
        /** The matrix of the form: what the stack holds before the transform of any group. */
        private final Matrix4f base;
        /** Paints the layers on the shells (see {@link OutlineLayerPaint}). */
        private final OutlineLayerPaint painter;
        /** Paints the layers on the hulls of the meshes (the OBJ parts), one per image they are cut by: a hull is not cut to the texels by its geometry (see {@link OutlineMeshShellDraw}). */
        private final Map<Link, OutlineLayerPaint> meshPainters = new HashMap<>();
        private final ShaderProgram paintProgram;
        private final int paintLight;

        private ShellRenderer(ShaderProgram program, boolean pack, ModelInstance instance, Model model, OutlineGeometryTable table, float opacity, int light, boolean color, MatrixStack stack, Link texture, Color tint, Redraw redraw, Predicate<OutlineGeometryStyle> only, int mask)
        {
            this.mask = mask;
            this.only = only;
            this.tint = tint;
            this.redraw = redraw;
            this.light = light;
            this.pack = pack;
            this.texture = texture;
            this.base = new Matrix4f(stack.peek().getPositionMatrix());
            this.program = program;
            this.instance = instance;
            this.model = model;
            this.table = table;
            this.opacity = opacity;
            this.color = color;
            this.painter = new OutlineLayerPaint(program, pack, instance == null ? null : ModelColorBounds.of(instance.model), color, tint, redraw, mask, light, texture, 0, this.base, instance != null && instance.model instanceof BOBJModel);
            this.paintProgram = program;
            this.paintLight = light;
        }

        /** @return the paint of the hull of the meshes of a group, cut by the image the body draws that group with */
        private OutlineLayerPaint meshPainter(ModelGroup group)
        {
            Link image = OutlineMeshShellDraw.imageOf(this.instance, group, this.texture);

            return this.meshPainters.computeIfAbsent(image, (key) -> new OutlineLayerPaint(this.paintProgram, this.pack, ModelColorBounds.of(this.instance.model), this.color, this.tint, this.redraw, this.mask, this.paintLight, key, 0, this.base, true));
        }

        /**
         * The walk only notes what each group has to draw (the group and the matrices it is drawn with): {@link #flush} draws them, the biggest first. The shells have no depth between
         * them, so the last one drawn is on top; a shell of a bigger group (the hat around a head) is further from the viewer than the one inside it, and must not be painted over it.
         */
        @Override
        public boolean renderGroup(BufferBuilder builder, MatrixStack stack, ModelGroup group, Model model)
        {
            /* The meshes of a group (the OBJ parts, each material a group of its own) have a hull of their own */
            OutlineMeshHull hull = this.instance == null ? null : this.instance.getMeshHull(group);

            if (group.cubes.isEmpty() && hull == null)
            {
                return false;
            }

            Matrix4f position = new Matrix4f(stack.peek().getPositionMatrix());
            float volume = Math.max(volumeOf(group), hull == null ? 0F : hull.volume());

            if (group.shape != null)
            {
                volume *= Math.abs(group.shape.position().determinant());
            }

            this.pending.add(new PendingGroup(group, position, new Matrix3f(stack.peek().getNormalMatrix()), (float) Math.abs(position.determinant()) * volume));

            return false;
        }

        /** Draws the groups noted since the last flush, the biggest first (the order of the walk for equal sizes), and forgets them. */
        private void flush()
        {
            if (this.pending.isEmpty())
            {
                return;
            }

            this.pending.sort((a, b) -> Float.compare(b.size(), a.size()));

            /* One stack, given the matrices of each group in turn: nothing of the groups is copied but those two matrices */
            MatrixStack drawing = new MatrixStack();

            for (PendingGroup pending : this.pending)
            {
                this.drawGroup(drawing, pending);
            }

            this.pending.clear();
        }

        /** The size of a group for the order of its shells: its biggest cube, grown by its inflate. */
        private static float volumeOf(ModelGroup group)
        {
            float biggest = 0F;

            for (ModelCube cube : group.cubes)
            {
                float volume = (cube.size.x + cube.inflate * 2F) * (cube.size.y + cube.inflate * 2F) * (cube.size.z + cube.inflate * 2F);

                biggest = Math.max(biggest, volume);
            }

            return biggest;
        }

        /** @return a shell as it goes around its limb now, bent by its joint and with the points the geometry modifiers move */
        private ModelVAO follow(ModelVAO shell, ModelGroup group, float inflate)
        {
            BoneDeform deform = group.shape == null ? null : group.shape.faces();
            AABB box = deform == null ? null : this.instance.getLimbBox(group);
            ModelVAO bent = BentVaos.of(shell, group);

            return box == null ? bent : DeformedVaos.of(bent, this.instance.limbOf(group.id), deform, new ShellSpace(box, inflate / 16F));
        }

        private void drawGroup(MatrixStack stack, PendingGroup pending)
        {
            ModelGroup group = pending.group();
            /* A group of a material of an OBJ part takes the layers of the bone it came from */
            String limb = LimbTarget.boneId(OutlineMeshShellDraw.limbOf(this.instance, group));
            OutlineMeshHull hull = this.instance == null ? null : this.instance.getMeshHull(group);
            /* The depth too is written by every layer, the nearest winning per pixel: an effect that tests against it reaches each ring */
            List<OutlineGeometryLayer> layers = this.table.drawOrder(limb);

            for (OutlineGeometryLayer layer : layers)
            {
                if (this.only != null && !this.only.test(layer.style()))
                {
                    continue;
                }

                if (this.onlyLayer != null && !layer.equals(this.onlyLayer))
                {
                    continue;
                }

                /* The opacity of this limb alone (a Color Alpha modifier on a limb, a pose) fades its outline too; an invisible limb has none. Each shell has the opacity the
                 * alphas that reach its render layers give it (see ShellOpacity) */
                float opacity = ShellOpacity.of(layer.membership(), limb, this.opacity, group.color.a);

                if (opacity <= 0F)
                {
                    continue;
                }

                pending.place(stack, this.instance, layer.inflate());

                Map<ModelGroup, ModelVAO> shells = this.instance.getOutlineShells().get(this.model, layer.inflate(), this.filtersOf(layer.style()));
                ModelVAO straight = shells.get(group);
                ModelVAO shell = this.follow(straight, group, layer.inflate());
                ModelVAO shellWalls = straight == null ? null : this.follow(straight.getWalls(), group, layer.inflate());

                if (shell != null)
                {
                    this.painter.drawLayer(stack, (program, matrices, r, g, b, a, light, overlay, faces) ->
                    {
                        OutlineGradientPaint.Vertices painted = faces == null && shell.getPositions() != null ? this.painter.vertices() : null;
                        boolean byUv = painted != null && painted.byTexture();

                        if (faces != null)
                        {
                            shell.useFaceColors(faces);
                        }
                        else if (byUv)
                        {
                            shell.useVertexUv(OutlineGradientPaint.vertexUv(painted, shell.getPositions()));
                        }
                        else if (painted != null)
                        {
                            shell.useVertexColors(OutlineGradientPaint.vertexColors(painted, shell.getPositions()));
                        }

                        try
                        {
                            GlintModelPass.fadedByLimb(opacity, () ->
                            {
                                ModelVAORenderer.render(program, shell, matrices, r, g, b, a, light, overlay);
                                this.drawWalls(program, shellWalls, matrices, painted, byUv, faces, r, g, b, a, light, overlay);
                            });
                        }
                        finally
                        {
                            if (byUv)
                            {
                                shell.clearVertexUv();
                            }
                            else if (faces != null || painted != null)
                            {
                                shell.clearFaceColors();
                            }
                        }
                    }, false, layer.style(), layer.inflate(), opacity);
                }

                if (hull != null)
                {
                    OutlineLayerPaint paint = this.meshPainter(group);

                    /* The glint over the hull: the shells of cubes are cut to their texels by their geometry, so the walk of the glint draws them with no mask (see redraw); the hull of meshes is
                     * the whole mesh pushed out, so its glint is cut by the image of its group, as the color of the hull is */
                    Link image = this.redraw == Redraw.PLAIN ? OutlineMeshShellDraw.imageOf(this.instance, group, this.texture) : null;

                    paint.drawLayer(stack, (program, matrices, r, g, b, a, light, overlay, faces) ->
                        OutlineMeshShellDraw.glintMasked(program, image, () -> GlintModelPass.fadedByLimb(opacity, () -> OutlineMeshShellDraw.draw(hull, (vao) -> this.follow(vao, group, layer.inflate()), layer.inflate(), layer.style().walls(), paint.vertices(), program, matrices, r, g, b, a, light, overlay, faces))), true, layer.style(), layer.inflate(), opacity);
                }
            }
        }

        /**
         * Draws the hull of a BOBJ mesh: every layer, outermost first, for the bones that the layer reaches (the Form scope reaches all
         * of them), each at its distance.
         */
        private void renderBobj(MatrixStack stack, BOBJModel bobj)
        {
            OutlineBobjHull hull = this.instance.getBobjHull(bobj);
            OutlineHullImages images = OutlineHullImages.current();
            List<BOBJBone> bones = bobj.getArmature().orderedBones;
            Map<OutlineGeometryLayer, boolean[]> reached = new LinkedHashMap<>();

            for (int i = 0; i < bones.size(); i++)
            {
                for (OutlineGeometryLayer layer : this.table.layersOf(LimbTarget.boneId(bones.get(i).name)))
                {
                    reached.computeIfAbsent(layer, (key) -> new boolean[bones.size()])[i] = true;
                }
            }

            List<Map.Entry<OutlineGeometryLayer, boolean[]>> order = new ArrayList<>(reached.entrySet());

            order.sort((a, b) -> Float.compare(b.getKey().inflate(), a.getKey().inflate()));
            this.painter.setImages(images);

            for (Map.Entry<OutlineGeometryLayer, boolean[]> entry : order)
            {
                OutlineGeometryLayer layer = entry.getKey();

                if (this.only != null && !this.only.test(layer.style()))
                {
                    continue;
                }

                boolean[] filter = entry.getValue();

                this.painter.drawLayer(stack, (program, matrices, r, g, b, a, light, overlay, faces) -> hull.draw(program, matrices, layer.inflate(), filter, r, g, b, a, light, overlay, faces, faces == null ? this.painter.vertices() : null, layer.style().walls(), images), true, layer.style(), layer.inflate(), ShellOpacity.of(layer.membership(), this.opacity));
            }
        }

        /**
         * The walls of the flat bones of a shell: each set of walls follows the silhouette of the texture on one side of its bone, so only the sets whose side the viewer is on are drawn (a
         * piece of the VAO each, with the plane of its face), with whatever program the draw has (the color of the outline, or the glint over it).
         */
        private void drawWalls(ShaderProgram program, ModelVAO walls, MatrixStack stack, OutlineGradientPaint.Vertices painted, boolean byUv, float[] faces, float r, float g, float b, float a, int light, int overlay)
        {
            if (walls == null || walls.getPlanes() == null || walls.getPositions() == null || walls.getPieceCount() == 0)
            {
                return;
            }

            float[] planes = walls.getPlanes();
            Matrix4f view = new Matrix4f(BBSRendering.getModelViewMatrix()).mul(stack.peek().getPositionMatrix());
            Vector3f camera = new Vector3f();

            if (Math.abs(view.determinant()) > 1.0E-12F)
            {
                view.invert().transformPosition(camera.zero());
            }

            if (faces != null)
            {
                walls.useFaceColors(faces);
            }
            else if (byUv)
            {
                walls.useVertexUv(OutlineGradientPaint.vertexUv(painted, walls.getPositions()));
            }
            else if (painted != null)
            {
                walls.useVertexColors(OutlineGradientPaint.vertexColors(painted, walls.getPositions()));
            }

            try
            {
                for (int piece = 0; piece < walls.getPieceCount(); piece++)
                {
                    /* Seen from the side across the face: the viewer is behind the plane of the face (its normal points away from the viewer: the far face of the shell is the one seen) */
                    if (planes[piece * 4] * camera.x + planes[piece * 4 + 1] * camera.y + planes[piece * 4 + 2] * camera.z - planes[piece * 4 + 3] < 0F)
                    {
                        ModelVAORenderer.render(program, walls, stack, r, g, b, a, light, overlay, piece);
                    }
                }
            }
            finally
            {
                if (byUv)
                {
                    walls.clearVertexUv();
                }
                else if (faces != null || painted != null)
                {
                    walls.clearFaceColors();
                }
            }
        }

        /** The faces that the style asks to leave out, with the texture the form is drawn with for its transparency. */
        private OutlineShellFilters filtersOf(OutlineGeometryStyle style)
        {
            /* Every side of the outline has the UV of its own face: its texture, and its transparency */
            /* The glint reads the UV as the coordinate of its pattern: it does not get the UV of an opaque texel on the ring of a flat bone, which the color under a pack needs */
            return new OutlineShellFilters(style.minBlock(), style.omitInner(), style.alphaMask() ? this.texture : null, this.pack, true, style.walls(), this.pack && this.redraw != Redraw.PLAIN);
        }
    }
}
