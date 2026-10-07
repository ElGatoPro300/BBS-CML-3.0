package mchorse.bbs_mod.camera.clips.hud;

import mchorse.bbs_mod.data.types.MapType;

import java.util.Random;
import java.util.function.IntFunction;

/** Random-access HUD motion, evaluated in timeline ticks rather than wall-clock time. */
public record HotbarMotion(boolean enabled, float tick, double previousHealth, int healthAge, int blinkDuration)
{
    public static HotbarMotion sample(float tick, boolean enabled, IntFunction<MapType> history)
    {
        double current = Math.ceil(history.apply(0).getDouble("health"));
        double previous = current;
        int age = 20;
        int duration = 0;
        if (enabled)
        {
            for (int offset = 1; offset <= 20; offset++)
            {
                double value = Math.ceil(history.apply(offset).getDouble("health"));
                if (value != current)
                {
                    previous = value;
                    age = offset - 1;
                    duration = value > current ? 20 : 10;
                    break;
                }
            }
        }
        return new HotbarMotion(enabled, tick, previous, age, duration);
    }

    public boolean blinking()
    {
        return this.enabled && this.healthAge < this.blinkDuration
            && (this.blinkDuration - this.healthAge) / 3 % 2 == 1;
    }

    public int heartOffset(int index, double health, double absorption)
    {
        return this.enabled && health + absorption <= 4D ? this.random(index, 2) : 0;
    }

    public int hungerOffset(int index, double food, double saturation)
    {
        return this.enabled && saturation <= 0D && Math.floorMod((int) this.tick, (int) food * 3 + 1) == 0
            ? this.random(index + 40, 3) - 1 : 0;
    }

    public float itemPulse(double remaining)
    {
        return this.enabled ? Math.max(0F, (float) remaining - (this.tick - (float) Math.floor(this.tick))) : 0F;
    }

    private int random(int index, int bound)
    {
        Random random = new Random((long) Math.floor(this.tick) * 312871L);
        for (int i = 0; i < index; i++)
        {
            random.nextInt(bound);
        }
        return random.nextInt(bound);
    }
}
