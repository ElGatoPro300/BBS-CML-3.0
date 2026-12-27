package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackBodyMask;
import mchorse.bbs_mod.forms.renderers.model.ModelPoseSnapshot;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.glint.GlintBlend;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintLayer;
import mchorse.bbs_mod.modifiers.glint.GlintMapping;
import mchorse.bbs_mod.modifiers.glint.GlintStyle;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/**
 * The enchantment glint over a model: the same pass vanilla draws over an enchanted item. The geometry of the form is
 * drawn again with the glint program of the game (a shader pack replaces it by its own, which is why the glint of a
 * pack glows or not as an enchanted item does there), the glint texture, the additive blend and the texture matrix of
 * the style, over what the form already drew. The program takes position and texture only, so the mesh is built in that
 * format. Every layer of the table is a pass, in stack order; a layer with the Limb scope draws only the limbs it names.
 *
 * <p>Like vanilla, the glint is limited to what the first draw wrote by a depth test of <b>equal</b>: the first draw
 * discards the transparent texels of the skin (the outer layer of a player skin, say) and writes no depth there, so
 * the glint does not appear on them. A form that is not fully opaque writes no depth to match, and uses less-or-equal
 * (as the soft armor does).</p>
 */
public final class GlintModelPass
{
    private static boolean formUv;
    private static boolean formUvSupported;
    private static boolean mirroringFormUv;
    private static Matrix4f viewToFormOverride;
    /** Whether the glint being drawn is the one of a cubic model with flat bones. */
    private static boolean modelRoute;
    /* Whether the glint of a pack being drawn is cut by the alpha of the texture of the model even though the model has no flat bones: the hull of a BOBJ mesh, which is not cut to its texels */
    private static boolean maskedModel;
    /* Whether the glint being drawn is the one of a cubic model: a soft one (translucent) tests less or equal, so the depth of the body no longer cuts it to the texels the skin draws */
    private static boolean cubicModel;
    /* Whether the glint being drawn is the one of a flat form (a billboard, an image): no model, its image is the texture the glint is cut by */
    private static boolean flatForm;
    /* The matrix the quad of a flat form is drawn with (its positions are written transformed), for the Form mapping made by the program of a pack when the glint is cut by the image */
    private static Matrix4f flatRoot;
    /* Whether the glint being drawn is the one of a BOBJ model: with a pack its program cuts it by the alpha of the texture of the model and makes the Form mapping itself (see GlintAlphaMask) */
    private static boolean bobjModel;
    /* Whether the glint being drawn is the one over the hull of a recorded mesh (a block, an item, a structure): the UV of its vertices is the texel of the atlas, which the program of a pack
     * cuts the glint by, and the mesh is in the space of the form already, so the program makes the Form mapping with no matrix of its own */
    private static boolean recordedHull;
    private static final Map<Model, Boolean> FLAT_MODELS = Collections.synchronizedMap(new WeakHashMap<>());
    /** The pull toward the viewer of a glint drawn by the own program, as polygon offset: slope and units. */
    private static final float OWN_PULL_SLOPE = 1F;
    private static final float OWN_PULL_UNITS = 128F;
    private static boolean explicitUv;
    /* The own program takes the plane of the Form mapping from the face (see withDerivedNormals) */
    private static boolean derivedNormals;
    /* The matrix to the space of the form of a draw that writes transformed positions (see withHullToForm), or null for the identity of a recorded mesh */
    private static Matrix4f hullToForm;
    private static boolean layerOfGame;
    private static boolean ownForced;
    private static boolean ownExplicitUv;
    /* A glint drawn before the body of the form (the one over the outline): no depth of the shell to be equal to yet, so it tests less or equal */
    private static boolean beforeBody;
    /* The texture of the silhouette of the body that the own program discards by, or 0: the glint of an outline drawn after the pack */
    private static int bodyMask;
    /* The texture whose alpha cuts what is being drawn (see withCut), and the program of the glint that is being drawn ({@code null} for none), which may be the own one */
    private static int cut;
    private static Supplier<ShaderProgram> drawing;
    private static boolean drawingOwn;

    private GlintModelPass()
    {}

    /**
     * Runs a glint whose own program discards the fragments that a mask of the silhouette of the body covers (the glint over the outline
     * (Geometry) of a luminous layer, drawn after the shader pack, where the body cannot paint over it).
     */
    public static void withBodyMask(int mask, Runnable draw)
    {
        int previous = bodyMask;

        bodyMask = mask;

        try
        {
            draw.run();
        }
        finally
        {
            bodyMask = previous;
        }
    }

    /**
     * Runs a glint whose layer of a shader pack is cut by the alpha of the texture of the model (the mask of {@link GlintAlphaMask}, where the program of the pack has it): the glint over
     * the hull of a BOBJ mesh, whose geometry is the whole mesh, so it would show over the layers the texture leaves empty.
     */
    public static void withModelMask(Runnable draw)
    {
        maskedModel = true;

        try
        {
            draw.run();
        }
        finally
        {
            maskedModel = false;
        }
    }

    /**
     * Runs a glint of a flat form whose own program takes the plane of the Form mapping from the geometry of the face (the derivatives of the position) and not from the normals of the
     * vertices, which a form that faces the camera cannot give right: the pattern then lies on the face whatever the matrices are.
     */
    public static void withDerivedNormals(Runnable draw)
    {
        derivedNormals = true;

        try
        {
            draw.run();
        }
        finally
        {
            derivedNormals = false;
        }
    }

    /**
     * Runs the glint of a draw that writes its vertices already transformed (a flat quad drawn with the matrix of its stack, as the framebuffer form does): the Form mapping that the pack
     * program makes from those positions needs the matrix that takes them back to the space of the form, not the identity of a recorded mesh, or the pattern follows the view.
     */
    public static void withHullToForm(Matrix4f toForm, Runnable draw)
    {
        hullToForm = toForm;

        try
        {
            withRecordedHull(draw);
        }
        finally
        {
            hullToForm = null;
        }
    }

    /** Runs the glint over the hull of a recorded mesh (see {@link #recordedHull}): the draw that follows has to be one of the layers of the outline. */
    public static void withRecordedHull(Runnable draw)
    {
        recordedHull = true;

        try
        {
            draw.run();
        }
        finally
        {
            recordedHull = false;
        }
    }

    /**
     * Runs a glint that is drawn before the body of the form, over the outline (Geometry), which the body then paints over as it does
     * over the color of the outline: the glint only stays where the outline is not covered by any part of the body. The test of depth is
     * less or equal in the program of a shader pack, which has no depth of the outline to be equal to yet.
     */
    public static void beforeBody(Runnable draw)
    {
        beforeBody = true;

        try
        {
            draw.run();
        }
        finally
        {
            beforeBody = false;
        }
    }

    /**
     * Marks the draw that follows as one of a form that writes the position of its vertices as UV when {@link #isFormUv()} asks (the
     * rest keep the UV they have, sized by the texture). Run the call to {@link #render} inside it.
     */
    public static void supportingFormUv(Runnable draw)
    {
        formUvSupported = true;

        try
        {
            draw.run();
        }
        finally
        {
            formUvSupported = false;
        }
    }

    /**
     * Marks the draw that follows as one of a form that has no UV of the Form mapping to give a shader pack (a cubic model, whose limbs
     * are drawn in their own space): the pack then reads the UV of the model, which grows downward where the position of the form grows
     * upward (and the face is seen from the other side), so the pattern of the Form mapping is mirrored on both axes to flow as it does
     * without a pack.
     */
    public static void mirroringFormUv(Runnable draw)
    {
        mirroringFormUv = true;

        try
        {
            draw.run();
        }
        finally
        {
            mirroringFormUv = false;
        }
    }

    /**
     * Runs a draw whose form space is not the one of the stack but this matrix, which takes the view to it: a form with no space of its
     * own to measure the pattern in (a particle effect) gives the world, so the pattern is one continuous field. The own program reads it
     * as the matrix of the form, with no rotation of the normals.
     */
    public static void withViewToForm(Matrix4f viewToForm, Runnable draw)
    {
        viewToFormOverride = viewToForm;

        try
        {
            draw.run();
        }
        finally
        {
            viewToFormOverride = null;
        }
    }

    /**
     * Marks the draw that follows as one of a form that writes the UV of the glint itself, in units of the pattern (two per block), for both
     * mappings: under a shader pack the program of the pack reads the UV as it comes, so the size is not estimated from the texture (the
     * estimate assumes the density of a model: for a sprite of a big atlas it repeats the pattern many times too much). The Form mapping
     * is then the position in the world, the UV mapping the position on the sprite; {@link #isFormUv()} tells which.
     */
    public static void supportingExplicitUv(Runnable draw)
    {
        explicitUv = true;

        try
        {
            supportingFormUv(draw);
        }
        finally
        {
            explicitUv = false;
        }
    }

    /**
     * Runs a draw whose glint uses the own program even in the world with a shader pack: a form that draws it after the pack composed
     * the frame (a particle effect) has nothing of the pack to follow, and the own program gives it the Form mapping that the layer of the
     * game cannot.
     */
    public static void forcingOwnProgram(Runnable draw)
    {
        ownForced = true;

        try
        {
            draw.run();
        }
        finally
        {
            ownForced = false;
        }
    }

    /**
     * @return whether the glint being drawn is the layer of the game (a shader pack's program) and the form writes the UV itself (see
     *         {@link #supportingExplicitUv}); the own program reads the position and the UV of the vertices as they are
     */
    public static boolean isExplicitUv()
    {
        return explicitUv && (layerOfGame || ownExplicitUv);
    }

    /**
     * @return whether the own program reads the explicit UV (the UV mapping of a form that writes it): the form then also writes, in the
     *         overlay, the place of the texture that limits the glint (see ParticleComponentAppearanceBillboard)
     */
    public static boolean isOwnExplicitUv()
    {
        return explicitUv && ownExplicitUv;
    }

    /**
     * @return whether the glint being drawn is the layer of the game (a shader pack's program) with the Form mapping: the form
     *         should give the position of each vertex, projected on its face, as its UV (see ModelVAOData#withFormUv)
     */
    /** @return whether a glint with the program of the game is being drawn (the limbs fade it with their own alpha, see CubicVAORenderer) */
    public static boolean isDrawingLayer()
    {
        return layerOfGame;
    }

    /**
     * Runs a draw of a limb with the strength of the glint faded by the opacity of that limb, when a glint with the program of the game is being drawn. The glint reads its strength from one
     * uniform, and the alpha a Color Alpha modifier or a pose gives to a limb only reaches it through the color of the vertices, which the program may not read.
     */
    public static void fadedByLimb(float opacity, Runnable draw)
    {
        if (!layerOfGame || opacity >= 1F)
        {
            draw.run();

            return;
        }

        float strength = RenderSystem.getShaderGlintAlpha();

        RenderSystem.setShaderGlintAlpha(strength * SoftArmorPolicy.glintFactor(Math.max(0F, opacity)));

        try
        {
            draw.run();
        }
        finally
        {
            RenderSystem.setShaderGlintAlpha(strength);
        }
    }

    /**
     * @param program the one a geometry is drawn with. Other things may be drawn while a glint is: the silhouette of a group of forms is made when a draw first reads it
     * @return whether it is the one of the glint that is being drawn: the first texture is its pattern and must stay
     */
    public static boolean isDrawing(Supplier<ShaderProgram> program)
    {
        return drawing != null && drawing.get() == program.get();
    }

    /**
     * Runs a draw of a part of the model whose glint is cut by another image than the texture of the form (a material, a bone).
     *
     * @param image the image of the part, or {@code null} for the one there is
     */
    public static void withCut(Link image, Runnable draw)
    {
        Texture texture = drawing == null || image == null ? null : BBSModClient.getTextures().getTexture(image);

        if (texture == null)
        {
            draw.run();

            return;
        }

        int previous = cut;

        cutBy(texture.id);

        try
        {
            draw.run();
        }
        finally
        {
            cutBy(previous);
        }
    }

    private static void cutBy(int texture)
    {
        cut = texture;

        if (drawingOwn)
        {
            RenderSystem.setShaderTexture(1, texture);
        }
        else
        {
            GlintAlphaMask.cutBy(texture);
        }
    }

    /** Draws the geometry of a glint, cut by the texture of the model until a part of it says otherwise. */
    private static void drawGeometry(Supplier<ShaderProgram> program, boolean own, int modelTexture, Runnable draw)
    {
        int previousCut = cut;
        Supplier<ShaderProgram> previous = drawing;
        boolean previousOwn = drawingOwn;

        cut = modelTexture;
        drawing = program;
        drawingOwn = own;

        try
        {
            draw.run();
        }
        finally
        {
            cut = previousCut;
            drawing = previous;
            drawingOwn = previousOwn;
        }
    }

    public static boolean isFormUv()
    {
        return formUv;
    }

    /**
     * Draws the glints of the table.
     *
     * @param model        the model of the form (cubic or BOBJ), to restrict a layer to its limbs
     * @param root         the stack of the form before any limb moves it: the origin of the space of the form
     * @param modelTexture the texture of the model (its alpha limits the glint to what the skin draws)
     * @param light        the light of the form, which the glow in the dark mixes with
     * @param opacity      the opacity the form is drawn with, which fades the glint like the armor of a soft form
     * @param draw         draws the geometry with the program it is given (the textures of the form must not be bound by it)
     */
    public static void render(GlintTable table, float opacity, GlintFamily family, Object model, MatrixStack root, int modelTexture, int light, ModelSurfaceColorPass.Draw draw)
    {
        if (table == null || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        /* A model with flat bones has two faces in the plane of the depth the body wrote: the route of a pack tests less or equal for it, as the glint of a mob does. The other models keep the
         * exact test, which leaves the glint on the texels the body drew */
        modelRoute = hasFlatBones(model);
        cubicModel = model instanceof Model;
        flatForm = model == null && modelTexture > 0;
        flatRoot = flatForm ? new Matrix4f(root.peek().getPositionMatrix()) : null;
        bobjModel = model instanceof BOBJModel;

        try
        {
            for (GlintLayer layer : table.layers())
            {
                GlintStyle faded = layer.style().faded(opacity);

                if (!faded.isVisible())
                {
                    continue;
                }

                if (layer.whole())
                {
                    layer(faded, family, opacity, root, modelTexture, light, draw);
                }
                else
                {
                    limbs(layer.limbs(), model, () -> layer(faded, family, opacity, root, modelTexture, light, draw));
                }
            }
        }
        finally
        {
            modelRoute = false;
            cubicModel = false;
            flatForm = false;
            flatRoot = null;
            bobjModel = false;
        }
    }

    /** @return whether a cubic model has a cube with no thickness (two coplanar faces); kept per model */
    private static boolean hasFlatBones(Object model)
    {
        if (!(model instanceof Model cubic))
        {
            return false;
        }

        return FLAT_MODELS.computeIfAbsent(cubic, (key) ->
        {
            for (ModelGroup group : key.getAllGroups())
            {
                for (ModelCube cube : group.cubes)
                {
                    if (cube.size.x == 0F || cube.size.y == 0F || cube.size.z == 0F)
                    {
                        return true;
                    }
                }
            }

            return false;
        });
    }

    /** Runs a draw restricted to the limbs a layer names: the groups of a cubic model, the bones of a BOBJ one. */
    /**
     * @return the limb a group of a cubic model answers to: a group made by the split of the materials of an OBJ part ({@code <bone>/material_<n>}, a child of its bone) is the bone it came
     *         from, which is the limb a modifier names
     */
    private static String limbOf(ModelGroup group)
    {
        return group.parent != null && group.meshes.size() > 0 && group.cubes.isEmpty() && group.id.startsWith(group.parent.id + "/material_") ? group.parent.id : group.id;
    }

    private static void limbs(Set<String> limbs, Object model, Runnable draw)
    {
        if (model instanceof Model cubic)
        {
            ModelPoseSnapshot.capture(cubic.getAllGroups())
                .restrictVisible((group) -> limbs.contains(LimbTarget.boneId(limbOf(group))))
                .during(draw);
        }
        else if (model instanceof BOBJModel bobj && bobj.getVao() != null)
        {
            bobj.withBones(bobj.selectBones((bone) -> limbs.contains(LimbTarget.boneId(bone.name))), draw);
        }
    }

    /** @return whether the own program of the glint is the one drawn (no shader pack draws its own, and the program loaded) */
    static boolean hasOwnProgram()
    {
        return (ownForced || !(BBSRendering.isIrisShadersEnabled() && BBSRendering.isRenderingWorld())) && BBSShaders.getEnchantGlint() != null;
    }

    /** @return the id of the image the glint of a style reads, bound the way {@link #bindGlintTexture} does */
    static int textureId(GlintStyle style, GlintFamily family)
    {
        bindGlintTexture(style, family);

        if (style.texture() != null)
        {
            return BBSModClient.getTextures().getTexture(style.texture()).id;
        }

        Identifier id = family == GlintFamily.ITEM ? ItemRenderer.ITEM_ENCHANTMENT_GLINT : ItemRenderer.ENTITY_ENCHANTMENT_GLINT;

        return MinecraftClient.getInstance().getTextureManager().getTexture(id).getGlId();
    }

    static void layer(GlintStyle style, GlintFamily family, float opacity, MatrixStack root, int modelTexture, int light, ModelSurfaceColorPass.Draw draw)
    {
        /* A shader pack draws the glint with the program of its own, which reads the UV of the model and has no mask,
         * glow in the dark or blend: it gets the program of the game. Without a pack the program of the glint is ours. */
        boolean pack = BBSRendering.isIrisShadersEnabled() && BBSRendering.isRenderingWorld() && !ownForced;
        ShaderProgram own = BBSShaders.getEnchantGlint();

        if (pack || own == null)
        {
            vanilla(style, family, opacity, modelTexture, light, draw);
        }
        else
        {
            own(style, family, root, modelTexture, light, own, draw);
        }
    }

    /** The glint with the program of the game: depth equal, as vanilla, so it only shows where the model wrote depth. */
    private static void vanilla(GlintStyle style, GlintFamily family, float opacity, int modelTexture, int light, ModelSurfaceColorPass.Draw draw)
    {
        /* The program of a pack reads the UV as it comes, so the size of the pattern is put right for the texture (see GlintUvScale) */
        boolean form = formUvSupported && style.mapping() == GlintMapping.FORM;
        /* The Form mapping is given by the UV the form writes; the size of the UV mapping is estimated from the texture */
        GlintStyle sized = form || explicitUv ? style : GlintUvScale.scaled(style, modelTexture);

        Supplier<ShaderProgram> program = family == GlintFamily.ITEM
            ? BBSShaders.vanilla(ShaderProgramKeys.RENDERTYPE_GLINT)
            : BBSShaders.vanilla(ShaderProgramKeys.RENDERTYPE_ARMOR_ENTITY_GLINT);

        /* The glint of a model with flat bones tests less or equal, which would leave it over the texels the model leaves transparent: the program of the pack, when the patch of
         * {@link GlintAlphaMask} reached it, discards them by the texture of the model (its UV0 is the texel). Where it did not, the glint is as it was */
        /* A BOBJ mesh: the texel of the vertices stays in the UV (the mask reads it) and the program makes the Form mapping itself, with the matrix that takes the positions of the mesh to the space of
         * the form (the mesh is drawn turned half a turn around Y); where the program was not patched the UV is the position projected on its face, as before */
        Matrix4f toForm = bobjModel && form ? new Matrix4f().rotateY((float) Math.PI) : recordedHull && form ? hullToForm != null ? new Matrix4f(hullToForm) : new Matrix4f() : null;
        /* The glint of a translucent flat form is cut by its image: the quad keeps the texel of the image in its UV and the program makes the Form mapping with the matrix to the form of the quad
         * (written with transformed positions, see withHullToForm); with the Form mapping and no such matrix the UV of the quad is the pattern, so the mask cannot read the image and is left out */
        boolean flatMask = flatForm && SoftArmorPolicy.isSoft(opacity) && (!form || hullToForm != null || flatRoot != null);

        if (flatMask && form)
        {
            /* The inverse of the matrix of the quad takes its positions back to the plane of the image, the plane the Form mapping of the quad reads (twice the position, as the program does) */
            toForm = hullToForm != null ? new Matrix4f(hullToForm) : Math.abs(flatRoot.determinant()) > 1.0E-12F ? new Matrix4f(flatRoot).invert() : new Matrix4f();
        }

        /* The silhouette of the body (the glint over the shells of a body that is translucent or hidden): the program of the pack, when the patch of ColorMaskShaderTransformer / GlintAlphaMask reached
         * it, leaves out what the silhouette covers, so the glint stays in the pass of the pack and the shells keep its bloom. The hull of a recorded mesh sets it by itself */
        ShaderProgram glintProgram = program.get();
        PackBodyMask hiddenBy = bodyMask != 0 && !recordedHull && PackBodyMask.supports(glintProgram) ? new PackBodyMask(glintProgram, bodyMask, 1) : null;

        /* A translucent flat form writes no depth to be equal to, so its glint tests less or equal: without the mask by the alpha of its image the glint covered the whole quad, its
         * transparent texels included */
        try (PackBodyMask hidden = hiddenBy; UniformScope scope = new UniformScope(style); GlintAlphaMask mask = modelRoute || maskedModel || bobjModel || recordedHull || (cubicModel && SoftArmorPolicy.isSoft(opacity) || flatMask) ? new GlintAlphaMask(program.get(), modelTexture, toForm) : null)
        {
            facing();
            bindGlintTexture(style, family);
            RenderSystem.blendFuncSeparate(GL11.GL_SRC_COLOR, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
            RenderSystem.depthFunc(beforeBody || modelRoute || SoftArmorPolicy.isSoft(opacity) ? GL11.GL_LEQUAL : GL11.GL_EQUAL);
            RenderSystem.setTextureMatrix(GlintUniforms.matrix(sized, family, mirroringFormUv && !form && !explicitUv && style.mapping() == GlintMapping.FORM));

            formUv = form && !(mask != null && mask.makesFormMapping());
            layerOfGame = true;

            try
            {
                drawGeometry(program, false, modelTexture, () -> ModelSurfaceColorPass.redraw(() -> draw.render(program, new Color().set(1F, 1F, 1F, 1F), light), false));
            }
            finally
            {
                formUv = false;
                layerOfGame = false;
            }
        }
    }

    /**
     * Called right before the geometry of a glint with the program of the game is drawn. Iris holds the blend while it draws a program of a translucent pass (a mixin of its on GlStateManager
     * leaves the calls that change it with no effect), so the sum the glint sets before its draw does not stand: the draw gets alpha blending and replaces the color under it, weighted by its
     * own alpha. The sum is set here with the call of OpenGL itself, which that hold does not reach, and the blend is switched on in case the hold left it off. The draws of the game (quads,
     * meshes) get it from {@code GlStateManagerMixin}, the ones of the mod from their own VAO.
     *
     * @return the blend to give back to {@link #afterDraw}, or {@code null} when nothing was changed
     */
    public static int[] beforeDraw()
    {
        if (!layerOfGame && !GlintContext.isDrawing())
        {
            return null;
        }

        int[] saved = {GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB), GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA), GL11.glIsEnabled(GL11.GL_BLEND) ? 1 : 0};

        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendFuncSeparate(GL11.GL_SRC_COLOR, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);

        return saved;
    }

    public static void afterDraw(int[] saved)
    {
        if (saved != null)
        {
            GL14.glBlendFuncSeparate(saved[0], saved[1], saved[2], saved[3]);

            if (saved[4] == 0)
            {
                GL11.glDisable(GL11.GL_BLEND);
            }
        }
    }

    /**
     * A flat bone has two faces in one plane, turned opposite ways: the glint draws both (the culling is off for it) and the one of the far side, whose texture is another part of the skin
     * (turned or mirrored), showed through the near one as a ghost. With the culling on only the face that looks at the viewer is drawn, as the closed cubes show their near faces.
     */

    private static void facing()
    {
        if (modelRoute)
        {
            RenderSystem.enableCull();
        }
    }

    /** The own program: limited to the opaque texels of the skin by its alpha, so the depth test only has to hide what is behind. */
    private static void own(GlintStyle style, GlintFamily family, MatrixStack root, int modelTexture, int light, ShaderProgram program, ModelSurfaceColorPass.Draw draw)
    {
        try (UniformScope scope = new UniformScope(style))
        {
            facing();
            bindGlintTexture(style, family);
            RenderSystem.setShaderTexture(1, modelTexture);
            blend(style.blend(), true);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.setTextureMatrix(GlintUniforms.matrix(style, family));

            Matrix4f viewToForm = viewToFormOverride != null ? viewToFormOverride : new Matrix4f(RenderSystem.getModelViewMatrix()).mul(root.peek().getPositionMatrix()).invert();

            /* The normal matrix of the stack can be stale (a camera that is put in the position matrix alone, as the preview of the editor does, leaves it as it was): the one of the position
             * matrix is always right, and the normals of the meshes of the forms are made with it */
            Matrix3f rootNormal = viewToFormOverride != null ? new Matrix3f() : new Matrix3f(root.peek().getPositionMatrix()).invert().transpose();

            /* The normals the program receives are in the space of the stack of the form (no view rotation) */
            rootNormal = Math.abs(rootNormal.determinant()) < 1.0E-8F ? new Matrix3f() : rootNormal.invert();

            set(program, "ViewToForm", viewToForm);
            set(program, "RootNormalInv", rootNormal);
            set(program, "Mapping", style.mapping() == GlintMapping.FORM ? 1 : 0);
            set(program, "Darkness", style.darkness());

            /* Only the UV mapping reads the coordinate the form wrote (the Form mapping reads the world) */
            boolean explicit = explicitUv && style.mapping() != GlintMapping.FORM;

            set(program, "ExplicitUv", explicit ? 1 : 0);
            set(program, "UseBodyMask", bodyMask != 0 ? 1 : 0);
            set(program, "DerivedNormal", derivedNormals ? 1 : 0);
            /* The limbs of a cubic model carry their own opacity in the alpha of the vertices (the color of the group), and the bones of a BOBJ one through their weights (see BOBJVertexAlpha): the
             * glint fades with it as the limb does */
            set(program, "VertexAlpha", cubicModel || bobjModel ? 1 : 0);

            if (bodyMask != 0)
            {
                RenderSystem.setShaderTexture(3, bodyMask);
            }

            ownExplicitUv = explicit;

            /* The glint tests less or equal against the depth the body wrote with another program, which rounds a vertex differently: on a flat bone (two coplanar faces) that left the glint at
             * random pixels, as a z-fighting. A little pull toward the viewer, as the glint of a label has, makes it pass where the body is */
            RenderSystem.enablePolygonOffset();
            RenderSystem.polygonOffset(-OWN_PULL_SLOPE, -OWN_PULL_UNITS);

            try
            {
                drawGeometry(() -> program, true, modelTexture, () -> ModelSurfaceColorPass.redraw(() -> draw.render(() -> program, new Color().set(1F, 1F, 1F, 1F), light)));
            }
            finally
            {
                RenderSystem.disablePolygonOffset();
                RenderSystem.polygonOffset(0F, 0F);
                ownExplicitUv = false;

                set(program, "ExplicitUv", 0);
                set(program, "VertexAlpha", 0);
            }
        }
    }

    /** Puts the blend equation back to the addition, which the rest of the game expects. */
    static void resetBlendEquation()
    {
        GL20.glBlendEquationSeparate(GL14.GL_FUNC_ADD, GL14.GL_FUNC_ADD);
    }

    /**
     * Sets the blend of a glint drawn by the own program.
     *
     * @param equations whether the blend may change the equation (subtract, maximum, minimum), which the caller then has to put back with
     *                  {@link #resetBlendEquation()}; off, those modes take the nearest blend without it
     */
    static void blend(GlintBlend blend, boolean equations)
    {
        if (!equations)
        {
            blend = switch (blend)
            {
                case SUBTRACT, MINIMUM -> GlintBlend.MULTIPLY;
                case MAXIMUM -> GlintBlend.SCREEN;
                default -> blend;
            };
        }

        resetBlendEquation();

        switch (blend)
        {
            case ALPHA -> RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
            case MULTIPLY -> RenderSystem.blendFuncSeparate(GL11.GL_DST_COLOR, GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_ONE);
            case SUBTRACT ->
            {
                GL20.glBlendEquationSeparate(GL14.GL_FUNC_REVERSE_SUBTRACT, GL14.GL_FUNC_ADD);
                RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
            }
            case MAXIMUM ->
            {
                GL20.glBlendEquationSeparate(GL14.GL_MAX, GL14.GL_FUNC_ADD);
                RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
            }
            case MINIMUM ->
            {
                GL20.glBlendEquationSeparate(GL14.GL_MIN, GL14.GL_FUNC_ADD);
                RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
            }
            case ADDITIVE -> RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
            case SCREEN -> RenderSystem.blendFuncSeparate(GL11.GL_ONE_MINUS_DST_COLOR, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
            default -> RenderSystem.blendFuncSeparate(GL11.GL_SRC_COLOR, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
        }
    }

    /** The image of the glint in the first slot: the one of the style (repeating), or the one of vanilla for the family. */
    private static void bindGlintTexture(GlintStyle style, GlintFamily family)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (style.texture() != null)
        {
            Texture texture = BBSModClient.getTextures().getTexture(style.texture());

            BBSModClient.getTextures().bindTexture(texture);
            GlStateManager._bindTexture(texture.id);
            texture.setWrap(GL11.GL_REPEAT);

            return;
        }

        Identifier id = family == GlintFamily.ITEM ? ItemRenderer.ITEM_ENCHANTMENT_GLINT : ItemRenderer.ENTITY_ENCHANTMENT_GLINT;

        client.getTextureManager().getTexture(id).setFilter(true, false);
        RenderSystem.setShaderTexture(0, id);
    }

    private static void set(ShaderProgram program, String name, Matrix3f value)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(value);
        }
    }

    private static void set(ShaderProgram program, String name, Matrix4f value)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(value);
        }
    }

    private static void set(ShaderProgram program, String name, int value)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(value);
        }
    }

    private static void set(ShaderProgram program, String name, float value)
    {
        GlUniform uniform = program.getUniform(name);

        if (uniform != null)
        {
            uniform.set(value);
        }
    }

    /**
     * The state a glint draw changes and the render system keeps: blend, depth write, culling, the strength, the tint and
     * the texture matrix. Everything is put back on close.
     */
    private static final class UniformScope implements AutoCloseable
    {
        private final RenderPassState state = new RenderPassState();
        private final float previousAlpha = RenderSystem.getShaderGlintAlpha();
        private final float[] previousColor = RenderSystem.getShaderColor().clone();

        UniformScope(GlintStyle style)
        {
            int tint = GlintUniforms.tint(style);

            RenderSystem.enableBlend();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.setShaderGlintAlpha(GlintUniforms.strength(style));
            RenderSystem.setShaderColor((tint >> 16 & 255) / 255F, (tint >> 8 & 255) / 255F, (tint & 255) / 255F, (tint >>> 24) / 255F);
        }

        @Override
        public void close()
        {
            resetBlendEquation();
            RenderSystem.resetTextureMatrix();
            RenderSystem.setShaderGlintAlpha(this.previousAlpha);
            RenderSystem.setShaderColor(this.previousColor[0], this.previousColor[1], this.previousColor[2], this.previousColor[3]);
            this.state.close();
        }
    }
}
