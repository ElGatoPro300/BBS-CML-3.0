import mchorse.bbs_mod.film.capture.CaptureSession;
import mchorse.bbs_mod.film.capture.CaptureSessions;
import mchorse.bbs_mod.film.capture.ConversionTracker;
import mchorse.bbs_mod.film.capture.DeathTimeline;
import mchorse.bbs_mod.film.capture.DeathTimeline.Action;
import mchorse.bbs_mod.film.capture.DeathTimeline.Observation;
import mchorse.bbs_mod.film.capture.DeathTimeline.Phase;
import mchorse.bbs_mod.film.capture.DeathTimeline.Step;
import mchorse.bbs_mod.film.capture.RailAngles;
import mchorse.bbs_mod.film.capture.RollingSoundPlan;
import mchorse.bbs_mod.film.capture.VolumeKeys;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Checks the sessions, the death timeline and the conversion tracker of the mob capture. */
public final class CaptureDomainCheck
{
    private static int failures;

    public static void main(String[] args)
    {
        sessions();
        aliveAndDeath();
        deathFromMissingEntity();
        mobsThatVanish();
        playerRespawn();
        conversions();
        railAngles();
        rollingSound();

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("CaptureDomainCheck passed");
    }

    private static void sessions()
    {
        CaptureSessions sessions = new CaptureSessions();
        CaptureSession first = new CaptureSession(10, 0, true);
        CaptureSession second = new CaptureSession(11, 1, true, UUID.randomUUID(), true, false, false);

        sessions.add(first);
        sessions.add(second);

        expect("captured after add", sessions.isCaptured(10) && sessions.replayIndexFor(11) == 1);
        expect("unknown entity has no replay", sessions.replayIndexFor(99) == -1 && sessions.find(99) == null);

        sessions.rebind(second, 42);

        expect("rebind moves the lookup", !sessions.isCaptured(11) && sessions.replayIndexFor(42) == 1 && sessions.find(42) == second);

        sessions.forget(42);

        expect("forget keeps the session", sessions.list().size() == 2 && !sessions.isCaptured(42));

        sessions.remove(first);

        expect("remove drops session and lookup", sessions.list().size() == 1 && !sessions.isCaptured(10));

        sessions.clear();

        expect("clear empties everything", sessions.isEmpty() && sessions.capturedIds().isEmpty());
    }

    private static void aliveAndDeath()
    {
        DeathTimeline timeline = new DeathTimeline(true, false);

        expect("alive records", timeline.step(Observation.of(true, true, 0)).action() == Action.RECORD);

        Step begin = timeline.step(Observation.of(true, false, 1));

        expect("first death frame begins the death", begin.action() == Action.DEATH_FRAME && begin.beginsDeath() && begin.deathTime() == 1 && !begin.finishesDeath());
        expect("phase is dying", timeline.phase() == Phase.DYING && timeline.isDeathHandled());

        Step last = null;
        int frames = 1;

        while (last == null || !last.finishesDeath())
        {
            last = timeline.step(Observation.of(true, false, frames + 1));
            frames++;

            expect("later frames do not begin", !last.beginsDeath());

            if (frames > 40)
            {
                expect("death ends", false);
                break;
            }
        }

        expect("death ends at 20 ticks", frames == DeathTimeline.DEATH_TICKS && last.deathTime() == DeathTimeline.DEATH_TICKS);

        timeline.finishDeath();

        expect("a mob is done after its death", timeline.phase() == Phase.DONE && timeline.step(Observation.missing()).action() == Action.NONE);
    }

    private static void deathFromMissingEntity()
    {
        DeathTimeline timeline = new DeathTimeline(true, false);

        timeline.step(Observation.of(true, true, 0));
        timeline.step(Observation.of(true, false, 3));

        Step stub = timeline.step(Observation.missing());

        expect("a dying entity that vanishes keeps the death going", stub.action() == Action.DEATH_FRAME && stub.deathTime() == 4 && !stub.beginsDeath());

        DeathTimeline late = new DeathTimeline(true, false);

        late.step(Observation.of(true, true, 0));
        late.step(Observation.of(true, true, 19));

        Step end = late.step(Observation.of(true, true, 20));

        expect("the death time of the entity drives the frame", end.deathTime() == 20 && end.finishesDeath());
    }

    private static void mobsThatVanish()
    {
        expect("a thing that is not living is removed hidden",
            new DeathTimeline(false, false).step(Observation.missing()).action() == Action.REMOVE_HIDDEN);
        expect("a thing that is not living is recorded while it is there",
            new DeathTimeline(false, false).step(Observation.of(false, false, 0)).action() == Action.RECORD);
        expect("a mob that vanishes alive is a silent removal",
            new DeathTimeline(true, false).step(Observation.missing()).action() == Action.SILENT_REMOVAL);
    }

    private static void playerRespawn()
    {
        DeathTimeline timeline = new DeathTimeline(true, true);

        expect("a player that vanishes alive waits", timeline.step(Observation.missing()).action() == Action.PLAYER_GONE && timeline.isWaitingForRespawn());
        expect("nothing is recorded while waiting", timeline.step(Observation.of(true, true, 0)).action() == Action.NONE);

        timeline.respawned();

        expect("respawn starts again", timeline.phase() == Phase.ALIVE && !timeline.isDeathHandled() && timeline.step(Observation.of(true, true, 0)).action() == Action.RECORD);

        DeathTimeline dying = new DeathTimeline(true, true);

        dying.step(Observation.of(true, false, DeathTimeline.DEATH_TICKS));
        dying.finishDeath();

        expect("a player that dies waits for the respawn", dying.isWaitingForRespawn());
    }

    private static void conversions()
    {
        ConversionTracker tracker = new ConversionTracker();
        List<String> captured = new ArrayList<>();
        boolean[] present = {false};
        int[] near = {-1};
        ConversionTracker.Resolver resolver = new ConversionTracker.Resolver()
        {
            @Override
            public boolean exists(int entityId)
            {
                return present[0] && entityId == 7;
            }

            @Override
            public int findNear(double x, double y, double z)
            {
                return near[0];
            }
        };
        ConversionTracker.Sink sink = (id, inherit) -> captured.add(id + ":" + inherit.group() + ":" + inherit.vanillaPlayback());
        ConversionTracker.Inherit inherit = new ConversionTracker.Inherit("zombies", true);

        tracker.expectSuccessor(7, inherit);
        tracker.tick(resolver, sink);

        expect("an announced successor that is not there yet is waited for", captured.isEmpty() && !tracker.isEmpty());

        present[0] = true;
        tracker.tick(resolver, sink);

        expect("the successor is captured with what the old one passes on", captured.equals(List.of("7:zombies:true")) && tracker.isEmpty());

        tracker.expectSuccessor(8, inherit);

        for (int i = 0; i < ConversionTracker.PENDING_TICKS; i++)
        {
            tracker.tick(resolver, sink);
        }

        expect("a successor that never shows up is dropped after the time", tracker.isEmpty());

        captured.clear();
        present[0] = false;
        tracker.searchAround(1D, 2D, 3D, new ConversionTracker.Inherit(null, false));
        tracker.tick(resolver, sink);

        expect("a search keeps going while nothing is found", captured.isEmpty() && !tracker.isEmpty());

        near[0] = 55;
        tracker.tick(resolver, sink);

        expect("a search captures the mob it finds, with no group", captured.equals(List.of("55::false")) && tracker.isEmpty());

        tracker.rememberRemoval(3, inherit);

        expect("a removal is remembered once", tracker.takeRemoval(3) == inherit && tracker.takeRemoval(3) == null);

        tracker.rememberRemoval(4, inherit);

        for (int i = 0; i < ConversionTracker.PENDING_TICKS; i++)
        {
            tracker.tick(resolver, sink);
        }

        expect("a removal is forgotten after the time", tracker.takeRemoval(4) == null);
        expect("only young mobs are successors", ConversionTracker.isFreshSuccessor(5) && !ConversionTracker.isFreshSuccessor(6));
    }

    private static void railAngles()
    {
        double[] cart = {10D, 64D, 10D};

        /* A straight rail along x: the cart faces along it, with no slope */
        float[] straight = RailAngles.of(cart, new double[] {10.3D, 64D, 10D}, new double[] {9.7D, 64D, 10D});

        expect("a rail along x gives a yaw of 180 degrees and no pitch", straight != null && Math.abs(Math.abs(straight[0]) - 180F) < 1E-3F && Math.abs(straight[1]) < 1E-3F);

        /* A rail along z, on a slope: the pitch follows the slope */
        float[] slope = RailAngles.of(cart, new double[] {10D, 64.3D, 10.3D}, new double[] {10D, 63.7D, 9.7D});

        expect("a rail along z gives a yaw of -90 degrees and a pitch from the slope", slope != null && Math.abs(slope[0] + 90F) < 1E-3F && slope[1] != 0F);

        /* A curve is a diagonal: the cart turns half way at once, with no wait for the entity */
        float[] curve = RailAngles.of(cart, new double[] {10.2D, 64D, 10.2D}, new double[] {9.8D, 64D, 9.8D});

        expect("a diagonal rail gives a yaw of 225 degrees (45 degrees from the side)", curve != null && Math.abs(Math.abs(curve[0]) - 135F) < 1E-3F);
        expect("an end of the rail that is not found gives the place of the cart", RailAngles.of(cart, null, new double[] {9.7D, 64D, 10D}) != null);
        expect("a cart that is not on a rail has no angles", RailAngles.of(null, cart, cart) == null);
        expect("two points that are the same have no direction", RailAngles.of(cart, cart, cart) == null);
        expect("a turn goes the short way round", Math.abs(RailAngles.unwrap(-179F, 179F) - 181F) < 1E-3F && Math.abs(RailAngles.unwrap(10F, 370F) - 370F) < 1E-3F);
    }

    private static void rollingSound()
    {
        expect("a cart under the speed of the game is silent", RollingSoundPlan.volumeAt(0.005D) == 0F);
        expect("the volume follows the speed up to half a block a tick", Math.abs(RollingSoundPlan.volumeAt(0.2D) - 0.14F) < 1E-5F && Math.abs(RollingSoundPlan.volumeAt(3D) - 0.35F) < 1E-5F);

        RollingSoundPlan plan = new RollingSoundPlan(40);

        expect("a still cart starts nothing", plan.step(0, 0D) < 0F);
        expect("a rolling cart starts the sound at once, at its volume", Math.abs(plan.step(5, 0.3D) - 0.21F) < 1E-5F);
        expect("and not again until the clip has ended, so the clips follow one another", plan.step(10, 0.3D) < 0F && plan.step(44, 0.3D) < 0F);
        float[] closed;

        expect("the clip that ends gives back the volume of each of its ticks", plan.step(45, 0.1D) > 0F && (closed = plan.takeClosed()) != null && closed.length == 40
            && Math.abs(closed[0] - 0.21F) < 1E-5F && Math.abs(closed[5] - 0.21F) < 1E-5F && Math.abs(closed[39] - 0.21F) < 1E-5F && closed[20] == 0F && plan.takeClosed() == null);
        expect("a cart that stops waits and starts when it rolls", plan.step(60, 0D) < 0F && plan.step(90, 0.1D) > 0F);

        RollingSoundPlan heard = new RollingSoundPlan(40);

        expect("a loop that is not heard starts nothing", heard.stepVolume(0, 0F) < 0F && heard.stepVolume(1, 0.001F) < 0F);
        expect("a loop that is heard starts a clip at its own volume", Math.abs(heard.stepVolume(22, 0.035F) - 0.035F) < 1E-6F);
        expect("a louder loop does not start a clip before the first ends", heard.stepVolume(26, 0.34F) < 0F && heard.samples().length == 5 && Math.abs(heard.samples()[4] - 0.34F) < 1E-6F);

        float[] ramp = new float[41];

        for (int i = 0; i < ramp.length; i++)
        {
            ramp[i] = 0.1F + i * 0.015F;
        }

        VolumeKeys.Curve line = VolumeKeys.fit(ramp, ramp.length);

        expect("a straight ramp of volume is two keys of its loudest", line != null && line.animated() && line.ticks().length == 2 && Math.abs(line.base() - 0.7F) < 1E-5F
            && line.ticks()[0] == 0 && line.ticks()[1] == 40 && Math.abs(line.factors()[1] - 1F) < 1E-5F);
        expect("a volume that stays gives one volume and no keys", !VolumeKeys.fit(new float[] {0.4F, 0.4F, 0.4F}, 3).animated() && VolumeKeys.fit(new float[] {0F, 0F}, 2) == null);
        expect("a bump is kept", VolumeKeys.fit(new float[] {0.2F, 0.2F, 1F, 0.2F, 0.2F}, 5).ticks().length >= 3);

        RollingSoundPlan shortSound = new RollingSoundPlan(1);

        expect("a sound shorter than the least is held to it", shortSound.period() == RollingSoundPlan.MIN_PERIOD && shortSound.step(0, 0.3D) > 0F && shortSound.step(3, 0.3D) < 0F);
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
