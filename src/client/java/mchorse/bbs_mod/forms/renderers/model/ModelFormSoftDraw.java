package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawGate;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawQueue;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.client.rendering.soft.SoftTextureState;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparency;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.CubicMatrixRenderer;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.rendering.soft.NoshadingPolicy;
import mchorse.bbs_mod.rendering.soft.SoftClass;
import mchorse.bbs_mod.rendering.soft.SoftDrawSpec;
import mchorse.bbs_mod.rendering.soft.SoftFaceMode;
import mchorse.bbs_mod.rendering.soft.SoftFacePolicy;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Sends the mesh of a model form to a queue instead of drawing it in the
 * middle of the entity pass. Two queues, two reasons:
 * <ul>
 *     <li><b>Soft queue</b> (translucent): drawn later, back to front, so a soft
 *     form no longer writes depth over opaque geometry drawn after it. A soft
 *     form is one entry; an opaque form with soft bones sends each soft bone as
 *     its own entry, with a depth-only stamp when there are several.</li>
 *     <li><b>Post-composite queue</b> (No shading, Iris only): the form, or only
 *     the limbs that ask for it, is withheld from the shader pack pass and drawn
 *     after the pack composed the frame with the BBS model shader, so the pack
 *     lighting and shadows do not touch it. Opaque limbs go in one entry, soft
 *     limbs one each.</li>
 * </ul>
 * Limbs that are in neither queue stay on the live path. Only cubic models are
 * deferred: they can be put back into the exact pose of the moment (several
 * forms share one model instance, see {@link ModelPoseSnapshot}). Other model
 * kinds keep drawing live.
 */
public final class ModelFormSoftDraw
{
    /** A mesh draw whose geometry step can be wrapped (to draw it once per face pass) without repeating the effects around it. */
    @FunctionalInterface
    public interface MeshDraw
    {
        Runnable wrap(UnaryOperator<Runnable> geometry);
    }

    /**
     * What the pipeline asks the queues to draw. The two factories build the draw for the shader program
     * they are given and are called when a draw is queued (or drawn live), so they can snapshot what the
     * form states change.
     *
     * @param formNoshading whether the form asks for no shading (its limbs may ask on their own too)
     * @param program       the program of the live path (the pack entity program under Iris)
     * @param bbsProgram    the BBS model shader, used by the no shading draws
     * @param mesh          builds the mesh draw (with the colour effects) for a program
     * @param stamp         builds a draw of the whole mesh without effects, the depth-only stamp
     */
    public record Request(
        ModelInstance model,
        MatrixStack stack,
        float alpha,
        boolean ui,
        boolean picking,
        boolean formNoshading,
        Supplier<ShaderProgram> program,
        Supplier<ShaderProgram> bbsProgram,
        Function<Supplier<ShaderProgram>, MeshDraw> mesh,
        Function<Supplier<ShaderProgram>, Runnable> stamp
    )
    {}

    /**
     * @return {@code true} if the mesh was handled here (queued, plus the live part drawn) and the caller
     *         must not draw it
     */
    public boolean submit(Request request)
    {
        if (!(request.model().model instanceof Model cubic))
        {
            return false;
        }

        SoftTransparency soft = BBSModClient.getSoftTransparency();
        SoftDrawGate gate = soft.getGate();
        boolean softPossible = gate.canDefer(request.ui(), request.picking());
        boolean noshadingPossible = gate.canDeferPostComposite(request.ui(), request.picking());

        if (!softPossible && !noshadingPossible)
        {
            return false;
        }

        /* A nearly opaque soft form is one entry that writes depth (the nearest surface wins in any order); a more
         * translucent one is sorted limb by limb below, so its inner surfaces stay visible. */
        if (SoftOpacityPolicy.isSoft(request.alpha()) && SoftOpacityPolicy.isNearlyOpaque(request.alpha()))
        {
            if (noshadingPossible && request.formNoshading() && gate.shouldDeferPostComposite(request.alpha(), true, request.ui(), request.picking()))
            {
                this.deferForm(soft.getPostComposite(), request, cubic, request.bbsProgram(), true);

                return true;
            }

            if (softPossible)
            {
                this.deferForm(soft.getQueue(), request, cubic, request.program(), true);

                return true;
            }

            return false;
        }

        return this.deferBones(soft, request, cubic, softPossible, noshadingPossible);
    }

    private void deferForm(SoftDrawQueue queue, Request request, Model cubic, Supplier<ShaderProgram> program, boolean soft)
    {
        ModelPoseSnapshot pose = ModelPoseSnapshot.capture(cubic.getAllGroups());
        Replay replay = this.replayOf(request.model(), request.stack(), soft);
        SoftSortKey key = SoftSortKey.of(0D, SoftFlatDraw.eyeDistanceSq(request.stack()));
        MeshDraw draw = request.mesh().apply(program);

        queue.submit(SoftDrawSpec.forAlpha(request.alpha(), key), () -> pose.during(() -> replay.run(draw)));
    }

    /** The bones of an opaque form, sorted into the live path, the soft queue and the post-composite queue. */
    private boolean deferBones(SoftTransparency queues, Request request, Model cubic, boolean softPossible, boolean noshadingPossible)
    {
        SoftDrawGate gate = queues.getGate();
        List<ModelGroup> softBones = new ArrayList<>();
        List<ModelGroup> noshadingSoft = new ArrayList<>();
        List<ModelGroup> noshadingOpaque = new ArrayList<>();
        Set<ModelGroup> hidden = new HashSet<>();
        Set<ModelGroup> live = new HashSet<>();

        for (ModelGroup group : cubic.getAllGroups())
        {
            if (!group.visible || (group.cubes.isEmpty() && group.meshes.isEmpty()))
            {
                continue;
            }

            float boneAlpha = SoftOpacityPolicy.effectiveAlpha(request.alpha(), group.color.a);
            SoftClass bone = SoftOpacityPolicy.classifyBone(request.alpha(), group.color.a);

            if (bone == SoftClass.HIDDEN)
            {
                hidden.add(group);
            }
            else if (noshadingPossible && gate.shouldDeferPostComposite(boneAlpha, NoshadingPolicy.effectiveFlag(request.formNoshading(), group.noshadingOpacity), request.ui(), request.picking()))
            {
                (bone == SoftClass.SOFT ? noshadingSoft : noshadingOpaque).add(group);
            }
            else if (softPossible && bone == SoftClass.SOFT)
            {
                softBones.add(group);
            }
            else
            {
                live.add(group);
            }
        }

        if (softBones.isEmpty() && noshadingSoft.isEmpty() && noshadingOpaque.isEmpty())
        {
            return false;
        }

        ModelPoseSnapshot pose = ModelPoseSnapshot.capture(cubic.getAllGroups());

        /* The bones that stay on the live path are drawn now; the others leave it. */
        if (!live.isEmpty())
        {
            pose.restrictVisible(live::contains).during(request.mesh().apply(request.program()).wrap(UnaryOperator.identity()));
        }

        this.submitSoftBones(queues.getQueue(), request, cubic, pose, softBones, request.program());
        this.submitSoftBones(queues.getPostComposite(), request, cubic, pose, noshadingSoft, request.bbsProgram());

        if (!noshadingOpaque.isEmpty())
        {
            Set<ModelGroup> only = new HashSet<>(noshadingOpaque);
            ModelPoseSnapshot snapshot = pose.restrictVisible(only::contains);
            Replay replay = this.replayOf(request.model(), request.stack(), false);
            MeshDraw draw = request.mesh().apply(request.bbsProgram());

            /* Opaque no shading limbs first (lower render depth), so the soft ones are drawn over them. */
            queues.getPostComposite().submit(
                new SoftDrawSpec(new SoftSortKey(-1D, SoftFlatDraw.eyeDistanceSq(request.stack()), 0), true),
                () -> snapshot.during(() -> replay.run(draw))
            );
        }

        return true;
    }

    /**
     * One entry per soft bone, sorted by the bone; with several, the colour leaves depth alone and a
     * depth-only stamp follows the nearest one.
     */
    private void submitSoftBones(SoftDrawQueue queue, Request request, Model cubic, ModelPoseSnapshot pose, List<ModelGroup> bones, Supplier<ShaderProgram> program)
    {
        if (bones.isEmpty())
        {
            return;
        }

        Set<ModelGroup> soft = new HashSet<>(bones);
        Replay replay = this.replayOf(request.model(), request.stack(), true);
        Map<String, Double> distances = this.boneDistances(cubic, bones, request.stack());
        boolean writesDepth = SoftOpacityPolicy.boneColorWritesDepth(bones.size());
        SoftSortKey nearest = null;

        for (ModelGroup bone : bones)
        {
            float boneAlpha = SoftOpacityPolicy.effectiveAlpha(request.alpha(), bone.color.a);
            SoftSortKey key = SoftSortKey.of(0D, distances.get(bone.id));
            ModelPoseSnapshot only = pose.restrictVisible((group) -> group == bone);
            MeshDraw draw = request.mesh().apply(program);

            if (nearest == null || key.distanceSq() < nearest.distanceSq())
            {
                nearest = key;
            }

            queue.submit(
                new SoftDrawSpec(key, writesDepth && SoftOpacityPolicy.writesDepth(boneAlpha)),
                () -> only.during(() -> replay.run(draw))
            );
        }

        if (SoftOpacityPolicy.needsDepthStamp(bones.size()))
        {
            ModelPoseSnapshot all = pose.restrictVisible(soft::contains);
            Runnable draw = request.stamp().apply(program);

            /* The same position as the nearest bone but after it: the stamp is the last soft draw of the actor. */
            queue.submit(new SoftDrawSpec(nearest.withTieBreak(1), true), () -> all.during(() -> replay.runStamp(draw)));
        }
    }

    /**
     * Eye-space squared distance of the center of the geometry of every bone, which stands for where the bone is.
     * The center of its cubes is used, not its pivot: a head pivots at the neck and a torso near it, so their
     * pivots tie or swap with the viewing angle, while their centers do not. A bone without cubes (a mesh)
     * falls back to its pivot.
     */
    private Map<String, Double> boneDistances(Model cubic, List<ModelGroup> bones, MatrixStack stack)
    {
        Set<String> wanted = new HashSet<>();

        for (ModelGroup bone : bones)
        {
            wanted.add(bone.id);
        }

        Map<String, CubicRenderer.PivotFrame> frames = new HashMap<>();
        Map<String, Double> distances = new HashMap<>();
        Matrix4f eye = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(stack.peek().getPositionMatrix());
        double fallback = SoftFlatDraw.eyeDistanceSq(stack);
        CubicMatrixRenderer matrices = new CubicMatrixRenderer(cubic);

        CubicRenderer.collectPivotFrames(cubic, wanted, frames, null);
        CubicRenderer.processRenderModel(matrices, null, new MatrixStack(), cubic);

        for (ModelGroup bone : bones)
        {
            Vector3f center = this.geometryCenter(bone);
            CubicRenderer.PivotFrame frame = frames.get(bone.id);
            Vector3f position;

            if (center != null && bone.index >= 0 && bone.index < matrices.matrices.size())
            {
                /* The matrix of the bone is what the vertices of its cubes are multiplied by when it is drawn. */
                position = eye.transformPosition(matrices.matrices.get(bone.index).transformPosition(center));
            }
            else if (frame != null)
            {
                position = eye.transformPosition(new Vector3f(frame.position()));
            }
            else
            {
                distances.put(bone.id, fallback);

                continue;
            }

            distances.put(bone.id, SoftSortKey.lengthSq(position.x, position.y, position.z));
        }

        return distances;
    }

    /** The center of the box around the cubes of a bone, in the units the cubes are drawn in; {@code null} without cubes. */
    private Vector3f geometryCenter(ModelGroup bone)
    {
        if (bone.cubes.isEmpty())
        {
            return null;
        }

        Vector3f min = new Vector3f(Float.MAX_VALUE);
        Vector3f max = new Vector3f(-Float.MAX_VALUE);

        for (ModelCube cube : bone.cubes)
        {
            min.min(new Vector3f(cube.origin).div(16F));
            max.max(new Vector3f(cube.origin).add(cube.size).div(16F));
        }

        return min.add(max).mul(0.5F);
    }

    /**
     * @param soft whether the faces follow the soft policy (back faces first when the setting asks for it);
     *             otherwise the draw keeps the culling of the model, as the live path does
     */
    private Replay replayOf(ModelInstance model, MatrixStack stack, boolean soft)
    {
        boolean backfaces = BBSSettings.softTransparencyBackfaces == null || BBSSettings.softTransparencyBackfaces.get();
        SoftFaceMode faces = soft ? SoftFacePolicy.decide(BBSRendering.isIrisShadersEnabled(), backfaces, model.culling) : null;
        boolean flip = SoftFaceReplay.flipsWinding(RenderSystem.getModelViewMatrix(), stack.peek().getPositionMatrix());

        return new Replay(SoftTextureState.capture(), faces, flip, model.culling);
    }

    /** What the live path had set when it would have drawn: textures, faces, lightmap and overlay. */
    private record Replay(SoftTextureState textures, SoftFaceMode faces, boolean flipWinding, boolean modelCulling)
    {
        private void run(MeshDraw mesh)
        {
            this.prepare();

            /* Only the geometry is drawn once per face pass; the colour effects around it run once. */
            if (this.faces == null)
            {
                mesh.wrap((geometry) -> () -> SoftFaceReplay.runPlain(this.modelCulling, geometry)).run();
            }
            else
            {
                mesh.wrap((geometry) -> () -> SoftFaceReplay.run(this.faces, this.flipWinding, geometry)).run();
            }
        }

        /** The depth-only stamp: no colour, one-sided. */
        private void runStamp(Runnable mesh)
        {
            this.prepare();

            RenderSystem.colorMask(false, false, false, false);

            try
            {
                SoftFaceReplay.run(SoftFaceMode.ONE_SIDED, this.flipWinding, mesh);
            }
            finally
            {
                RenderSystem.colorMask(true, true, true, true);
            }
        }

        private void prepare()
        {
            this.textures.apply();

            MinecraftClient.getInstance().gameRenderer.getLightmapTextureManager().enable();
            MinecraftClient.getInstance().gameRenderer.getOverlayTexture().setupOverlayColor();
        }
    }
}
