package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawGate;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawQueue;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparency;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.model.scene.SceneModel;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.rendering.soft.SoftDrawSpec;
import mchorse.bbs_mod.rendering.soft.SoftFaceMode;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;

import net.minecraft.client.gl.ShaderProgram;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * The soft and the post-composite queues for a BOBJ (emoticon) model. A BOBJ is one skinned mesh drawn in one call,
 * with the bones blended per vertex, so no bone can be queued on its own: the whole form is one entry, sorted by the
 * distance of its draw root against everything else in the queue. A translucent bone makes the mesh translucent where its
 * weights reach (see {@link mchorse.bbs_mod.bobj.BOBJVertexAlpha}); the entry is then soft as a whole. Inside the entry the faces follow the soft policy
 * (back faces first when the setting asks for it), as for a cubic form drawn as a whole.
 */
final class BobjSoftDraw
{
    /**
     * @return {@code true} if the form was queued and the caller must not draw it
     */
    boolean submit(ModelFormSoftDraw.Request request, BOBJModel bobj)
    {
        SoftTransparency queues = BBSModClient.getSoftTransparency();
        SoftDrawGate gate = queues.getGate();
        /* The gate decides with the form alpha times the lowest alpha the translucent bones give the mesh. */
        float meshAlpha = 1F;
        for (BOBJModelVAO vao : bobj.getVaos()) meshAlpha = Math.min(meshAlpha, vao.updateVertexAlpha());
        float alpha = request.alpha() * meshAlpha;

        if (gate.shouldDeferPostComposite(alpha, request.formNoshading(), request.ui(), request.picking()))
        {
            this.defer(queues.getPostComposite(), request, bobj, request.bbsProgram(), alpha);

            return true;
        }

        if (gate.shouldDefer(alpha, request.ui(), request.picking()))
        {
            this.defer(queues.getQueue(), request, bobj, request.program(), alpha);

            return true;
        }

        return false;
    }

    /**
     * A form with no body and shells that show (see {@code ModelFormSoftDraw#submitHidden}): the same decision as {@link #submit} with the opacity of the shells, which the bones do not touch.
     *
     * @return {@code true} if the form was queued and the caller must not draw it
     */
    boolean submitShells(ModelFormSoftDraw.Request request, BOBJModel bobj)
    {
        SoftTransparency queues = BBSModClient.getSoftTransparency();
        SoftDrawGate gate = queues.getGate();
        float alpha = request.shellAlpha();

        if (gate.shouldDeferPostComposite(alpha, request.formNoshading(), request.ui(), request.picking()))
        {
            this.defer(queues.getPostComposite(), request, bobj, request.bbsProgram(), alpha);

            return true;
        }

        if (gate.shouldDefer(alpha, request.ui(), request.picking()))
        {
            this.defer(queues.getQueue(), request, bobj, request.program(), alpha);

            return true;
        }

        return false;
    }

    private void defer(SoftDrawQueue queue, ModelFormSoftDraw.Request request, BOBJModel bobj, Supplier<ShaderProgram> program, float alpha)
    {
        boolean soft = SoftOpacityPolicy.isSoft(alpha);
        double distance = SoftFlatDraw.eyeDistanceSq(request.stack());

        /* An opaque no shading form goes first (lower render depth) so the soft ones are drawn over it. */
        SoftDrawSpec spec = soft ? SoftDrawSpec.forAlpha(alpha, SoftSortKey.of(0D, distance)) : new SoftDrawSpec(new SoftSortKey(-1D, distance, 0), true);
        SoftReplay replay = SoftReplay.of(request.model(), request.stack(), soft).asWhole();
        ModelFormSoftDraw.MeshDraw draw = request.mesh().apply(program);
        BobjPoseSnapshot pose = BobjPoseSnapshot.capture(bobj.getArmature());

        /* A one-sided draw culls the back faces, which are all a camera inside a limb sees of it: those limbs get a pass of their own. */
        boolean[] inside = replay.faces() == SoftFaceMode.ONE_SIDED ? this.bonesAround(request, bobj) : null;
        UnaryOperator<Runnable> insidePass = inside == null ? null : (geometry) -> () -> this.drawBones(bobj, inside, geometry);

        Runnable deferred = () -> pose.during(() -> replay.run(draw, insidePass));
        queue.submit(spec, bobj instanceof SceneModel scene ? scene.snapshotMorphs(deferred) : deferred);
    }

    /** The bones the camera is inside of, for the pose the armature has now; {@code null} when none. */
    private boolean[] bonesAround(ModelFormSoftDraw.Request request, BOBJModel bobj)
    {
        /* The space the vertices are in is the one the model is drawn in: the stack turned half a circle around Y */
        Matrix4f toEye = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(request.stack().peek().getPositionMatrix()).rotateY((float) Math.PI);

        if (Math.abs(toEye.determinant()) < 0.00000001F)
        {
            return null;
        }

        Vector3f eye = toEye.invert().transformPosition(new Vector3f());
        boolean[] result = null;
        for (BOBJModelVAO vao : bobj.getVaos())
        {
            boolean[] around = vao.bonesAround(eye);
            if (around == null) continue;
            if (result == null) result = around;
            else for (int bone = 0; bone < result.length; bone++) result[bone] |= around[bone];
        }
        return result;
    }

    private void drawBones(BOBJModel bobj, boolean[] bones, Runnable geometry)
    {
        for (BOBJModelVAO vao : bobj.getVaos()) vao.setBoneFilter(bones);

        try
        {
            geometry.run();
        }
        finally
        {
            for (BOBJModelVAO vao : bobj.getVaos()) vao.setBoneFilter(null);
        }
    }
}
