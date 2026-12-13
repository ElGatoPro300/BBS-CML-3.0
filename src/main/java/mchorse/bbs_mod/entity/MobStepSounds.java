package mchorse.bbs_mod.entity;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.ActionEntityData;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;

import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.StringNbtReader;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.List;

/**
 * Plays the footsteps of the mob a mob form wears. A mob that is never spawned is kept to be asked
 * for them, so whatever the mob does in its own step method applies.
 */
public final class MobStepSounds
{
    private Entity mob;
    private World world;
    private String id = "";
    private String nbt = "";

    /**
     * Play one step at the given place, on the logical side of the world.
     *
     * @return false when the form has no mob to ask, so the caller plays the step of the block
     */
    public boolean play(World world, Form form, double x, double y, double z, BlockPos pos, BlockState state)
    {
        List<IStepSoundSource.Step> steps = this.capture(world, form, x, y, z, pos, state);

        if (steps == null)
        {
            return false;
        }

        for (IStepSoundSource.Step step : steps)
        {
            if (world.isClient())
            {
                world.playSoundClient(x, y, z, step.sound(), this.mob.getSoundCategory(), step.volume(), step.pitch(), false);
            }
            else
            {
                world.playSound(null, x, y, z, step.sound(), this.mob.getSoundCategory(), step.volume(), step.pitch());
            }
        }

        return true;
    }

    /**
     * The sounds of one step at the given place, for a caller that plays them its own way.
     *
     * @return null when the form has no mob to ask, or the setting asks for the steps of the block
     */
    public List<IStepSoundSource.Step> capture(World world, Form form, double x, double y, double z, BlockPos pos, BlockState state)
    {
        if (!BBSSettings.mobStepSounds.get() || !(form instanceof MobForm mobForm))
        {
            return null;
        }

        this.ensureMob(world, mobForm);

        if (this.mob == null)
        {
            return null;
        }

        this.mob.setPosition(x, y, z);

        return ((IStepSoundSource) this.mob).bbs$captureStep(pos, state);
    }

    private void ensureMob(World world, MobForm form)
    {
        String id = form.mobID.get();
        String nbt = form.mobNBT.get();

        if (this.world == world && this.id.equals(id) && this.nbt.equals(nbt))
        {
            return;
        }

        this.world = world;
        this.id = id;
        this.nbt = nbt;
        this.mob = createMob(world, id, nbt);
    }

    /** Players have no entity to make here, their steps are the ones of the block anyway. */
    private static Entity createMob(World world, String id, String nbt)
    {
        Identifier identifier = Identifier.tryParse(id);

        if (identifier == null || !Registries.ENTITY_TYPE.containsId(identifier))
        {
            return null;
        }

        Entity entity = Registries.ENTITY_TYPE.get(identifier).create(world, SpawnReason.LOAD);

        if (entity != null)
        {
            NbtCompound compound = new NbtCompound();

            try
            {
                compound = StringNbtReader.readCompound(nbt);
            }
            catch (Exception e)
            {}

            compound.putString("id", id);
            ActionEntityData.restore(entity, compound);
        }

        return entity;
    }
}
