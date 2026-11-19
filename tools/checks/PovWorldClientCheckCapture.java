import mchorse.bbs_mod.film.pov.PovCapture;
import mchorse.bbs_mod.film.replays.Replay;

import net.minecraft.client.MinecraftClient;

/** Family capture switches are independent of the presentation switch and preserve authored tracks. */
public final class PovWorldClientCheckCapture
{
    public static void verify()
    {
        MinecraftClient client = MinecraftClient.getInstance();
        Replay replay = new Replay("capture-families");
        replay.pov.enabled.set(true);
        replay.pov.cameraShake.set(false);
        replay.pov.camera.hurtTime.insert(0F, 7);
        replay.pov.setAllCapture(false);
        PovCapture disabled = new PovCapture(replay);
        disabled.capture(0);
        disabled.merge(replay);
        PovWorldClientCheck.require(disabled.data.camera.hurtTime.isEmpty() && disabled.data.camera.deathTime.isEmpty()
            && disabled.data.actions.get().isEmpty() && disabled.data.overlays.effects.getList().isEmpty()
            && disabled.data.overlays.bosses.getList().isEmpty() && replay.pov.camera.hurtTime.interpolate(0F) == 7,
            "Disabled capture families recorded data or replaced authored camera tracks");
        replay.pov.setAllCapture(true);
        PovCapture enabled = new PovCapture(replay);
        enabled.capture(1);
        PovWorldClientCheck.require(enabled.data.camera.hurtTime.interpolate(1F) == client.player.hurtTime && !replay.pov.cameraShake.get(),
            "Camera capture was coupled to its playback switch");
        replay.pov.recordCameraShake.set(false);
        PovCapture selective = new PovCapture(replay);
        selective.capture(2);
        PovWorldClientCheck.require(selective.data.camera.hurtTime.isEmpty() && !selective.data.hand.rightSwingProgress.isEmpty(),
            "Damage-shake recording switch also disabled unrelated hand capture");
        System.out.println("PASS: live bulk/individual POV capture families, damage-shake capture/playback independence and authored track preservation");
    }
}
