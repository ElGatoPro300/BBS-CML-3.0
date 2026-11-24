package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierStack;

/**
 * Applies numeric replay channel overlays (position, velocity, angles, fall, damage, sticks)
 * onto an {@link IEntity} for {@link ModifierReplayOverlay}.
 */
final class ModifierEntityChannelOverlay
{
    private ModifierEntityChannelOverlay()
    {}

    static void apply(
        IEntity entity,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack formModifiers,
        ModifierStack contextModifiers
    )
    {
        if (!ModifiersFeatures.isEnabled() || entity == null || context == null)
        {
            return;
        }

        double x = entity.getX();
        double y = entity.getY();
        double z = entity.getZ();
        double nx = fold("x", x, context, maps, tick, formModifiers, contextModifiers);
        double ny = fold("y", y, context, maps, tick, formModifiers, contextModifiers);
        double nz = fold("z", z, context, maps, tick, formModifiers, contextModifiers);
        double prevX = entity.getPrevX();
        double prevY = entity.getPrevY();
        double prevZ = entity.getPrevZ();
        double nPrevX = fold("x", prevX, context, maps, tick - 1F, formModifiers, contextModifiers);
        double nPrevY = fold("y", prevY, context, maps, tick - 1F, formModifiers, contextModifiers);
        double nPrevZ = fold("z", prevZ, context, maps, tick - 1F, formModifiers, contextModifiers);

        if (changed(x, nx) || changed(y, ny) || changed(z, nz) || changed(prevX, nPrevX) || changed(prevY, nPrevY) || changed(prevZ, nPrevZ))
        {
            entity.setPosition(nx, ny, nz);
            entity.setPrevX(nPrevX);
            entity.setPrevY(nPrevY);
            entity.setPrevZ(nPrevZ);
        }

        double vX = entity.getVelocity().x;
        double vY = entity.getVelocity().y;
        double vZ = entity.getVelocity().z;
        double nvX = fold("vX", vX, context, maps, tick, formModifiers, contextModifiers);
        double nvY = fold("vY", vY, context, maps, tick, formModifiers, contextModifiers);
        double nvZ = fold("vZ", vZ, context, maps, tick, formModifiers, contextModifiers);

        if (changed(vX, nvX) || changed(vY, nvY) || changed(vZ, nvZ))
        {
            entity.setVelocity((float) nvX, (float) nvY, (float) nvZ);
        }

        overlayEntityAngle(entity, "yaw", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityAngle(entity, "pitch", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityAngle(entity, "headYaw", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityAngle(entity, "bodyYaw", context, maps, tick, formModifiers, contextModifiers);

        double fall = entity.getFallDistance();
        double nFall = fold("fall", fall, context, maps, tick, formModifiers, contextModifiers);

        if (changed(fall, nFall))
        {
            entity.setFallDistance((float) nFall);
        }

        int hurt = entity.getHurtTimer();
        double nHurt = fold("damage", hurt, context, maps, tick, formModifiers, contextModifiers);

        if (changed(hurt, nHurt))
        {
            entity.setHurtTimer((int) Math.round(nHurt));
        }

        overlayEntityStick(entity, 0, "stick_lx", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 1, "stick_ly", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 2, "stick_rx", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 3, "stick_ry", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 4, "trigger_l", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 5, "trigger_r", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 6, "extra1_x", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 7, "extra1_y", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 8, "extra2_x", context, maps, tick, formModifiers, contextModifiers);
        overlayEntityStick(entity, 9, "extra2_y", context, maps, tick, formModifiers, contextModifiers);
    }

    private static double fold(
        String trackId,
        double base,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack formModifiers,
        ModifierStack contextModifiers
    )
    {
        return ModifierReplayOverlay.resolveNumericTrackValue(trackId, base, context, maps, tick, formModifiers, contextModifiers, null, InstanceContext.ROOT);
    }

    private static boolean changed(double before, double after)
    {
        return Math.abs(after - before) > ModifierReplayOverlay.APPLY_EPSILON;
    }

    private static void overlayEntityAngle(
        IEntity entity,
        String trackId,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack formModifiers,
        ModifierStack contextModifiers
    )
    {
        double current = angleOf(entity, trackId, false);
        double previous = angleOf(entity, trackId, true);
        double next = fold(trackId, current, context, maps, tick, formModifiers, contextModifiers);
        double nextPrev = fold(trackId, previous, context, maps, tick - 1F, formModifiers, contextModifiers);

        if (!changed(current, next) && !changed(previous, nextPrev))
        {
            return;
        }

        switch (trackId)
        {
            case "yaw" ->
            {
                entity.setYaw((float) next);
                entity.setPrevYaw((float) nextPrev);
            }
            case "pitch" ->
            {
                entity.setPitch((float) next);
                entity.setPrevPitch((float) nextPrev);
            }
            case "headYaw" ->
            {
                entity.setHeadYaw((float) next);
                entity.setPrevHeadYaw((float) nextPrev);
            }
            case "bodyYaw" ->
            {
                entity.setBodyYaw((float) next);
                entity.setPrevBodyYaw((float) nextPrev);
            }
            default ->
            {}
        }
    }

    private static double angleOf(IEntity entity, String trackId, boolean previous)
    {
        return switch (trackId)
        {
            case "yaw" -> previous ? entity.getPrevYaw() : entity.getYaw();
            case "pitch" -> previous ? entity.getPrevPitch() : entity.getPitch();
            case "headYaw" -> previous ? entity.getPrevHeadYaw() : entity.getHeadYaw();
            case "bodyYaw" -> previous ? entity.getPrevBodyYaw() : entity.getBodyYaw();
            default -> 0D;
        };
    }

    private static void overlayEntityStick(
        IEntity entity,
        int index,
        String trackId,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack formModifiers,
        ModifierStack contextModifiers
    )
    {
        float[] sticks = entity.getExtraVariables();

        if (sticks == null || index < 0 || index >= sticks.length)
        {
            return;
        }

        double next = fold(trackId, sticks[index], context, maps, tick, formModifiers, contextModifiers);

        if (changed(sticks[index], next))
        {
            sticks[index] = (float) next;
        }
    }
}
