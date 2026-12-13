import mchorse.bbs_mod.film.capture.MobSoundFilter;

/** Checks that the mob sounds keep everything but the footsteps. */
public final class MobSoundFilterCheck
{
    private static int failures;

    public static void main(String[] args)
    {
        String[] kept = {
            "entity.cow.ambient", "minecraft:entity.cow.hurt", "entity.zombie.death", "entity.creeper.primed",
            "entity.skeleton.shoot", "entity.horse.gallop", "entity.generic.explode", "entity.stepper.ambient", "block.stone.break"
        };
        String[] dropped = {
            "entity.zombie.step", "minecraft:block.grass.step", "entity.horse.step_wood", "entity.camel.step_sand",
            "entity.pig.step", "block.moss_carpet.step", "modid:entity.thing.step"
        };

        for (String id : kept)
        {
            expect(id + " is recorded", MobSoundFilter.shouldRecord(id));
        }

        for (String id : dropped)
        {
            expect(id + " is a footstep", !MobSoundFilter.shouldRecord(id));
        }

        expect("empty is ignored", !MobSoundFilter.shouldRecord(""));
        expect("null is ignored", !MobSoundFilter.shouldRecord(null));

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("MobSoundFilterCheck passed");
    }

    private static void expect(String name, boolean condition)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAILED: " + name);
        }
    }
}
