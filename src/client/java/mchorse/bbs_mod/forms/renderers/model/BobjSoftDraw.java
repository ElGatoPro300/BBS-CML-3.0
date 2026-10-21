package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawGate;
import mchorse.bbs_mod.client.rendering.soft.SoftDrawQueue;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparency;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.rendering.soft.SoftDrawSpec;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;

import net.minecraft.client.gl.ShaderProgram;

import java.util.function.Supplier;

/**
 * The soft and the post-composite queues for a BOBJ (emoticon) model. A BOBJ is one skinned mesh drawn in one call,
 * with the bones blended per vertex, so no bone can be queued on its own: the whole form is one entry, sorted by the
 * distance of its draw root against everything else in the queue. Inside the entry the faces follow the soft policy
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
        float alpha = request.alpha();

        if (gate.shouldDeferPostComposite(alpha, request.formNoshading(), request.ui(), request.picking()))
        {
            this.defer(queues.getPostComposite(), request, bobj, request.bbsProgram());

            return true;
        }

        if (gate.shouldDefer(alpha, request.ui(), request.picking()))
        {
            this.defer(queues.getQueue(), request, bobj, request.program());

            return true;
        }

        return false;
    }

    private void defer(SoftDrawQueue queue, ModelFormSoftDraw.Request request, BOBJModel bobj, Supplier<ShaderProgram> program)
    {
        float alpha = request.alpha();
        boolean soft = SoftOpacityPolicy.isSoft(alpha);
        double distance = SoftFlatDraw.eyeDistanceSq(request.stack());

        /* An opaque no shading form goes first (lower render depth) so the soft ones are drawn over it. */
        SoftDrawSpec spec = soft ? SoftDrawSpec.forAlpha(alpha, SoftSortKey.of(0D, distance)) : new SoftDrawSpec(new SoftSortKey(-1D, distance, 0), true);
        SoftReplay replay = SoftReplay.of(request.model(), request.stack(), soft);
        ModelFormSoftDraw.MeshDraw draw = request.mesh().apply(program);
        BobjPoseSnapshot pose = BobjPoseSnapshot.capture(bobj.getArmature());

        queue.submit(spec, () -> pose.during(() -> replay.run(draw)));
    }
}
