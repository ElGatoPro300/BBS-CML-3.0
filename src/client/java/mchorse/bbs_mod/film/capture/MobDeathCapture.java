package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.actions.types.MobDeathActionClip;
import mchorse.bbs_mod.actions.types.item.ItemDropActionClip;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * What is written into the replay of a mob that dies: the frames of the death, the end of its
 * fire, the drops, and at the end the moment it disappears (hidden, with the puff of smoke).
 */
final class MobDeathCapture
{
    private static final double DROP_SCAN_RADIUS = 2D;
    private static final int FRESH_DROP_AGE = 2;
    private static final String DEATH_TIME = "mob_death_time";
    private static final String ON_FIRE = "mob_on_fire";
    private static final String VISIBLE = "visible";

    private MobDeathCapture()
    {}

    /** The first tick of the death: the pose it died in, the fire out and what it dropped. */
    static void begin(Replay replay, CaptureSession session, Entity entity, int tick, ClientLevel world)
    {
        if (entity instanceof LivingEntity living)
        {
            /* A mob that is already lying down keeps the last pose seen alive */
            if (living.isAlive() || living.deathTime <= 1)
            {
                samplePose(session.death, living);
            }
            else
            {
                session.death.set(session.last);
            }
        }
        else
        {
            session.death.set(session.last);
        }

        ReplayPropertyWriter.insert(replay, ON_FIRE, tick, Boolean.FALSE);
        session.lastFire = Boolean.FALSE;

        if (!captureNearbyDrops(replay, tick, session.death, world) && entity instanceof LivingEntity living)
        {
            captureEquipmentDrops(replay, living, tick, session.death);
        }
    }

    /** One frame of the death: the mob as it is, or where it was when it vanished. */
    static void frame(Replay replay, CaptureSession session, Entity entity, int tick, int deathTime)
    {
        if (entity != null)
        {
            samplePose(session.last, entity);
            session.death.set(session.last);

            MCEntity wrapper = new MCEntity(entity);

            wrapper.update();
            replay.keyframes.recordChanged(tick, wrapper, MobCaptureRecorder.MOB_GROUPS);
        }
        else
        {
            replay.keyframes.recordChanged(tick, stubAt(session.death), MobCaptureRecorder.MOB_GROUPS);
        }

        ReplayPropertyWriter.insertBaseline(replay, DEATH_TIME, tick, 0F);
        ReplayPropertyWriter.insertIfChanged(replay, DEATH_TIME, tick, (float) deathTime);
        replay.keyframes.damage.insertIfChanged(tick, 10D);
    }

    /** The mob shows up at the tick (the successor of a conversion): hidden until then. */
    static void appear(Replay replay, int tick)
    {
        if (tick <= 0)
        {
            return;
        }

        ReplayPropertyWriter.insert(replay, VISIBLE, tick - 1, Boolean.FALSE);
        ReplayPropertyWriter.insert(replay, VISIBLE, tick, Boolean.TRUE);
    }

    /** A dead player is back at the tick: shown again and standing, not lying dead. */
    static void revive(Replay replay, int tick)
    {
        appear(replay, tick);
        ReplayPropertyWriter.insert(replay, DEATH_TIME, tick, 0F);
    }

    /** The mob is gone at the tick: hidden from then on, and the puff of smoke when it had died. */
    static void disappear(Replay replay, int tick, boolean withSmoke)
    {
        if (tick < 0)
        {
            return;
        }

        if (tick > 0)
        {
            ReplayPropertyWriter.insert(replay, VISIBLE, tick - 1, Boolean.TRUE);
        }

        ReplayPropertyWriter.insert(replay, VISIBLE, tick, Boolean.FALSE);

        if (withSmoke)
        {
            BaseValue.edit(replay.actions, (actions) ->
            {
                MobDeathActionClip clip = new MobDeathActionClip();

                clip.tick.set(tick);
                clip.duration.set(1);
                actions.addClip(clip);
            });
        }
    }

    /** Fire is a property of the form: only its changes are written. */
    static void recordFire(Replay replay, CaptureSession session, LivingEntity living, int tick)
    {
        recordStance(replay, session, living, tick);

        boolean fire = living.getRemainingFireTicks() > 0;

        if (session.lastFire == null || session.lastFire.booleanValue() != fire)
        {
            ReplayPropertyWriter.insertIfChanged(replay, ON_FIRE, tick, fire);
            session.lastFire = fire;
        }
    }

    /** The aggressive stance (a zombie with a target holds its arms up) is a property of the form: only its changes are written. */
    private static void recordStance(Replay replay, CaptureSession session, LivingEntity living, int tick)
    {
        if (!(living instanceof Mob mob))
        {
            return;
        }

        boolean aggressive = mob.isAggressive();
        boolean before = session.lastAggressive != null && session.lastAggressive.booleanValue();

        if (aggressive != before)
        {
            /* The track holds its first value from the start of the film: a mob that raises its arms later must not have them up before */
            ReplayPropertyWriter.insertBaseline(replay, "mob_aggressive", tick, before);
            ReplayPropertyWriter.insert(replay, "mob_aggressive", tick, aggressive);
        }

        session.lastAggressive = aggressive;
    }

    static void samplePose(PoseState pose, Entity entity)
    {
        boolean living = entity instanceof LivingEntity;

        pose.set(
            entity.getX(), entity.getY(), entity.getZ(),
            entity.getYRot(), entity.getXRot(),
            living ? ((LivingEntity) entity).getYHeadRot() : entity.getYRot(),
            living ? ((LivingEntity) entity).yBodyRot : entity.getYRot()
        );
    }

    private static StubEntity stubAt(PoseState pose)
    {
        StubEntity stub = new StubEntity(Minecraft.getInstance().level);

        stub.setPosition(pose.x, pose.y, pose.z);
        stub.setPrevX(pose.x);
        stub.setPrevY(pose.y);
        stub.setPrevZ(pose.z);
        stub.setYaw(pose.yaw);
        stub.setPitch(pose.pitch);
        stub.setHeadYaw(pose.headYaw);
        stub.setBodyYaw(pose.bodyYaw);
        stub.setPrevYaw(pose.yaw);
        stub.setPrevPitch(pose.pitch);
        stub.setPrevHeadYaw(pose.headYaw);
        stub.setPrevBodyYaw(pose.bodyYaw);
        stub.setHurtTimer(10);
        stub.setSneaking(false);
        stub.setSprinting(false);
        stub.setOnGround(true);
        stub.setVelocity(0F, 0F, 0F);

        return stub;
    }

    /** The items that just appeared where the mob died, as drop clips; false when there are none. */
    private static boolean captureNearbyDrops(Replay replay, int tick, PoseState at, ClientLevel world)
    {
        if (world == null)
        {
            return false;
        }

        AABB box = new AABB(
            at.x - DROP_SCAN_RADIUS, at.y - DROP_SCAN_RADIUS, at.z - DROP_SCAN_RADIUS,
            at.x + DROP_SCAN_RADIUS, at.y + DROP_SCAN_RADIUS, at.z + DROP_SCAN_RADIUS
        );
        List<ItemEntity> items = world.getEntitiesOfClass(ItemEntity.class, box, (item) -> item.tickCount <= FRESH_DROP_AGE);
        boolean found = false;

        for (ItemEntity item : items)
        {
            if (!item.getItem().isEmpty())
            {
                addDropClip(replay, tick, item.position(), item.getDeltaMovement(), item.getItem());
                found = true;
            }
        }

        return found;
    }

    /** The equipment of the mob falls where it died when no drop was seen. */
    private static void captureEquipmentDrops(Replay replay, LivingEntity living, int tick, PoseState at)
    {
        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            ItemStack stack = living.getItemBySlot(slot);

            if (stack.isEmpty())
            {
                continue;
            }

            Vec3 velocity = new Vec3(
                (living.getRandom().nextDouble() - 0.5D) * 0.2D,
                living.getRandom().nextDouble() * 0.2D + 0.1D,
                (living.getRandom().nextDouble() - 0.5D) * 0.2D
            );

            addDropClip(replay, tick, new Vec3(at.x, at.y + 0.5D, at.z), velocity, stack);
        }
    }

    private static void addDropClip(Replay replay, int tick, Vec3 position, Vec3 velocity, ItemStack stack)
    {
        BaseValue.edit(replay.actions, (actions) ->
        {
            ItemDropActionClip clip = new ItemDropActionClip();

            clip.tick.set(tick);
            clip.duration.set(1);
            clip.posX.set(position.x);
            clip.posY.set(position.y);
            clip.posZ.set(position.z);
            clip.velocityX.set((float) velocity.x);
            clip.velocityY.set((float) velocity.y);
            clip.velocityZ.set((float) velocity.z);
            clip.itemStack.set(stack.copy());
            actions.addClip(clip);
        });
    }
}
