package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueLong;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;

public final class SoundActionClip extends ActionClip
{
    public final ValueString sound = new ValueString("sound", "minecraft:entity.arrow.shoot");
    public final ValueString category = new ValueString("category", "PLAYERS");
    public final ValuePoint position = new ValuePoint("position", new Point(0D, 0D, 0D));
    public final ValueFloat volume = new ValueFloat("volume", 1F, 0F, 16F);
    public final ValueFloat pitch = new ValueFloat("pitch", 1F, 0F, 4F);
    public final ValueLong seed = new ValueLong("seed", 0L);

    public SoundActionClip()
    {
        this.add(this.sound);
        this.add(this.category);
        this.add(this.position);
        this.add(this.volume);
        this.add(this.pitch);
        this.add(this.seed);
    }

    @Override
    public boolean canApplyOnSeek()
    {
        return false;
    }

    @Override
    public void shift(double dx, double dy, double dz)
    {
        Point point = this.position.get();
        this.position.set(new Point(point.x + dx, point.y + dy, point.z + dz));
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        Identifier id = Identifier.tryParse(this.sound.get());

        if (id == null)
        {
            return;
        }

        SoundSource category;

        try
        {
            category = SoundSource.valueOf(this.category.get());
        }
        catch (IllegalArgumentException exception)
        {
            return;
        }

        Point point = this.position.get();
        player.level().playSeededSound(null, point.x, point.y, point.z, Holder.direct(SoundEvent.createVariableRangeEvent(id)), category, this.volume.get(), this.pitch.get(), this.seed.get());
    }

    @Override
    protected Clip create()
    {
        return new SoundActionClip();
    }
}
