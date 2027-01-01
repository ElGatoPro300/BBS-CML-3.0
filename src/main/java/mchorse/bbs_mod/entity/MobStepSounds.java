package mchorse.bbs_mod.entity;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.platform.GameRegistries;
import mchorse.bbs_mod.platform.Spawning;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import com.mojang.brigadier.StringReader;

import java.util.List;

/**
 * Plays the footsteps of the mob a mob form wears. A mob that is never spawned is kept to be asked
 * for them, so whatever the mob does in its own step method applies.
 */
public final class MobStepSounds
{
    private Entity mob;
    private Level world;
    private String id = "";
    private String nbt = "";

    /**
     * Play one step at the given place, on the logical side of the world.
     *
     * @return false when the form has no mob to ask, so the caller plays the step of the block
     */
    public boolean play(Level world, Form form, double x, double y, double z, BlockPos pos, BlockState state)
    {
        List<IStepSoundSource.Step> steps = this.capture(world, form, x, y, z, pos, state);

        if (steps == null)
        {
            return false;
        }

        for (IStepSoundSource.Step step : steps)
        {
            if (world.isClientSide)
            {
                world.playLocalSound(x, y, z, step.sound(), this.mob.getSoundSource(), step.volume(), step.pitch(), false);
            }
            else
            {
                world.playSound(null, x, y, z, step.sound(), this.mob.getSoundSource(), step.volume(), step.pitch());
            }
        }

        return true;
    }

    /**
     * The sounds of one step at the given place, for a caller that plays them its own way.
     *
     * @return null when the form has no mob to ask, or the setting asks for the steps of the block
     */
    public List<IStepSoundSource.Step> capture(Level world, Form form, double x, double y, double z, BlockPos pos, BlockState state)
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

        this.mob.setPos(x, y, z);

        return ((IStepSoundSource) this.mob).bbs$captureStep(pos, state);
    }

    private void ensureMob(Level world, MobForm form)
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
    private static Entity createMob(Level world, String id, String nbt)
    {
        ResourceLocation identifier = ResourceLocation.tryParse(id);

        if (identifier == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(identifier))
        {
            return null;
        }

        Entity entity = Spawning.create(GameRegistries.value(BuiltInRegistries.ENTITY_TYPE, identifier), world);

        if (entity != null)
        {
            CompoundTag compound = new CompoundTag();

            try
            {
                compound = (new TagParser(new StringReader(nbt))).readStruct();
            }
            catch (Exception e)
            {}

            compound.putString("id", id);
            entity.load(compound);
        }

        return entity;
    }
}
