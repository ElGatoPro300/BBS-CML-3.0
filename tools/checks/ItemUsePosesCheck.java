import mchorse.bbs_mod.cubic.animation.ItemUsePoses;

/** Checks the arm angles of the item-use poses against the vanilla values they were derived from. */
public class ItemUsePosesCheck
{
    private static int failures;

    private static final class Arm implements ItemUsePoses.ArmRotations
    {
        float x;
        float y;
        float z;
        boolean locked;

        @Override
        public void set(float xDeg, float yDeg, float zDeg)
        {
            this.x = xDeg;
            this.y = yDeg;
            this.z += zDeg;
        }

        @Override
        public void lock(float xDeg, float yDeg, float zDeg)
        {
            this.x = xDeg;
            this.y = yDeg;
            this.z = zDeg;
            this.locked = true;
        }
    }

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static boolean near(float a, float b)
    {
        return Math.abs(a - b) < 0.01F;
    }

    public static void main(String[] args)
    {
        Arm left = new Arm();
        Arm right = new Arm();

        ItemUsePoses.apply(ItemUsePoses.Kind.SPEAR, left, right, true, 0F, 0F, 0F, 0F, 0F, false);
        check(near(right.x, 180F) && left.x == 0F, "spear raises only the active arm");

        left = new Arm();
        right = new Arm();
        ItemUsePoses.apply(ItemUsePoses.Kind.SPYGLASS, left, right, false, 0F, 10F, 0F, 0F, 0F, true);
        check(left.locked && !right.locked, "spyglass locks only the active arm");
        check(near(left.x, 125F) && near(left.y, -25F) && near(left.z, 0F), "spyglass angles, left hand, sneaking, yaw 10");

        left = new Arm();
        right = new Arm();
        ItemUsePoses.apply(ItemUsePoses.Kind.SPYGLASS, left, right, true, -90F, 0F, 0F, 0F, 0F, false);
        check(near(right.x, 137.5F), "spyglass pitch clamps at the lower limit");

        left = new Arm();
        right = new Arm();
        ItemUsePoses.apply(ItemUsePoses.Kind.CROSSBOW_HOLD, left, right, true, 0F, 0F, 0F, 0F, 0F, false);
        check(near(right.x, 84.27F) && near(right.y, 17.189F) && near(left.x, 85.944F) && near(left.y, -34.377F), "crossbow hold, right hand");

        left = new Arm();
        right = new Arm();
        ItemUsePoses.apply(ItemUsePoses.Kind.CROSSBOW_CHARGE, left, right, true, 0F, 0F, 0F, 0F, 0F, false);
        check(near(right.x, 55.62F) && near(left.x, 55.62F) && near(left.y, -22.918F), "crossbow charge starts at pull 0");
        left = new Arm();
        right = new Arm();
        ItemUsePoses.apply(ItemUsePoses.Kind.CROSSBOW_CHARGE, left, right, true, 0F, 0F, 0F, 1F, 0F, false);
        check(near(left.x, 90F) && near(left.y, -48.701F), "crossbow charge ends at pull 1");

        left = new Arm();
        right = new Arm();
        ItemUsePoses.apply(ItemUsePoses.Kind.HORN, left, right, true, 200F, 0F, 0F, 0F, 0F, false);
        check(near(right.x, 85F - 68.75F) && near(right.y, 30F), "horn clamps the pitch");

        left = new Arm();
        right = new Arm();
        right.z = 5F;
        ItemUsePoses.apply(ItemUsePoses.Kind.CONSUME, left, right, true, 0F, 0F, 0F, 0F, 0F, false);
        check(near(right.x, 72F) && near(right.y, 22F) && near(right.z, 45F), "consume adds to the idle roll");

        left = new Arm();
        right = new Arm();
        ItemUsePoses.apply(ItemUsePoses.Kind.BOW, left, right, true, 0F, 0F, 0F, 0F, 0F, false);
        check(near(right.x, 90F) && near(right.y, 5.73F + 0F) && near(left.y, -5.73F - 22.918F), "bow, right hand draws with the left");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("ItemUsePosesCheck OK");
    }
}
