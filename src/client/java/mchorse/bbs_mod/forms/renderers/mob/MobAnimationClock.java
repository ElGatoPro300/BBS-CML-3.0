package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.polarbear.PolarBear;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.warden.Warden;

/**
 * The clock of the animations of a mob form while it is drawn. The game animates a mob by its age plus the partial
 * tick, which cannot run at another speed: here the replay hands over the progress to use. Render thread only.
 */
public final class MobAnimationClock
{
    private static Entity drawn;
    private static float progress;

    private MobAnimationClock()
    {}

    /**
     * @param lag how many ticks behind its replay the mob is drawn, as the bones a Step holds
     * @return the progress the animations of the draw run on, or {@code NaN} when it is the one of the game
     */
    public static float of(IEntity target, int lag, float delta)
    {
        if (!(target instanceof StubEntity))
        {
            return Float.NaN;
        }

        float clock = target.getAnimationAge(delta);

        return clock == target.getAge() + delta ? Float.NaN : clock + lag;
    }

    /** @return what puts the mob back after its draw, or {@code null} when the draw runs on the clock of the game */
    public static Runnable enter(LivingEntity mob, IEntity target, int lag, float delta)
    {
        float clock = of(target, lag, delta);

        if (Float.isNaN(clock))
        {
            return null;
        }

        Entity before = drawn;
        float beforeProgress = progress;
        int age = mob.tickCount;

        drawn = mob;
        progress = clock;

        /* These read the age beside the progress and take the partial tick from their difference */
        if (readsAge(mob))
        {
            mob.tickCount = Mth.floor(clock);
        }

        return () ->
        {
            drawn = before;
            progress = beforeProgress;
            mob.tickCount = age;
        };
    }

    /** @return the progress the game animates the entity with, or the one of its replay while it is drawn as a form */
    public static float apply(Entity entity, float original)
    {
        return entity == drawn ? progress : original;
    }

    private static boolean readsAge(LivingEntity mob)
    {
        return mob instanceof Allay || mob instanceof Camel || mob instanceof Guardian || mob instanceof PolarBear
            || mob instanceof Rabbit || mob instanceof Shulker || mob instanceof Warden || mob instanceof Witch;
    }
}
