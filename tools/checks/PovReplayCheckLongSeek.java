import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.PovOverlayTracks;
import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.PovTrackSampling;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatClip;

/** Long source timelines must retain timer and clip-local math across nonsequential seeks and shifts. */
public final class PovReplayCheckLongSeek
{
    public static void verify()
    {
        Replay source = new Replay("long-take");
        for (int tick = 0; tick <= 80000; tick += 20)
        {
            source.pov.hand.bobPhase.insert(tick, tick / 20F);
            source.pov.hand.mainEquipProgress.insert(tick, tick % 400 / 400F);
        }
        PovOverlayTracks.Effect effect = source.pov.overlays.effects.getOrCreate("minecraft:speed");
        effect.visible.insert(79900F, true);
        effect.duration.insert(79900F, 200);
        source.pov.camera.hurtTime.insert(79998F, 10);
        PovChatClip chat = new PovChatClip();
        chat.tick.set(79900);
        chat.duration.set(200);
        chat.sourceOffset.set(30);
        chat.input.insert(30F, "/say start");
        chat.input.insert(130F, "/say end");
        source.pov.actions.addClip(chat);
        Replay loaded = new Replay("long-loaded");
        loaded.fromData(source.toData());
        for (int tick : new int[] {80000, 79900, 80099, 0, 79998, 79999, 80000})
        {
            require(Math.abs(loaded.pov.hand.bobPhase.interpolate(tick, -1F) - Math.min(tick, 80000) / 20F) < 0.001F,
                "Long hand timeline changed its value during reverse/random seeks at " + tick);
            PovOverlayTracks.Effect sampled = loaded.pov.overlays.effects.getList().getFirst();
            require(sampled.expired(tick) == (tick < 79900 || tick >= 80100), "Long effect timer anticipated a future key or expired early");
            float hurt = PovTrackSampling.timer(loaded.pov.camera.hurtTime, tick, true);
            require(hurt == (tick < 79998 ? 0F : Math.max(0F, 10F - tick + 79998F)), "Long damage timer drifted during seek");
        }
        loaded.shift(-79000F);
        PovChatClip moved = (PovChatClip) loaded.pov.actions.get().getFirst();
        require(moved.tick.get() == 900 && moved.sourceOffset.get() == 30 && moved.sourceTick(1000F) == 130F
            && moved.input.interpolate(130F).equals("/say end"), "Long replay shift moved visual clip content twice");
        require(loaded.pov.hand.bobPhase.interpolate(1000F) == 4000F, "Long replay shift lost native hand samples");
        Replay take = new Replay("long-overwrite");
        take.pov.hand.bobPhase.insert(1000F, 99F);
        PovRecording.merge(loaded.pov.hand, take.pov.hand, 1000F, 1000F);
        require(loaded.pov.hand.bobPhase.interpolate(1000F) == 99F
            && loaded.pov.hand.bobPhase.interpolate(980F) == 3999F, "Long take merge modified earlier timeline data");
        source.pov.hand.bobPhase.get(0).setValue(-1F);
        require(loaded.pov.hand.bobPhase.get(0).getValue() == 0F, "Long save/load retained mutable source keyframes");
        System.out.println("PASS: 80,000-tick native hand timeline, persisted random/reverse seeks, overlay/damage timers, source-local visual shift and bounded take merge");
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
