import mchorse.bbs_mod.film.replays.MountLink;
import mchorse.bbs_mod.film.replays.MountResolver;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Checks who rides whom: the link of a channel, the mount of a rider and the riding flag. */
public final class MountResolverCheck
{
    private static int failures;

    public static void main(String[] args)
    {
        KeyframeChannel<MountLink> channel = new KeyframeChannel<>("bbs:ridden", KeyframeFactories.MOUNT_LINK);

        expect("an empty channel is off", !MountResolver.linkAt(channel, 5F).active);

        channel.insert(10F, new MountLink(true, 2));

        expect("before the first keyframe it is off", !MountResolver.linkAt(channel, 9F).active);
        expect("a single keyframe holds from its tick", MountResolver.linkAt(channel, 10F).active && MountResolver.linkAt(channel, 500F).replay == 2);

        channel.insert(20F, new MountLink(false, MountLink.NO_REPLAY));

        expect("it is on between the keyframes", MountResolver.linkAt(channel, 14F).active);
        expect("it is off after a link that ends", !MountResolver.linkAt(channel, 20F).active);

        MountLink[] links = {new MountLink(), new MountLink(true, 3), new MountLink(true, 1)};

        expect("the mount is the replay that links to the rider", MountResolver.mountOf(3, (i) -> links[i], 3) == 1);
        expect("another rider has its own mount", MountResolver.mountOf(3, (i) -> links[i], 1) == 2);
        expect("no link, no mount", MountResolver.mountOf(3, (i) -> links[i], 0) == -1);

        expect("a rider with the flag off does not ride", !MountResolver.riding(false, 1).active);
        expect("a rider with a mount rides it", MountResolver.riding(true, 4).replay == 4);
        expect("a rider with no mount sits alone", MountResolver.riding(true, -1).active && MountResolver.riding(true, -1).replay == MountLink.NO_REPLAY);

        channel.removeFrom(0F, (link) -> link.active && link.replay == 2);

        expect("only the links to the rider are removed", channel.getKeyframes().size() == 1);

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("MountResolverCheck passed");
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
