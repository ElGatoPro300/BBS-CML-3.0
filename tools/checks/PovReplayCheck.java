import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.clips.hud.HotbarProperty;
import mchorse.bbs_mod.camera.clips.misc.PovCameraClientClip;
import mchorse.bbs_mod.camera.clips.misc.PovCameraClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.ReplayPov;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Runs after BBS startup so the real Value factories and replay constructor are exercised. */
public final class PovReplayCheck implements BBSAddonMod
{
    private boolean checked;

    private static void result(String value)
    {
        try
        {
            Files.writeString(Path.of(System.getenv("BBS_POV_CHECK_RESULT")), value);
        }
        catch (IOException error)
        {
            throw new IllegalStateException("Cannot write POV check result", error);
        }
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new IllegalStateException(message);
        }
    }

    private static HotbarProperty<?> health(ReplayPov pov)
    {
        return pov.hud.content.properties().stream()
            .filter(property -> property.getId().equals("health"))
            .findFirst().orElseThrow();
    }

    private static void verify()
    {
        Replay source = new Replay("source");
        ReplayPov pov = source.pov;

        require(!pov.enabled.get(), "New replays must not enable experimental POV");
        require(!pov.hasData(), "An empty replay must not add POV tracks to the normal timeline");
        require(pov.hand.rightSwingProgress.isEmpty(), "Constructing a replay must not bake hand keys");
        require(health(pov).track.isEmpty(), "Constructing a replay must not bake HUD keys");
        require(pov.hud.inventory.size() == 27, "Inventory must own 27 independent channels");

        pov.enabled.set(true);
        pov.hardcoreLook.set(true);
        pov.hand.disabledTracks.get().add("pose");
        pov.hand.rightSwingProgress.insert(2.5F, 0.25F);
        require(pov.hasData(), "Authored POV data must remain discoverable independently of capture settings");
        pov.hand.rightSwingProgress.insert(6.5F, 0.75F);
        pov.hand.activeItem.insert(3F, "opaque-item-snapshot");
        pov.hud.inventory.get(26).insert(4F, "opaque-inventory-snapshot");
        pov.hud.crosshair.insert(0F, false);
        health(pov).seed();
        KeyframeChannel<?> limb = pov.hand.poseTracks.registerChannel("test_limb", KeyframeFactories.FLOAT);
        ((KeyframeChannel<Float>) limb).insert(7F, 1F);
        source.keyframes.x.insert(1F, 12D);

        BaseType saved = source.toData();
        Replay loaded = new Replay("loaded");

        loaded.fromData(saved);
        require(loaded.pov.hand.activeItem.getFactory() == KeyframeFactories.ITEM_SNAPSHOT,
            "Encoded items must retain their native item-picker type after save/load");
        require(loaded.pov.enabled.get() && loaded.pov.hardcoreLook.get(), "Camera defaults must round trip");
        require(loaded.pov.hand.activeItem.interpolate(3F).equals("opaque-item-snapshot"), "Item snapshots must round trip");
        require(loaded.pov.hud.inventory.get(26).interpolate(4F).equals("opaque-inventory-snapshot"), "Inventory must round trip");
        require(!loaded.pov.hud.crosshair.interpolate(0F, true), "Crosshair keys must round trip");
        require(loaded.pov.hand.poseTracks.get("test_limb") instanceof KeyframeChannel<?>, "Dynamic limb tracks must round trip");
        require(Math.abs(loaded.pov.hand.rightSwingProgress.interpolate(4.5F) - 0.5F) < 0.0001F, "Fractional sampling must survive save/load");

        Replay copy = new Replay("copy");

        copy.copy((BaseValue) source);
        copy.shift(-1.25F);
        require(copy.pov.hand.rightSwingProgress.get(0).getTick() == 1.25F, "Hand keys must shift exactly once");
        require(copy.pov.hud.inventory.get(26).get(0).getTick() == 2.75F, "Nested inventory keys must shift exactly once");
        require(health(copy.pov).track.get(0).getTick() == -1.25F, "Nested native HUD keys must shift exactly once");
        require(copy.pov.hud.crosshair.get(0).getTick() == -1.25F, "Negative shifted keys must not be clamped");
        require(((KeyframeChannel<?>) copy.pov.hand.poseTracks.get("test_limb")).get(0).getTick() == 5.75F, "Dynamic keys must shift exactly once");
        require(copy.keyframes.x.get(0).getTick() == -0.25F, "Existing replay shift must remain intact");
        require(source.pov.hand.rightSwingProgress.get(0).getTick() == 2.5F, "Copy shifts must not mutate source keys");
        copy.pov.hand.disabledTracks.get().clear();
        require(source.pov.hand.disabledTracks.get().contains("pose"), "Copies must not alias recording exclusions");

        ReplayPov directCopy = new ReplayPov("pov");

        directCopy.copy(pov);
        require(directCopy.hand.poseTracks.get("test_limb") instanceof KeyframeChannel<?>, "Group copy must reconstruct dynamic channels");
        directCopy.shift(10F);
        require(pov.hand.rightSwingProgress.get(0).getTick() == 2.5F, "Group copy must own its keyframes");

        MapType legacyData = new MapType();

        legacyData.putString("label", "Legacy replay");
        Replay legacy = new Replay("legacy");

        legacy.fromData(legacyData);
        require(legacy.label.get().equals("Legacy replay"), "Old replay fields must load");
        require(!legacy.pov.enabled.get() && legacy.pov.hand.visible.isEmpty(), "Old replays must retain inactive empty POV defaults");
        System.out.println("PASS: native POV replay persistence, copy, shift and legacy loading");
    }

    private static void verifyCamera()
    {
        Film film = new Film();
        Replay first = film.replays.addReplay();
        Replay second = film.replays.addReplay();
        PovCameraClip low = new PovCameraClientClip();
        PovCameraClip high = new PovCameraClientClip();
        low.selector.set(0);
        low.duration.set(20);
        high.selector.set(1);
        high.layer.set(2);
        high.tick.set(5);
        high.duration.set(10);
        film.camera.addClip(low);
        film.camera.addClip(high);
        require(PovCameraClip.active(film.camera, 4.9F) == low, "POV must respect fractional boundaries");
        require(PovCameraClip.active(film.camera, 5F) == high, "Highest enabled layer must own POV");
        high.enabled.set(false);
        require(PovCameraClip.active(film.camera, 5F) == low, "Disabled POV must not shadow active clips");
        high.enabled.set(true);
        CameraClipContext camera = new CameraClipContext();
        camera.clips = film.camera;
        camera.entities.put(1, new StubEntity());
        Position position = new Position(10F, 20F, 30F, 0F, 0F);
        second.enabled.set(false);
        camera.setup(5, 0F);
        camera.apply(high, position);
        require(position.point.x == 10D && position.point.y == 20D && position.point.z == 30D,
            "A disabled replay must not move the camera even if its cached entity still exists");
        second.enabled.set(true);
        film.replays.move(0, 1);
        require(low.selector.get() == 1 && high.selector.get() == 0, "Reordering must preserve native POV sources");
        film.replays.remove(second);
        require(high.selector.get() == -1 && low.selector.get() == 0, "Deleting a source must detach only its POV clips");
        Film loaded = new Film();
        loaded.fromData(film.toData());
        require(loaded.camera.get(0) instanceof PovCameraClientClip, "Camera registry must preserve the client adapter on load");
        System.out.println("PASS: POV camera overlap, reorder, delete and save/load");
    }

    private static void verifyTake()
    {
        KeyframeChannel<Float> captured = new KeyframeChannel<>("capture", KeyframeFactories.FLOAT);
        KeyframeChannel<Float> authored = new KeyframeChannel<>("authored", KeyframeFactories.FLOAT);
        for (int tick = 10; tick <= 20; tick++)
        {
            PovRecording.write(captured, tick, 0.5F);
        }
        require(captured.getKeyframes().size() == 2, "A constant recording run must retain only its endpoints");
        authored.insert(0F, 1F);
        authored.insert(15F, 0F);
        authored.insert(30F, 1F);
        PovRecording.mergeChannel(authored, captured, 10F, 20F);
        require(authored.getKeyframes().size() == 4 && authored.get(0).getTick() == 0F && authored.get(3).getTick() == 30F,
            "A take must preserve authored keys outside its capture interval");
        require(authored.interpolate(15F) == 0.5F, "Captured plateaus must remain flat");
        PovRecording.mergeChannel(authored, captured, 10F, 20F);
        require(authored.getKeyframes().size() == 4, "Applying the same take twice must not duplicate keys");
        Replay source = new Replay("source");
        ReplayPov emptyTake = new ReplayPov("pov");
        source.pov.hand.pose.insert(7F, new Pose());
        PovRecording.merge(source.pov, emptyTake, 0F, 20F);
        require(!source.pov.hand.pose.isEmpty(), "Uncaptured authored pose channels must survive a take");
        System.out.println("PASS: POV recording reduction and bounded take merge");
    }

    private static void verifyLanguages()
    {
        String[] locales = {"ar_ar", "az_az", "de_de", "en_us", "es_es", "fa_ir", "fr_fr", "he_il", "hu_hu", "id_id", "ko_kr",
            "pl_pl", "pt_br", "pt_pt", "ru_ru", "th_th", "tr_tr", "uk_ua", "ur_pk", "vi_vn", "zh_cn", "zh_tw"};
        String original = BBSSettings.language.get();

        try
        {
            for (String locale : locales)
            {
                BBSModClient.reloadLanguage(locale);
                for (String key : new String[] {"record", "head_look", "right_swing", "left_swing", "main_equip", "off_equip"})
                {
                    String value = UIKeys.POV.get(key).get();
                    require(!value.isBlank() && !value.startsWith("bbs.ui.pov.") && !value.contains("\uFFFD"),
                        "Missing or invalid POV label in " + locale + ": " + key);
                }
            }
        }
        finally
        {
            BBSModClient.reloadLanguage(original);
        }
        System.out.println("PASS: POV labels switch in all 22 languages");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            /* Wait for asynchronous startup resource loading before shutting the client down. */
            if (this.checked || client.getOverlay() != null)
            {
                return;
            }

            this.checked = true;

            try
            {
                verify();
                verifyCamera();
                verifyTake();
                verifyLanguages();
                result("PASS");
            }
            catch (Throwable error)
            {
                System.err.println("FAIL: native POV replay regression");
                error.printStackTrace();
                result("FAIL");
            }
            finally
            {
                MinecraftClient.getInstance().scheduleStop();
            }
        });
    }
}
