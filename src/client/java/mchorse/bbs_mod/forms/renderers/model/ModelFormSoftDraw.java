package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawGate;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawQueue;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparency;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.rendering.soft.SoftClass;
import mchorse.bbs_mod.rendering.soft.SoftDrawSpec;
import mchorse.bbs_mod.rendering.soft.SoftFaceMode;
import mchorse.bbs_mod.rendering.soft.SoftFacePolicy;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;

import net.minecraft.client.MinecraftClient;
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
import java.util.function.Supplier;

/**
 * Sends the mesh of a soft (translucent) model form to the soft draw queue
 * instead of drawing it in the middle of the entity pass. The queue draws it
 * later, back to front, so a soft form no longer writes depth over opaque
 * geometry that is drawn after it.
 * <ul>
 *     <li>A soft form is one entry.</li>
 *     <li>An opaque form with soft bones draws its opaque bones live and sends
 *     each soft bone as its own entry, sorted by the bone. With several soft
 *     bones their colour leaves depth alone and a depth-only stamp follows, so
 *     a far soft bone is not erased by a near one.</li>
 * </ul>
 * Only cubic models are deferred: they can be put back into the exact pose of
 * the moment (several forms share one model instance, see
 * {@link ModelPoseSnapshot}). Other model kinds keep drawing live.
 */
public final class ModelFormSoftDraw
{
    private static final int TEXTURE_SLOTS = 12;

    /**
     * @param mesh  builds the mesh draw, called when a draw is queued (or drawn live) so it can snapshot what
     *              the form states change; it is replayed later with the model in its pose of now
     * @param stamp builds a draw of the whole mesh without effects, used as the depth-only stamp
     * @return {@code true} if the mesh was handled here (queued, or drawn live for the opaque part) and the
     *         caller must not draw it
     */
    public boolean submit(ModelInstance model, MatrixStack stack, float alpha, boolean ui, boolean picking, Supplier<Runnable> mesh, Supplier<Runnable> stamp)
    {
        if (!(model.model instanceof Model cubic))
        {
            return false;
        }

        SoftTransparency soft = BBSModClient.getSoftTransparency();
        SoftDrawGate gate = soft.getGate();

        if (!gate.canDefer(ui, picking))
        {
            return false;
        }

        if (SoftOpacityPolicy.isSoft(alpha))
        {
            this.deferForm(soft.getQueue(), model, cubic, stack, alpha, mesh);

            return true;
        }

        return this.deferBones(soft.getQueue(), model, cubic, stack, alpha, mesh, stamp);
    }

    private void deferForm(SoftDrawQueue queue, ModelInstance model, Model cubic, MatrixStack stack, float alpha, Supplier<Runnable> mesh)
    {
        ModelPoseSnapshot pose = ModelPoseSnapshot.capture(cubic.getAllGroups());
        Replay replay = this.replayOf(model, stack);
        SoftSortKey key = SoftSortKey.of(0D, this.eyeDistanceSq(stack));
        Runnable draw = mesh.get();

        queue.submit(SoftDrawSpec.forAlpha(alpha, key), () -> pose.during(() -> replay.run(draw)));
    }

    private boolean deferBones(SoftDrawQueue queue, ModelInstance model, Model cubic, MatrixStack stack, float alpha, Supplier<Runnable> mesh, Supplier<Runnable> stamp)
    {
        List<ModelGroup> softBones = new ArrayList<>();
        Set<ModelGroup> hidden = new HashSet<>();

        for (ModelGroup group : cubic.getAllGroups())
        {
            if (!group.visible || (group.cubes.isEmpty() && group.meshes.isEmpty()))
            {
                continue;
            }

            SoftClass bone = SoftOpacityPolicy.classifyBone(alpha, group.color.a);

            if (bone == SoftClass.SOFT)
            {
                softBones.add(group);
            }
            else if (bone == SoftClass.HIDDEN)
            {
                hidden.add(group);
            }
        }

        if (softBones.isEmpty())
        {
            return false;
        }

        ModelPoseSnapshot pose = ModelPoseSnapshot.capture(cubic.getAllGroups());
        Set<ModelGroup> soft = new HashSet<>(softBones);
        Replay replay = this.replayOf(model, stack);
        Map<String, Double> distances = this.boneDistances(cubic, softBones, stack);
        boolean writesDepth = SoftOpacityPolicy.boneColorWritesDepth(softBones.size());
        SoftSortKey nearest = null;

        /* The opaque bones stay on the live path; soft and fully transparent bones leave it. */
        pose.restrictVisible((group) -> !soft.contains(group) && !hidden.contains(group)).during(mesh.get());

        for (ModelGroup bone : softBones)
        {
            float boneAlpha = SoftOpacityPolicy.effectiveAlpha(alpha, bone.color.a);
            SoftSortKey key = SoftSortKey.of(0D, distances.get(bone.id));
            ModelPoseSnapshot only = pose.restrictVisible((group) -> group == bone);
            Runnable draw = mesh.get();

            if (nearest == null || key.distanceSq() < nearest.distanceSq())
            {
                nearest = key;
            }

            queue.submit(
                new SoftDrawSpec(key, writesDepth && SoftOpacityPolicy.writesDepth(boneAlpha), SoftOpacityPolicy.flushesAfterFluids(boneAlpha)),
                () -> only.during(() -> replay.run(draw))
            );
        }

        if (SoftOpacityPolicy.needsDepthStamp(softBones.size()))
        {
            ModelPoseSnapshot all = pose.restrictVisible(soft::contains);
            Runnable draw = stamp.get();

            /* The same position as the nearest bone but after it: the stamp is the last soft draw of the actor. */
            queue.submit(new SoftDrawSpec(nearest.withTieBreak(1), true, true), () -> all.during(() -> replay.runStamp(draw)));
        }

        return true;
    }

    /** Eye-space squared distance of the pivot of every bone, which stands for where the bone is. */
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
        double fallback = this.eyeDistanceSq(stack);

        CubicRenderer.collectPivotFrames(cubic, wanted, frames, null);

        for (ModelGroup bone : bones)
        {
            CubicRenderer.PivotFrame frame = frames.get(bone.id);

            if (frame == null)
            {
                distances.put(bone.id, fallback);

                continue;
            }

            Vector3f position = eye.transformPosition(new Vector3f(frame.position()));

            distances.put(bone.id, SoftSortKey.lengthSq(position.x, position.y, position.z));
        }

        return distances;
    }

    /** Squared distance from the camera to the draw root, in eye space (valid for both shader paths). */
    private double eyeDistanceSq(MatrixStack stack)
    {
        Matrix4f eye = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(stack.peek().getPositionMatrix());
        Vector3f position = eye.getTranslation(new Vector3f());

        return SoftSortKey.lengthSq(position.x, position.y, position.z);
    }

    private Replay replayOf(ModelInstance model, MatrixStack stack)
    {
        int[] textures = new int[TEXTURE_SLOTS];

        for (int i = 0; i < TEXTURE_SLOTS; i++)
        {
            textures[i] = RenderSystem.getShaderTexture(i);
        }

        boolean backfaces = BBSSettings.softTransparencyBackfaces == null || BBSSettings.softTransparencyBackfaces.get();
        SoftFaceMode faces = SoftFacePolicy.decide(BBSRendering.isIrisShadersEnabled(), backfaces, model.culling);
        boolean flip = SoftFaceReplay.flipsWinding(RenderSystem.getModelViewMatrix(), stack.peek().getPositionMatrix());

        return new Replay(textures, faces, flip);
    }

    /** What the live path had set when it would have drawn: textures, faces, lightmap and overlay. */
    private record Replay(int[] textures, SoftFaceMode faces, boolean flipWinding)
    {
        private void run(Runnable mesh)
        {
            this.prepare();
            SoftFaceReplay.run(this.faces, this.flipWinding, mesh);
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
            for (int i = 0; i < this.textures.length; i++)
            {
                RenderSystem.setShaderTexture(i, this.textures[i]);
            }

            MinecraftClient.getInstance().gameRenderer.getLightmapTextureManager().enable();
            MinecraftClient.getInstance().gameRenderer.getOverlayTexture().setupOverlayColor();
        }
    }
}
