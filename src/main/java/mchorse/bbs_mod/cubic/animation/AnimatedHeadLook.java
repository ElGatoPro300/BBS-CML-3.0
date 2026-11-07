package mchorse.bbs_mod.cubic.animation;

import mchorse.bbs_mod.cubic.IModelInstance;
import mchorse.bbs_mod.cubic.RigBone;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.interps.Lerps;

import org.joml.Vector3f;

/** Head look for clip-animated skinned rigs; explicit pose overlays still run afterwards. */
public final class AnimatedHeadLook
{
    public static void apply(IEntity entity, IModelInstance instance, float transition)
    {
        if (entity == null || instance == null || instance.getModel().getAllBOBJBones().isEmpty()) return;
        IModelInstance.HeadLook settings = instance.getHeadLook();
        RigBone bone = instance.getModel().getBone(settings.bone());
        if (bone == null) return;
        float yaw = Lerps.lerp(entity.getPrevHeadYaw(), entity.getHeadYaw(), transition) - Lerps.lerp(entity.getPrevBodyYaw(), entity.getBodyYaw(), transition);
        yaw = (yaw % 360F + 540F) % 360F - 180F;
        float pitch = Lerps.lerp(entity.getPrevPitch(), entity.getPitch(), transition);
        if (settings.limit() > 0F)
        {
            yaw = Math.max(-settings.limit(), Math.min(settings.limit(), yaw));
            pitch = Math.max(-settings.limit(), Math.min(settings.limit(), pitch));
        }
        if (Math.abs(yaw) < 0.001F && (!settings.pitch() || Math.abs(pitch) < 0.001F)) return;
        Vector3f rotation = bone.toCompatibleEuler(new Vector3f());
        if (settings.pitch()) rotation.x = (float) Math.toRadians(pitch);
        rotation.y = (float) Math.toRadians(-yaw);
        bone.setChannelRotation(rotation.x, rotation.y, rotation.z);
        bone.setOrient(null);
    }

    private AnimatedHeadLook()
    {}
}
