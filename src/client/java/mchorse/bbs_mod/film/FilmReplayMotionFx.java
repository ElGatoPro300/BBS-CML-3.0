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

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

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

        Level world = Minecraft.getInstance().level;
        PlayerAnimationState state = entity.getPlayerAnimationState();

        if (paused || world == null || Minecraft.getInstance().player == null || !ReplayGroups.isEnabled(replay) || !state.has(PlayerAnimationState.USING_ITEM) || state.useTicks() < 7)
        {
            return;
        }

        ItemUseAnimation action = PlayerAnimationAdapter.getUseAction(entity);
        ItemStack stack = entity.getEquipmentStack(state.has(PlayerAnimationState.USING_OFFHAND) ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND);

        if (stack.isEmpty() || (action != ItemUseAnimation.EAT && action != ItemUseAnimation.DRINK))
        {
            return;
        }

        int remaining = stack.getUseDuration(Minecraft.getInstance().player) - state.useTicks();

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

        Consumable consumable = stack.get(DataComponents.CONSUMABLE);

        if (consumable == null)
        {
            return;
        }

        double soundY = entity.getY() + entity.getEyeHeight();

        consumable.sound().ifPresent(sound ->
        {
            if (action == ItemUseAnimation.DRINK)
            {
                world.playLocalSound(entity.getX(), soundY, entity.getZ(), sound.value(), SoundSource.NEUTRAL, 0.5F, world.getRandom().nextFloat() * 0.1F + 0.9F, false);
            }
            else
            {
                world.playLocalSound(entity.getX(), soundY, entity.getZ(), sound.value(), SoundSource.NEUTRAL, 0.5F + 0.5F * world.getRandom().nextInt(2), (world.getRandom().nextFloat() - world.getRandom().nextFloat()) * 0.2F + 1F, false);
            }
        });

        ItemParticleOption effect = new ItemParticleOption(ParticleTypes.ITEM, stack.getItem());

        for (int i = 0; i < 5; i++)
        {
            Vec3 velocity = new Vec3(((double) world.getRandom().nextFloat() - 0.5D) * 0.1D, world.getRandom().nextDouble() * 0.1D + 0.1D, 0D)
                .xRot(-MathUtils.toRad(entity.getPitch())).yRot(-MathUtils.toRad(entity.getYaw()));
            Vec3 position = new Vec3(((double) world.getRandom().nextFloat() - 0.5D) * 0.3D, (double) (-world.getRandom().nextFloat()) * 0.6D - 0.3D, 0.6D)
                .xRot(-MathUtils.toRad(entity.getPitch())).yRot(-MathUtils.toRad(entity.getYaw()))
                .add(entity.getX(), entity.getY() + entity.getEyeHeight(), entity.getZ());

            world.addParticle(effect, position.x, position.y, position.z, velocity.x, velocity.y + 0.05D, velocity.z);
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
        Level world = Minecraft.getInstance().level;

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
        BlockPos pos = BlockPos.containing(xPos, yPos - 0.2D, zPos);

        if (world.isEmptyBlock(pos))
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
            double x = xPos + (world.getRandom().nextDouble() - 0.5D) * width;
            double z = zPos + (world.getRandom().nextDouble() - 0.5D) * width;

            world.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, world.getBlockState(pos)), x, yPos + 0.1D, z, 0D, 0.1D, 0D);
        }
    }

    /** A mob form steps like its mob, anything else like the block under it. */
    private void playStep(Level world, String id, Form form, double x, double y, double z, BlockPos pos)
    {
        BlockState state = world.getBlockState(pos);

        if (!this.mobSteps.computeIfAbsent(id, (key) -> new MobStepSounds()).play(world, form, x, y, z, pos, state))
        {
            BlockSoundSet group = state.getSounds(world);

            group.stepSound().ifPresent((sound) ->
                world.playLocalSound(x, y, z, sound.value(), SoundSource.PLAYERS, group.volume() * 0.15F, group.pitch(), false)
            );
        }
    }
}
