import mchorse.bbs_mod.modifiers.overlay.ReplayOrigin;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenStyle;

import org.joml.Vector3f;

/** Checks where a wave that starts from a replay is told to start, from the places of the replays; reading those from a film needs the game. */
public final class ReplayOriginCheck
{
    private static int failures;

    public static void main(String[] args)
    {
        double[] owner = {1D, 0D, 0D, 0D};
        double[] other = {1D, 0D, 10D, 0D};
        double[] third = {5D, 0D, 0D, 0D};

        check(near(ReplayOrigin.between(owner, owner, owner, 0F), 0F, 0F, 0F), "a replay at the same place gives no offset");
        check(near(ReplayOrigin.between(owner, other, other, 0F), 0F, 0F, 10F), "an offset from the place of the owner");
        /* Turned a quarter, what was ahead of the world is at a side of the replay */
        check(near(ReplayOrigin.between(new double[] {1D, 0D, 0D, 90D}, third, third, 0F), 0F, 0F, -4F), "turned by the body yaw of the owner");
        check(near(ReplayOrigin.between(owner, other, third, 0.5F), 2F, 0F, 5F), "between two keys it goes from one replay to the other");
        check(near(ReplayOrigin.between(owner, null, third, 0.5F), 4F, 0F, 0F), "a missing replay leaves the other alone");
        check(ReplayOrigin.between(owner, null, null, 0.5F) == null, "with neither there is no offset");
        check(ReplayOrigin.between(null, other, other, 0F) == null, "nor without the owner");

        TextureTweenStyle style = new TextureTweenStyle(TextureTweenMode.DISSIPATION, false, 1, false, 0, false, 0F, 0F, 0F, false, 0.5F, 0.5F, 0.5F, 0F, 0F, 1F, null, null);

        check(style.withOrigin(12F, -9F, 0.25F).originX() == 12F && style.withOrigin(12F, -9F, 0.25F).originY() == -9F, "an origin from a replay may be far beyond the numbers of a user");

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("ReplayOriginCheck ok");
    }

    private static boolean near(Vector3f offset, float x, float y, float z)
    {
        return offset != null && offset.distance(x, y, z) < 1.0E-3F;
    }

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }
}
