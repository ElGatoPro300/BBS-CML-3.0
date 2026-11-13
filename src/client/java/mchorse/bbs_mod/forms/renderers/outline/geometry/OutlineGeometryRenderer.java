package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.cubic.render.ICubicRenderer;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.effects.color.render.ColorShaders;
import mchorse.bbs_mod.effects.color.render.MaskedModelColorPass;
import mchorse.bbs_mod.effects.color.render.ModelColorBounds;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackBodyMask;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintAlphaMask;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGradient;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineTextureMode;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.util.ArrayList;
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
 * depth buffer does not take the rim for the sky. Both are skipped while the shadow map of a shader pack is drawn.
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
        return VanillaFormColorPass.usesPack() && PackEmission.supports(GameRenderer.getRenderTypeEntityTranslucentCullProgram());
    }

    /** The boost of a layer: its luminous base and the intensity of its glow, when it is positive. */
    static float emissionOf(OutlineGeometryStyle style)
    {
        return (style.luminous() ? LUMINOUS_EMISSION : 0F) + Math.max(0F, style.glow());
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

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.enableCull();

        try
        {
            draw(instance, stack, table, opacity, light, true, texture, only, mask);
        }
        finally
        {
            saved.restore();
        }
    }

    /** Writes the depth of every layer of each group where the body is not in front of it, and no color. */
    public static void drawDepth(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, Link texture)
    {
        if (table == null || table.isEmpty() || !supports(instance))
        {
            return;
        }

        OutlineGlState saved = OutlineGlState.capture();

        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.colorMask(false, false, false, false);
        RenderSystem.enableCull();

        try
        {
            draw(instance, stack, table, 1F, LightmapTextureManager.MAX_LIGHT_COORDINATE, false, texture, null, 0);
        }
        finally
        {
            RenderSystem.colorMask(true, true, true, true);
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
        boolean packEmission = packEmission();

        for (String limb : limbsOf(instance))
        {
            for (OutlineGeometryLayer layer : table.layersOf(limb))
            {
                /* With the bloom of the pack the positive glow is the boost of the layer: only the darkening is the glow of the mod */
                if (layer.style().glow() != 0F && !(packEmission && layer.style().glow() > 0F))
                {
                    keys.add(List.of(layer.style().glow(), layer.style().glowRadius(), layer.style().glowTint()));
                }
            }
        }

        for (List<Object> key : keys)
        {
            float intensity = (Float) key.get(0);
            float radius = (Float) key.get(1);
            int glowTint = (Integer) key.get(2);
            Predicate<OutlineGeometryStyle> only = (style) -> style.glow() == intensity && style.glowRadius() == radius && style.glowTint() == glowTint;
            ColorPassPlan.Step step = new ColorPassPlan.Step(ColorPassPlan.Kind.GLOW, 1F, 1F, 1F, intensity, radius, ColorPassPlan.TintMode.MULTIPLY, List.of());

            /* The glow of the color modifiers (the halo, and the redraw at full brightness, or the darkening when the intensity is negative),
             * with the geometry of the shell alone instead of the form */
            ModelSurfaceColorPass.renderAddedPasses(ColorPassPlan.of(step), ModelColorBounds.of(instance.model), stack, program, new Color().set(1F, 1F, 1F, opacity), (selected, tint, light) ->
                redraw(instance, stack, table, selected, tint, light, texture, Redraw.GLOW, only, mask));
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

    /** Walks the model with the renderer: the groups of a cubic model, or the mesh of a BOBJ one, turned half a turn as its body is. */
    private static void walk(ShellRenderer renderer, ModelInstance instance, MatrixStack stack)
    {
        if (instance.model instanceof Model cubic)
        {
            CubicRenderer.processRenderModel(renderer, null, stack, cubic);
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

    /** @param mask the texture of the silhouette of the body that hides the faces of the outline where it is set (0 for none); only a program that reads it (one of a pack that was patched) uses it */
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
        int bound = RenderSystem.getShaderTexture(0);

        RenderSystem.enableCull();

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
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(false);
        }

        /* The silhouette of a translucent body, for a program of ours (the model, the capture of the halo, the emission): it discards where the body is, as the body does where it is opaque and is
         * drawn over the outline. The programs of a pack read it through PackBodyMask (see ShellRenderer) */
        GlUniform hidden = mask != 0 && !VanillaFormColorPass.usesPack() ? shader.getUniform("UseMask") != null ? shader.getUniform("UseMask") : shader.getUniform("UseBodyMask") : null;
        int previousMask = RenderSystem.getShaderTexture(3);

        if (hidden != null)
        {
            RenderSystem.setShaderTexture(3, mask);
            hidden.set(1);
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
                int slot = RenderSystem.getShaderTexture(1);

                RenderSystem.setShaderTexture(1, MinecraftClient.getInstance().getTextureManager().getTexture(OutlineGeometryPaint.WHITE).getGlId());

                try
                {
                    GlintAlphaMask.withoutMask(() -> walk(renderer, instance, stack));
                }
                finally
                {
                    RenderSystem.setShaderTexture(1, slot);
                }
            }
            else
            {
                walk(renderer, instance, stack);
            }
        }
        finally
        {
            if (hidden != null)
            {
                hidden.set(0);
                RenderSystem.setShaderTexture(3, previousMask);
            }

            GL11.glCullFace(cullFace);
            RenderSystem.setShaderTexture(0, bound);
            saved.restore();
        }
    }

    private static void draw(ModelInstance instance, MatrixStack stack, OutlineGeometryTable table, float opacity, int light, boolean color, Link texture, Predicate<OutlineGeometryStyle> only, int mask)
    {
        Model model = instance.model instanceof Model cubic ? cubic : null;

        /* Under a shader pack only a vanilla program goes through the pipeline of the pack (the one the body of the model uses),
         * with a white texture for its color; the own program would draw outside of it, and nothing would show */
        boolean pack = VanillaFormColorPass.usesPack();
        ShaderProgram program = pack ? GameRenderer.getRenderTypeEntityTranslucentCullProgram() : BBSShaders.getOutlineGeometry();

        if (program == null)
        {
            return;
        }

        int bound = RenderSystem.getShaderTexture(0);

        try
        {
            walk(new ShellRenderer(program, pack, instance, model, table, opacity, light, color, stack, texture, null, null, only, mask), instance, stack);
        }
        finally
        {
            /* The body is drawn with the texture it had bound before */
            RenderSystem.setShaderTexture(0, bound);
        }
    }

    /**
     * Draws one piece of geometry of a shell with a program: the VAO of a group of cubes, or the hull of a BOBJ mesh. {@code faces} is
     * the color of each side (four floats a side) to give the vertices instead of the one color, or {@code null}.
     */
    @FunctionalInterface
    private interface ShellDraw
    {
        void draw(ShaderProgram program, MatrixStack stack, float r, float g, float b, float a, int light, int overlay, float[] faces);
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
        private final boolean color;
        private final Link texture;
        /** The matrix of the form: what the stack holds before the transform of any group. */
        private final Matrix4f base;
        /** The gradient the VAO of the layer being drawn gives its vertices, or {@code null}; set by {@link #drawLayer} for the length of one draw. */
        private OutlineGradientPaint.Vertices vertices;
        /** Whether the draw in course is the second of a gradient that multiplies a texture (see {@link #drawLayer}): full light, and no boost. */
        private boolean multiplying;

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
        }

        @Override
        public boolean renderGroup(BufferBuilder builder, MatrixStack stack, ModelGroup group, Model model)
        {
            if (group.cubes.isEmpty())
            {
                return false;
            }

            /* The opacity of this limb alone (a Color Alpha modifier on a limb, a pose) fades its outline too; an invisible limb has none */
            float opacity = this.opacity * group.color.a;

            if (opacity <= 0F)
            {
                return false;
            }

            String limb = LimbTarget.boneId(group.id);
            /* The depth too is written by every layer, the nearest winning per pixel: an effect that tests against it reaches each ring */
            List<OutlineGeometryLayer> layers = this.table.drawOrder(limb);

            for (OutlineGeometryLayer layer : layers)
            {
                if (this.only != null && !this.only.test(layer.style()))
                {
                    continue;
                }

                Map<ModelGroup, ModelVAO> shells = this.instance.getOutlineShells().get(this.model, layer.inflate(), this.filtersOf(layer.style()));
                ModelVAO shell = shells.get(group);

                if (shell != null)
                {
                    this.drawLayer(stack, (program, matrices, r, g, b, a, light, overlay, faces) ->
                    {
                        OutlineGradientPaint.Vertices painted = faces == null && shell.getPositions() != null ? this.vertices : null;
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
                            ModelVAORenderer.render(program, shell, matrices, r, g, b, a, light, overlay);
                            this.drawWalls(program, shell.getWalls(), matrices, painted, byUv, faces, r, g, b, a, light, overlay);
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
            }

            return false;
        }

        /**
         * Draws the hull of a BOBJ mesh: every layer, outermost first, for the bones that the layer reaches (the Form scope reaches all
         * of them), each at its distance.
         */
        private void renderBobj(MatrixStack stack, BOBJModel bobj)
        {
            OutlineBobjHull hull = this.instance.getBobjHull(bobj);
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

            for (Map.Entry<OutlineGeometryLayer, boolean[]> entry : order)
            {
                OutlineGeometryLayer layer = entry.getKey();

                if (this.only != null && !this.only.test(layer.style()))
                {
                    continue;
                }

                boolean[] filter = entry.getValue();

                this.drawLayer(stack, (program, matrices, r, g, b, a, light, overlay, faces) -> hull.draw(program, matrices, layer.inflate(), filter, r, g, b, a, light, overlay, faces, faces == null ? this.vertices : null, layer.style().walls()), true, layer.style(), layer.inflate(), this.opacity);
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
            Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(stack.peek().getPositionMatrix());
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

        /** The image the outline of a style reads: the one it names, or else the texture of the form; {@code null} when there is none. */
        private Link imageOf(OutlineGeometryStyle style)
        {
            return style.texture() != null ? style.texture() : this.texture;
        }

        /**
         * Binds the image of the outline in the first slot. A shader pack only does what its vanilla program does, which
         * multiplies the image by the color of the vertices: the Replace mode (and a form with no image) gets the white one.
         */
        private void bindImage(OutlineGeometryStyle style)
        {
            Link image = this.imageOf(style);
            boolean textured = style.textureMode() != OutlineTextureMode.REPLACE;

            if (image != null && (textured || (!this.pack && style.alphaMask())))
            {
                BBSModClient.getTextures().bindTexture(image);
            }
            else if (this.pack)
            {
                /* White, or the silhouette of the image (white with its alpha) so the color is not drawn where the image is transparent */
                int silhouette = style.alphaMask() ? OutlineSilhouette.of(image) : 0;

                if (silhouette != 0)
                {
                    RenderSystem.setShaderTexture(0, silhouette);
                }
                else
                {
                    RenderSystem.setShaderTexture(0, OutlineGeometryPaint.WHITE);
                }
            }
        }

        /**
         * @param meshed whether the geometry is a mesh, whose sides are in its vertices: the Faces mode then gives the vertices their
         *               colors with the own program too (the shader of the shells of cubes reads the side from the UV)
         */
        private void drawLayer(MatrixStack stack, ShellDraw shell, boolean meshed, OutlineGeometryStyle style, float inflate, float opacity)
        {
            /* A program of a shader pack that reads the silhouette of the body leaves out the fragments the body covers */
            try (PackBodyMask body = this.pack && this.mask != 0 && PackBodyMask.supports(this.program) ? new PackBodyMask(this.program, this.mask) : null)
            {
                if (this.multipliesTexture(style))
                {
                    this.drawMultiplied(stack, shell, meshed, style, inflate, opacity);
                }
                else if (this.blendsTexture(style))
                {
                    this.drawBlended(stack, shell, meshed, style, inflate, opacity);
                }

                else
                {
                    this.paintLayer(stack, shell, meshed, style, inflate, opacity);
                }
            }
            finally
            {
                this.vertices = null;
            }
        }

        /**
         * @return whether the layer is a gradient that multiplies the texture of an outline through a program that reads one texture (the vanilla
         *         one of a shader pack, an effect): the gradient has no texture left to be drawn exactly, so it is drawn in a pass of its own
         */
        private boolean multipliesTexture(OutlineGeometryStyle style)
        {
            return this.color && (this.pack || this.tint != null) && this.redraw != Redraw.PLAIN && this.redraw != Redraw.GLOW
                && style.textureMode() == OutlineTextureMode.MULTIPLY && this.imageOf(style) != null
                && style.asGradient(OutlineGeometryPaint.clock(style)) != null;
        }

        /**
         * @return whether the texture of the layer adds to its color, screens it or mixes with it through a program that reads one texture (the
         *         vanilla one of a shader pack, an effect): the color is drawn, and the texture over it with the blending that does the operation
         */
        private boolean blendsTexture(OutlineGeometryStyle style)
        {
            OutlineTextureMode mode = style.textureMode();

            return this.color && (this.pack || this.tint != null) && this.redraw != Redraw.PLAIN && this.redraw != Redraw.GLOW
                && (mode == OutlineTextureMode.ADD || mode == OutlineTextureMode.SCREEN || mode == OutlineTextureMode.MIX) && this.imageOf(style) != null;
        }

        /**
         * The color of the layer as it is without the texture, and then the texture drawn over it with the blending of the mode (the same
         * geometry and depth test): Add sums it, Screen is one minus the product of what is left of each, and Mix goes from the color to the
         * texture by the mix amount (a constant for the blending).
         */
        private void drawBlended(MatrixStack stack, ShellDraw shell, boolean meshed, OutlineGeometryStyle style, float inflate, float opacity)
        {
            this.paintLayer(stack, shell, meshed, style.withoutTexture(), inflate, opacity);

            OutlineGlState saved = OutlineGlState.capture();
            int[] blend = {GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB), GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)};
            float[] color = new float[4];

            GL11.glGetFloatv(0x8005, color);
            RenderSystem.enableBlend();

            if (style.textureMode() == OutlineTextureMode.ADD)
            {
                RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
            }
            else if (style.textureMode() == OutlineTextureMode.SCREEN)
            {
                RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_COLOR, GL11.GL_ZERO, GL11.GL_ONE);
            }
            else
            {
                GL14.glBlendColor(0F, 0F, 0F, style.textureMix());
                RenderSystem.blendFuncSeparate(GL14.GL_CONSTANT_ALPHA, GL14.GL_ONE_MINUS_CONSTANT_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
            }

            this.multiplying = true;

            try
            {
                this.paintLayer(stack, shell, meshed, style.textureOnly(), inflate, opacity);
            }
            finally
            {
                this.multiplying = false;
                saved.restore();
                RenderSystem.blendFuncSeparate(blend[0], blend[1], blend[2], blend[3]);
                GL14.glBlendColor(color[0], color[1], color[2], color[3]);
            }
        }

        /**
         * The texture of the outline lit by the program as it is, and then the gradient multiplying it: the same geometry with the gradient as the
         * texture (exact for every pixel, as without the texture), the blending in multiply and the depth test of the first draw (the color pass writes no depth, so the test cannot ask for the same depth).
         */
        private void drawMultiplied(MatrixStack stack, ShellDraw shell, boolean meshed, OutlineGeometryStyle style, float inflate, float opacity)
        {
            this.paintLayer(stack, shell, meshed, style.withoutColors(), inflate, opacity);

            OutlineGlState saved = OutlineGlState.capture();
            int[] blend = {GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB), GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)};

            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL11.GL_DST_COLOR, GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_ONE);
            this.multiplying = true;

            try
            {
                this.paintLayer(stack, shell, meshed, style.onlyColors(), inflate, opacity);
            }
            finally
            {
                this.multiplying = false;
                saved.restore();
                RenderSystem.blendFuncSeparate(blend[0], blend[1], blend[2], blend[3]);
            }
        }

        /**
         * The Gradient mode through a program that only reads the color of the vertices (a shader pack, an effect): the vertices of a cube
         * shell, and the ones of the hull of a BOBJ mesh, carry the color of their place along the gradient. A mob and anything the vertices cannot show take the first color.
         *
         * @return the colors to give, or {@code null} when the layer does not take this route
         */
        private OutlineGradientPaint.Vertices gradientVertices(MatrixStack stack, OutlineGeometryStyle style, float inflate, float opacity, boolean image)
        {
            OutlineGradient spread = style.asGradient(OutlineGeometryPaint.clock(style));

            if (!this.color || spread == null || !(this.pack || this.tint != null))
            {
                return null;
            }

            Matrix4f groupToModel = new Matrix4f(this.base).invert().mul(stack.peek().getPositionMatrix());
            Vector4f row = OutlineGradientPaint.row(spread, grown(ModelColorBounds.of(this.instance.model), inflate), groupToModel);
            boolean imageOnly = image && style.textureMode() == OutlineTextureMode.TEXTURE;

            /* The gradient as the texture takes the place of the image: the transparent texels are left out by the geometry of the shell, which is
             * not made over them (see OutlineShellClip), so the texture does not need to discard them */
            boolean byTexture = !(image && style.textureMode() != OutlineTextureMode.REPLACE);

            return new OutlineGradientPaint.Vertices(spread, row, opacity, this.tint == null ? 1F : this.tint.r, this.tint == null ? 1F : this.tint.g, this.tint == null ? 1F : this.tint.b, imageOnly, byTexture);
        }

        /** The box of the form grown by the width of a layer (model pixels), so the coordinate of the gradient covers the whole of the outline. */
        private static ColorBounds grown(ColorBounds bounds, float inflate)
        {
            double by = inflate / 16D;
            /* A little more: the top and the bottom of the shell stand at exactly 1 and 0, where the colors repeat, so the first color would show
             * on one of them (and the texture of the gradient would blend its two ends there) */
            double along = by + bounds.sizeY() * 0.004D;

            return new ColorBounds(bounds.minX() - by, bounds.minY() - along, bounds.minZ() - by, bounds.maxX() + by, bounds.maxY() + along, bounds.maxZ() + by);
        }

        private void paintLayer(MatrixStack stack, ShellDraw shell, boolean meshed, OutlineGeometryStyle style, float inflate, float opacity)
        {
            float[] color = {1F, 1F, 1F, 1F};
            float[] faces = null;
            boolean image = this.imageOf(style) != null;

            /* An effect that brings its own textures (the glint) keeps them: the shell gives it the opacity of the layer and nothing else */
            if (this.redraw == Redraw.PLAIN)
            {
                float[] faded = OutlineGeometryPaint.flat(style, opacity, false);

                if (faded != null)
                {
                    shell.draw(this.program, stack, this.tint.r, this.tint.g, this.tint.b, faded[3], this.light, OverlayTexture.DEFAULT_UV, null);
                }

                return;
            }

            /* The glow: the color of the layer (the sides, in the Faces mode) times the tint, which carries the brightness, at full light, on the
             * white image: the glow of the outline is of the color of the outline */
            if (this.redraw == Redraw.GLOW)
            {
                float tr = this.tint.r * (style.glowTint() >> 16 & 255) / 255F;
                float tg = this.tint.g * (style.glowTint() >> 8 & 255) / 255F;
                float tb = this.tint.b * (style.glowTint() & 255) / 255F;
                ShaderProgram capture = this.program == BBSShaders.getGlowCapture() && OutlineGeometryPaint.varies(style, meshed) ? BBSShaders.getOutlineGeometryCapture() : null;

                /* The capture of the halo of a layer whose color varies: the own program, so the halo has the color of each fragment */
                if (capture != null)
                {
                    float[] own = OutlineGeometryPaint.apply(capture, style, opacity, () -> new Matrix4f(this.base).invert().mul(stack.peek().getPositionMatrix()), ModelColorBounds.of(this.instance.model));

                    if (own != null)
                    {
                        OutlineGeometryPaint.noTexture(capture);
                        OutlineGeometryPaint.lit(capture, false);
                        OutlineGeometryPaint.capture(capture, true);
                        RenderSystem.setShaderTexture(0, OutlineGeometryPaint.WHITE);

                        try
                        {
                            shell.draw(capture, stack, own[0] * tr, own[1] * tg, own[2] * tb, own[3], LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, null);
                        }
                        finally
                        {
                            OutlineGeometryPaint.capture(capture, false);
                        }
                    }

                    return;
                }

                float[] visible = OutlineGeometryPaint.flat(style, opacity, false);
                float[] sides = style.mode() == OutlineGeometryColorMode.FACES ? OutlineGeometryPaint.sides(style, opacity, false) : null;

                if (visible != null || sides != null)
                {
                    if (sides != null)
                    {
                        for (int side = 0; side < sides.length; side += 4)
                        {
                            sides[side] *= tr;
                            sides[side + 1] *= tg;
                            sides[side + 2] *= tb;
                        }
                    }

                    RenderSystem.setShaderTexture(0, OutlineGeometryPaint.WHITE);
                    shell.draw(this.program, stack, (sides != null ? 1F : visible[0]) * tr, (sides != null ? 1F : visible[1]) * tg, (sides != null ? 1F : visible[2]) * tb, sides != null ? opacity : visible[3], LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, sides);
                }

                return;
            }

            this.bindImage(style);
            this.vertices = this.gradientVertices(stack, style, inflate, opacity, image);

            /* The Faces mode through a program that only reads the color of the vertices: the vertices carry the color of their side */
            if (this.color && style.mode() == OutlineGeometryColorMode.FACES && (this.pack || this.tint != null || meshed))
            {
                faces = OutlineGeometryPaint.sides(style, opacity, image);

                if (faces == null)
                {
                    return;
                }

                OutlineGeometryPaint.plain(this.program);
            }
            else if (this.vertices != null)
            {
                if (!this.vertices.gradient().isVisible() || opacity <= 0F)
                {
                    return;
                }

                OutlineGeometryPaint.plain(this.program);

                /* The coordinate in the UV and the gradient as the image: the color of each pixel, not an interpolation between vertices */
                if (this.vertices.byTexture())
                {
                    RenderSystem.setShaderTexture(0, OutlineGradientTexture.of(this.vertices.gradient()));
                    color = new float[] {1F, 1F, 1F, opacity};
                }
            }
            else if (this.color)
            {
                color = this.pack
                    ? OutlineGeometryPaint.flat(style, opacity, image)
                    : OutlineGeometryPaint.apply(this.program, style, opacity, () -> new Matrix4f(this.base).invert().mul(stack.peek().getPositionMatrix()), grown(ModelColorBounds.of(this.instance.model), inflate));

                if (color == null)
                {
                    return;
                }
            }
            else
            {
                OutlineGeometryPaint.plain(this.program);
            }

            /* An effect that redraws the form: the color of the layer times its tint, through the program of the effect */
            if (this.tint != null)
            {
                /* In the first draw a luminous layer ignores the light of the form, as its own pass does */
                int lit = this.redraw == Redraw.FIRST && style.luminous() ? LightmapTextureManager.MAX_LIGHT_COORDINATE : this.light;

                if (faces != null)
                {
                    for (int side = 0; side < faces.length; side += 4)
                    {
                        faces[side] *= this.tint.r;
                        faces[side + 1] *= this.tint.g;
                        faces[side + 2] *= this.tint.b;
                    }
                }

                float[] shown = {color[0] * this.tint.r, color[1] * this.tint.g, color[2] * this.tint.b, color[3]};

                /* The program of the model lights what it draws (the shade of the side and the lightmap): a luminous layer is drawn in it without both, as in its own program */
                /* (the flag of the shell says it is the one for a program that only reads the color of the vertices, which the redraws always ask for: whether there is a pack is the other question) */
                if (style.luminous() && !VanillaFormColorPass.usesPack())
                {
                    float[] sides = faces;

                    BBSRendering.runFramebufferContentUnlit(() -> shell.draw(this.program, stack, shown[0], shown[1], shown[2], shown[3], lit, OverlayTexture.DEFAULT_UV, sides));
                }
                else
                {
                    shell.draw(this.program, stack, shown[0], shown[1], shown[2], shown[3], lit, OverlayTexture.DEFAULT_UV, faces);
                }

                return;
            }

            if (!this.pack)
            {
                OutlineGeometryPaint.texture(this.program, style, image, !this.color);
                /* The depth pass never needs the light */
                OutlineGeometryPaint.lit(this.program, this.color && !style.luminous());
                OutlineGeometryPaint.mask(this.program, this.mask != 0);

                if (this.mask != 0)
                {
                    RenderSystem.setShaderTexture(3, this.mask);
                }
            }

            int light = this.color && !style.luminous() && !this.multiplying ? this.light : LightmapTextureManager.MAX_LIGHT_COORDINATE;

            /* Luminous under a shader pack: the redraw of the luminous paint of the color modifiers, if the program of the pack takes it;
             * a textured outline keeps the texture instead, since that redraw is one flat color */
            /* The emission boost: the pack blooms the layer in its color (the program takes the uniform only if an adapter patched it) */
            float emission = this.pack && this.color ? emissionOf(style) : 0F;
            boolean boosted = emission > 0F && PackEmission.supports(this.program);

            if (this.pack && this.color && faces == null && this.vertices == null && !boosted && style.luminous() && !(image && style.textureMode() != OutlineTextureMode.REPLACE) && MaskedModelColorPass.supportsRedraw(this.program))
            {
                SurfaceColor paint = new SurfaceColor(color[0], color[1], color[2], 1F, SpatialColorMask.DISABLED);
                MatrixStack root = new MatrixStack();
                float alpha = color[3];

                root.peek().getPositionMatrix().set(this.base);
                MaskedModelColorPass.renderSurface(paint, 3, ColorPassPlan.EMPTY, null, root, () -> this.program, ColorShaders.ENTITY, (selected) ->
                    shell.draw(selected.get(), stack, 1F, 1F, 1F, alpha, light, OverlayTexture.DEFAULT_UV, null));

                return;
            }

            try (PackEmission boost = boosted ? new PackEmission(this.program, emission) : null)
            {
                /* With the bloom of the pack the glow is the color of what is drawn: the tint of the glow tints the outline too */
                float scale = boosted && (this.vertices == null || this.vertices.byTexture()) && faces == null ? 1F : 0F;
                float tr = scale == 0F ? 1F : (style.glowTint() >> 16 & 255) / 255F;
                float tg = scale == 0F ? 1F : (style.glowTint() >> 8 & 255) / 255F;
                float tb = scale == 0F ? 1F : (style.glowTint() & 255) / 255F;

                shell.draw(this.program, stack, color[0] * tr, color[1] * tg, color[2] * tb, color[3], light, OverlayTexture.DEFAULT_UV, faces);
            }
        }
    }
}
