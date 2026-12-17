package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.entity.MobStepSounds;
import mchorse.bbs_mod.film.groups.ReplayGroups;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovParticleClip;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.PlayerAnimationAdapter;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ConsumableComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.consume.UseAction;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ItemStackParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;

/**
 * Emits keyframe-driven sprint dust, footstep sounds, and item eating/drinking particles
 * for replay entities in {@link BaseFilmController}.
 */
final class FilmReplayMotionFx
{
    private final Map<String, Integer> lastMotionFxTicks = new HashMap<>();
    private final Map<String, Integer> lastItemUseTicks = new HashMap<>();
    private final Map<String, Float> stepDistances = new HashMap<>();
    private final Map<String, MobStepSounds> mobSteps = new HashMap<>();

    void clear()
    {
        this.lastMotionFxTicks.clear();
        this.lastItemUseTicks.clear();
        this.stepDistances.clear();
        this.mobSteps.clear();
    }

    /**
     * Crumbs and splashes while a replay eats or drinks, like the vanilla item particles.
     * The recorded use ticks drive them, once per film tick.
     */
    void emitItemUseParticles(Replay replay, int ticks, IEntity entity, boolean paused)
    {
        if (PovParticleClip.hasRecorded(replay, ticks, "minecraft:item"))
        {
            return;
        }

        World world = MinecraftClient.getInstance().world;
        PlayerAnimationState state = entity.getPlayerAnimationState();

        if (paused || world == null || MinecraftClient.getInstance().player == null || !ReplayGroups.isEnabled(replay) || !state.has(PlayerAnimationState.USING_ITEM) || state.useTicks() < 7)
        {
            return;
        }

        UseAction action = PlayerAnimationAdapter.getUseAction(entity);
        ItemStack stack = entity.getEquipmentStack(state.has(PlayerAnimationState.USING_OFFHAND) ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND);

        if (stack.isEmpty() || (action != UseAction.EAT && action != UseAction.DRINK))
        {
            return;
        }

        int remaining = stack.getMaxUseTime(MinecraftClient.getInstance().player) - state.useTicks();

        if (remaining < 0 || remaining % 4 != 0)
        {
            return;
        }

        String id = replay.getId();
        Integer last = this.lastItemUseTicks.get(id);

        if (last != null && last == ticks)
        {
            return;
        }

        this.lastItemUseTicks.put(id, ticks);

        ConsumableComponent consumable = stack.get(DataComponentTypes.CONSUMABLE);

        if (consumable == null)
        {
            return;
        }

        double soundY = entity.getY() + entity.getEyeHeight();

        if (action == UseAction.DRINK)
        {
            world.playSoundClient(entity.getX(), soundY, entity.getZ(), consumable.sound().value(), SoundCategory.NEUTRAL, 0.5F, world.random.nextFloat() * 0.1F + 0.9F, false);
        }
        else
        {
            world.playSoundClient(entity.getX(), soundY, entity.getZ(), consumable.sound().value(), SoundCategory.NEUTRAL, 0.5F + 0.5F * world.random.nextInt(2), (world.random.nextFloat() - world.random.nextFloat()) * 0.2F + 1F, false);
        }

        ItemStackParticleEffect effect = new ItemStackParticleEffect(ParticleTypes.ITEM, stack.copy());

        for (int i = 0; i < 5; i++)
        {
            Vec3d velocity = new Vec3d(((double) world.random.nextFloat() - 0.5D) * 0.1D, world.random.nextDouble() * 0.1D + 0.1D, 0D)
                .rotateX(-MathUtils.toRad(entity.getPitch())).rotateY(-MathUtils.toRad(entity.getYaw()));
            Vec3d position = new Vec3d(((double) world.random.nextFloat() - 0.5D) * 0.3D, (double) (-world.random.nextFloat()) * 0.6D - 0.3D, 0.6D)
                .rotateX(-MathUtils.toRad(entity.getPitch())).rotateY(-MathUtils.toRad(entity.getYaw()))
                .add(entity.getX(), entity.getY() + entity.getEyeHeight(), entity.getZ());

            world.addParticleClient(effect, position.x, position.y, position.z, velocity.x, velocity.y + 0.05D, velocity.z);
        }
    }

    /**
     * Sprint dust and step sounds for non-actor replays, driven by the keyframes.
     * Evaluated once per film tick, so a parked playhead stays silent.
     */
    void emitStubMotionFx(Replay replay, int ticks, IEntity entity, boolean paused)
    {
        boolean sprint = replay.actor.get() || BBSSettings.replaySprintParticles.get();
        boolean step = BBSSettings.replayStepSound.get();
        World world = MinecraftClient.getInstance().world;

        if ((!sprint && !step) || paused || world == null || !ReplayGroups.isEnabled(replay))
        {
            return;
        }

        String id = replay.getId();
        Integer last = this.lastMotionFxTicks.get(id);

        if (last != null && last == ticks)
        {
            return;
        }

        this.lastMotionFxTicks.put(id, ticks);

        boolean consecutive = last != null && last == ticks - 1;

        if (replay.keyframes.grounded.interpolate(ticks) <= 0D)
        {
            this.stepDistances.remove(id);

            return;
        }

        double vX = replay.keyframes.vX.interpolate(ticks);
        double vZ = replay.keyframes.vZ.interpolate(ticks);
        double speed = vX * vX + vZ * vZ;
        double xPos = replay.keyframes.x.interpolate(ticks);
        double yPos = replay.keyframes.y.interpolate(ticks);
        double zPos = replay.keyframes.z.interpolate(ticks);
        BlockPos pos = BlockPos.ofFloored(xPos, yPos - 0.2D, zPos);

        if (world.isAir(pos))
        {
            return;
        }

        if (step)
        {
            double moved = Math.hypot(xPos - replay.keyframes.x.interpolate(ticks - 1), zPos - replay.keyframes.z.interpolate(ticks - 1));
            float walked = consecutive && moved <= 8D ? this.stepDistances.getOrDefault(id, 0F) + (float) moved * 0.6F : 0F;

            if (walked >= 1F)
            {
                walked -= 1F;
                this.playStep(world, id, entity.getForm(), xPos, yPos, zPos, pos);
            }

            this.stepDistances.put(id, walked);
        }

        if (sprint && replay.keyframes.sprinting.interpolate(ticks) > 0D && speed >= 0.001D && !PovParticleClip.hasRecorded(replay, ticks, "minecraft:block"))
        {
            Form form = replay.form.get();
            double width = form != null ? form.hitboxWidth.get() : 0.6D;
            double x = xPos + (world.random.nextDouble() - 0.5D) * width;
            double z = zPos + (world.random.nextDouble() - 0.5D) * width;

            world.addParticleClient(new BlockStateParticleEffect(ParticleTypes.BLOCK, world.getBlockState(pos)), x, yPos + 0.1D, z, 0D, 0.1D, 0D);
        }
    }

    /** A mob form steps like its mob, anything else like the block under it. */
    private void playStep(World world, String id, Form form, double x, double y, double z, BlockPos pos)
    {
        BlockState state = world.getBlockState(pos);

        if (!this.mobSteps.computeIfAbsent(id, (key) -> new MobStepSounds()).play(world, form, x, y, z, pos, state))
        {
            BlockSoundGroup group = state.getSoundGroup();

            world.playSoundClient(x, y, z, group.getStepSound(), SoundCategory.PLAYERS, group.getVolume() * 0.15F, group.getPitch(), false);
        }
    }
}
