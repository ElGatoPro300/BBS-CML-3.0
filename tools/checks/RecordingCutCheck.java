import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.entity.ActorInvulnerabilityTrack;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;

import net.minecraft.client.Minecraft;

import java.util.Arrays;
import java.util.List;

/** Checks the keyframe handling of a re-recorded take: clearing, bridging the pose and sealing the position cut. */
public final class RecordingCutCheck implements BBSAddonMod
{
    private static int failures;

    public static void main(String[] args)
    {
        clearsEveryChannelFromTheTick();
        clearsOnlyTheRecordedGroups();
        bridgeFreezesRotationAndSkipsEmptyChannels();
        bridgeKeepsIdleZerosOut();
        bridgeKeepsNonZeroPoseFlags();
        sealPlantsAHoldBeforeTheFirstNewKey();
        sealIgnoresOtherGroupsAndTheStart();
        clearsTrackChannelsByTheirGroup();
        clearingTwiceChangesNothing();

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " recording cut check(s) failed");
        }

        System.out.println("Recording cut checks passed");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> client.execute(() ->
        {
            try
            {
                main(new String[0]);
            }
            catch (Throwable error)
            {
                System.err.println("FAIL: recording cut regression");
                error.printStackTrace();
            }
            finally
            {
                Minecraft.getInstance().stop();
            }
        }));
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            failures += 1;
            System.err.println("FAILED: " + message);
        }
    }

    private static void fill(KeyframeChannel<Double> channel, double... values)
    {
        for (int i = 0; i < values.length; i += 2)
        {
            channel.insert((float) values[i], values[i + 1]);
        }
    }

    private static ReplayKeyframes sample()
    {
        ReplayKeyframes keyframes = new ReplayKeyframes("sample");

        fill(keyframes.x, 0, 0, 10, 10, 20, 20);
        fill(keyframes.y, 0, 64, 20, 64);
        fill(keyframes.z, 0, 0, 20, 5);
        fill(keyframes.yaw, 0, 0, 10, 90, 20, 180);
        fill(keyframes.pitch, 0, 0, 20, 30);
        fill(keyframes.sneaking, 0, 0, 12, 1, 18, 0);
        fill(keyframes.stickLeftX, 0, 0, 15, 1);

        return keyframes;
    }

    private static void clearsEveryChannelFromTheTick()
    {
        ReplayKeyframes keyframes = sample();

        keyframes.clearFrom(10, null);

        require(keyframes.x.getKeyframes().size() == 1 && keyframes.x.getKeyframes().get(0).getTick() == 0F, "position keyframes from the tick are removed, the earlier one stays");
        require(keyframes.yaw.getKeyframes().size() == 1, "rotation keyframes from the tick are removed");
        require(keyframes.sneaking.getKeyframes().size() == 1, "pose flags from the tick are removed");
        require(keyframes.stickLeftX.getKeyframes().size() == 1, "stick keyframes from the tick are removed");
        require(keyframes.y.getKeyframes().size() == 1, "an untouched earlier keyframe is kept");
    }

    private static void clearsOnlyTheRecordedGroups()
    {
        ReplayKeyframes keyframes = sample();
        List<String> groups = Arrays.asList(ReplayKeyframes.GROUP_ROTATION);

        keyframes.clearFrom(10, groups);

        require(keyframes.x.getKeyframes().size() == 3, "a rotation take keeps the position keyframes");
        require(keyframes.stickLeftX.getKeyframes().size() == 2, "a rotation take keeps the stick keyframes");
        require(keyframes.yaw.getKeyframes().size() == 1, "a rotation take clears the rotation keyframes");
        require(keyframes.sneaking.getKeyframes().size() == 1, "pose flags are written by every take, so they are cleared");
    }

    private static void bridgeFreezesRotationAndSkipsEmptyChannels()
    {
        ReplayKeyframes keyframes = sample();

        keyframes.bridgeRecordingFrom(5, null);

        require(keyframes.yaw.getKeyframes().size() == 2, "the rotation is frozen at the start tick");
        require(Math.abs(keyframes.yaw.interpolate(5F) - 45D) < 1.0E-6D, "the frozen yaw is the one interpolated at that tick (45), got " + keyframes.yaw.interpolate(5F));
        require(keyframes.x.getKeyframes().size() == 1, "position is only cleared, not frozen: just the keyframe before the tick stays, got " + keyframes.x.getKeyframes().size());
        require(keyframes.headYaw.isEmpty(), "an empty channel is not seeded with a default");
        require(keyframes.pitch.getKeyframes().size() == 2, "pitch is frozen too");
    }

    private static void bridgeKeepsIdleZerosOut()
    {
        ReplayKeyframes keyframes = new ReplayKeyframes("idle");

        fill(keyframes.sneaking, 0, 0);
        keyframes.bridgeRecordingFrom(8, null);

        require(keyframes.sneaking.getKeyframes().size() == 1, "an idle zero that follows a zero is not planted again");
    }

    private static void bridgeKeepsNonZeroPoseFlags()
    {
        ReplayKeyframes keyframes = new ReplayKeyframes("sneak");

        fill(keyframes.sneaking, 0, 0, 5, 1);
        keyframes.bridgeRecordingFrom(8, null);

        require(keyframes.sneaking.getKeyframes().size() == 3, "a sneaking flag that is on at the start tick is frozen there");
        require(keyframes.sneaking.interpolate(8F) == 1D, "and its value is on");
    }

    private static void sealPlantsAHoldBeforeTheFirstNewKey()
    {
        ReplayKeyframes keyframes = sample();
        BaseType before = keyframes.toData();

        keyframes.clearFrom(10, null);
        keyframes.x.insert(12F, 100D);

        keyframes.sealPositionRecordingCut(10, before, null);

        require(keyframes.x.getKeyframes().stream().anyMatch(frame -> frame.getTick() == 11F), "a hold is planted one tick before the first new keyframe");
        require(Math.abs(keyframes.x.interpolate(11F) - 11D) < 1.0E-6D, "the hold has the value the old timeline had there (11), got " + keyframes.x.interpolate(11F));
    }

    @SuppressWarnings("unchecked")
    private static void clearsTrackChannelsByTheirGroup()
    {
        String id = ActorInvulnerabilityTrack.TRACK;
        ReplayKeyframes keyframes = sample();
        KeyframeChannel<Double> track = (KeyframeChannel<Double>) keyframes.get(id);

        fill(track, 0, 0, 12, 1);
        keyframes.clearFrom(10, Arrays.asList(ReplayKeyframes.GROUP_ROTATION));

        require(track.getKeyframes().size() == 2, "a rotation take keeps the keyframes of an actions track");

        keyframes.clearFrom(10, Arrays.asList(ReplayKeyframes.GROUP_ACTIONS));

        require(track.getKeyframes().size() == 1, "an actions take clears the keyframes of an actions track");
    }

    private static void clearingTwiceChangesNothing()
    {
        ReplayKeyframes keyframes = sample();

        keyframes.clearFrom(10, null);

        BaseType once = keyframes.toData();

        keyframes.clearFrom(10, null);

        require(once.equals(keyframes.toData()), "clearing the same tick twice leaves the same keyframes");
    }

    private static void sealIgnoresOtherGroupsAndTheStart()
    {
        ReplayKeyframes keyframes = sample();
        BaseType before = keyframes.toData();

        keyframes.clearFrom(10, null);
        keyframes.x.insert(12F, 100D);

        int size = keyframes.x.getKeyframes().size();

        keyframes.sealPositionRecordingCut(10, before, Arrays.asList(ReplayKeyframes.GROUP_ROTATION));
        keyframes.sealPositionRecordingCut(0, before, null);

        require(keyframes.x.getKeyframes().size() == size, "no hold without the position group or from the first tick");
    }
}
