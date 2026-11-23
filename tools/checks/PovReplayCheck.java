import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.clips.hud.HotbarClip;
import mchorse.bbs_mod.camera.clips.hud.HotbarMotion;
import mchorse.bbs_mod.camera.clips.hud.HotbarProperty;
import mchorse.bbs_mod.camera.clips.misc.PovCameraClientClip;
import mchorse.bbs_mod.camera.clips.misc.PovCameraClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.client.hud.HotbarAnimationSampler;
import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.PovHurtSample;
import mchorse.bbs_mod.film.replays.pov.PovOverlayTracks;
import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.ReplayPov;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatHistory;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovMenuClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.film.replays.pov.actions.PovToastClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovVisualMerge;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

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
                for (String key : new String[] {"record", "head_look", "right_swing", "left_swing", "main_equip", "off_equip",
                    "camera_shake", "hurt_time", "max_hurt_time", "damage_direction", "death_time", "head_bone",
                    "cursor", "cursor_item", "cursor_x", "cursor_y", "cursor_texture", "cursor_crop", "cursor_scale", "inventory_slot", "record_effects", "record_bosses",
                    "heart_flash", "absorption_flash", "record_chat", "record_toasts", "chat_open", "chat_scroll", "chat_assistance", "chat_formatting", "chat_hovered_suggestion", "chat_selected_suggestion", "chat_ghost_text", "record_all", "record_camera_shake", "record_menus", "score", "record_guis",
                    "book_page", "book_pages", "book_page_number", "book_signing", "book_byline", "book_add_page", "selection", "game_mode", "record_screen_effects", "record_particles",
                    "item_pose", "right_hand_visible", "left_hand_visible", "active_hand", "active_item", "use_time", "bob_phase", "bob_strength", "left_main_arm", "world_interaction", "replay_interaction", "show_use_particles",
                    "add_status_effect", "add_boss_bar", "remove_overlay", "effect_amplifier", "effect_ambient", "effect_icon"})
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

    private static void verifyHurtCamera()
    {
        Replay replay = new Replay("hurt");
        require(replay.pov.camera.sample(100F).hurtRoll(1F) == 0F, "Empty camera tracks must remain neutral");
        replay.pov.camera.hurtTime.insert(10F, 10);
        replay.pov.camera.hurtTime.insert(11F, 9);
        replay.pov.camera.hurtTime.insert(20F, 0);
        replay.pov.camera.maxHurtTime.insert(10F, 10);
        replay.pov.camera.damageYaw.insert(10F, 90F);
        replay.pov.camera.deathTime.insert(25F, 1);
        require(replay.pov.camera.sample(9.99F).hurtTime() == 0F, "Damage must not leak before its first key");
        PovHurtSample fractional = replay.pov.camera.sample(10.5F);
        require(fractional.hurtTime() == 9.5F && fractional.damageYaw() == 90F,
            "Recorded timers must advance continuously from discrete inputs");
        require(Math.abs(fractional.hurtRoll(1F) + Math.sin(Math.pow(0.95D, 4D) * Math.PI) * 14D) < 0.00001D,
            "Hurt tilt must match the vanilla fourth-power sine curve");
        require(replay.pov.camera.sample(10.5F).equals(fractional), "Seeking must not retain a previous shake sample");
        require(replay.pov.camera.sample(20F).hurtRoll(1F) == 0F, "The end key must clear damage immediately");
        require(fractional.hurtRoll(0F) == 0F, "Accessibility strength must suppress hurt tilt");
        require(Float.isFinite(new PovHurtSample(5F, 0, 0F, 0F).hurtRoll(1F)), "Invalid maximums must not divide by zero");
        require(replay.pov.camera.sample(24.99F).deathRoll() == 0F, "Death must not leak before its key");
        require(Math.abs(replay.pov.camera.sample(25.5F).deathRoll() - (40F - 8000F / 201.5F)) < 0.00001F,
            "Death roll must advance at fractional replay time");
        require(replay.pov.camera.sample(100F).deathRoll() == new PovHurtSample(0F, 10, 0F, 20F).deathRoll(),
            "Death tilt must stop at twenty ticks");
        Replay loaded = new Replay("loaded");
        loaded.fromData(replay.toData());
        loaded.pov.shift(0.5F);
        require(loaded.pov.camera.sample(11F).equals(fractional), "Fractional shifts must preserve camera samples");
        require(loaded.pov.camera.sample(11.5F).hurtTime() == 9F, "Fractional exact keys must select the new input");
        loaded.pov.camera.hurtTime.get(0).setValue(2);
        require(replay.pov.camera.hurtTime.get(0).getValue() == 10, "Loaded camera channels must own their values");
        ReplayPov take = new ReplayPov("pov");
        PovRecording.write(take.camera.hurtTime, 12F, 7);
        PovRecording.merge(replay.pov, take, 12F, 15F);
        require(replay.pov.camera.sample(12.5F).hurtTime() == 6.5F
            && replay.pov.camera.hurtTime.get(0).getTick() == 10F
            && replay.pov.camera.hurtTime.get(replay.pov.camera.hurtTime.getKeyframes().size() - 1).getTick() == 20F,
            "Camera take merges must preserve surrounding keys and timer semantics");
        System.out.println("PASS: hurt/death camera math, fractional seeks, shifts, persistence and take merge");
    }

    private static void verifyOverlays()
    {
        Replay target = new Replay("overlays");
        PovOverlayTracks.Effect speed = target.pov.overlays.effects.getOrCreate("minecraft:speed");
        speed.visible.insert(10F, true);
        speed.duration.insert(10F, 20);
        require(speed.expired(9.9F) && !speed.expired(10.5F) && speed.expired(30F),
            "Effects must not anticipate their first key or outlive their timer");
        speed.duration.insert(15F, -1);
        require(!speed.expired(100F), "Infinite effects must remain active");
        speed.visible.insert(20F, false);
        require(speed.expired(20F), "Removal must clear an effect at its exact key");
        target.pov.overlays.effects.getOrCreate("minecraft:poison").duration.insert(0F, 100);
        ReplayPov take = new ReplayPov("pov");
        PovOverlayTracks.Effect poison = take.overlays.effects.getOrCreate("minecraft:poison");
        poison.visible.insert(12F, true);
        poison.duration.insert(12F, 50);
        take.overlays.effects.getOrCreate("minecraft:speed").visible.insert(12F, false);
        PovRecording.merge(target.pov, take, 12F, 14F);
        require(target.pov.overlays.effects.getList().getFirst().source.get().equals("minecraft:speed")
            && target.pov.overlays.effects.getList().getFirst().expired(12F), "Overlay merge must match source identity rather than row index");
        require(target.pov.overlays.effects.getList().get(1).duration.interpolate(12F, 0) == 50,
            "Reordered captured rows must merge into the correct native entry");
        PovOverlayTracks.Boss boss = target.pov.overlays.bosses.getOrCreate("boss-uuid");
        boss.visible.insert(11F, true);
        boss.content.progress.track.insert(11F, 0.75D);
        boss.content.text.track.insert(11F, "Imported fixture title");
        Replay loaded = new Replay("loaded");
        loaded.fromData(target.toData());
        require(loaded.pov.overlays.bosses.getList().getFirst().content.sample(11F, true).progress() == 0.75F,
            "Dynamic boss content must survive native save/load");
        loaded.pov.shift(0.5F);
        require(!loaded.pov.overlays.bosses.getList().getFirst().active(11.49F)
            && loaded.pov.overlays.bosses.getList().getFirst().active(11.5F), "Overlay visibility must shift at fractional exact keys");
        loaded.pov.overlays.effects.getList().getFirst().visible.removeAll();
        require(!speed.visible.isEmpty(), "Copied overlay rows must own independent channels");
        System.out.println("PASS: overlay source identity, expiration, dynamic persistence, shift and take merge");
    }

    private static void verifyHudFeedback()
    {
        HotbarAnimationSampler animation = new HotbarAnimationSampler(10.5F, true, offset ->
        {
            MapType snapshot = new MapType();
            snapshot.putDouble("health", offset < 2 ? 10D : 20D);
            snapshot.putString("slot_0", HotbarClientItems.encode(new ItemStack(Items.STONE, offset == 0 ? 2 : 1)));
            return snapshot;
        });
        HotbarMotion motion = animation.motion();
        require(motion.previousHealth() == 20D && motion.healthAge() == 1 && motion.blinkDuration() == 20,
            "POV HUD feedback must reconstruct damage from bounded history");
        require(animation.state().getDouble("slot_bob_0") == 5D && motion.itemPulse(5D) == 4.5F,
            "POV inventory pickup feedback must use recorded changes and fractional time");
        HotbarClip clip = new HotbarClip();
        clip.vanillaAnimations.set(false);
        HotbarAnimationSampler authored = new HotbarAnimationSampler(new HotbarClip.Frame(clip, 0F, 0F, 0), null);
        require(!authored.motion().enabled() && authored.state().getDouble("health") == 20D,
            "The existing authored HUD constructor must preserve its state and animation switch");
        System.out.println("PASS: shared native and POV HUD health/pickup feedback");
    }

    private static void verifyVisualClips()
    {
        Replay replay = new Replay("visuals");
        PovChatClip chat = new PovChatClip();
        chat.tick.set(10);
        chat.duration.set(50);
        chat.recorded.set(true);
        PovChatHistory history = new PovChatHistory(List.of(new PovChatHistory.Line("{imported}", "Fixture text", 0F)));
        chat.history.insert(0F, history);
        replay.pov.actions.addClip(chat);
        require(replay.pov.actions.findFreeLayer(chat) == chat.layer.get(),
            "Refreshing a recorded clip interval must not treat the clip itself as a layer collision");
        require(replay.pov.hasData() && chat.opacity(9.9F) == 0F && chat.opacity(60F) == 0F,
            "Visual clips must use bounded native timeline activation");
        PovChatClip suffix = (PovChatClip) chat.breakDown(15);
        suffix.tick.set(25);
        require(suffix.sourceTick(26.5F) == chat.sourceTick(26.5F), "Splitting must preserve source-local content time");
        PovChatClip trimmed = (PovChatClip) chat.copy();
        trimmed.shiftLeft(14, false);
        trimmed.tick.set(14);
        require(trimmed.sourceTick(16F) == chat.sourceTick(16F), "Trimming must preserve source-local content time");
        Replay loaded = new Replay("loaded");
        loaded.fromData(replay.toData());
        PovChatClip copy = (PovChatClip) loaded.pov.actions.get(0);
        require(copy.history.getFactory() == KeyframeFactories.POV_CHAT_HISTORY && copy.history.interpolate(0F).equals(history),
            "Rich chat history must survive native clip and typed keyframe serialization");
        loaded.pov.shift(7F);
        require(copy.tick.get() == 17 && copy.history.get(0).getTick() == 0F,
            "Replay shifts must move clips once while preserving source-local keys");
        PovChatClip authored = new PovChatClip();
        authored.tick.set(20);
        replay.pov.actions.addClip(authored);
        ReplayPov take = new ReplayPov("pov");
        PovChatClip captured = new PovChatClip();
        captured.recorded.set(true);
        captured.tick.set(20);
        captured.duration.set(5);
        take.actions.addClip(captured);
        PovVisualMerge.merge(replay.pov.actions, take.actions, 20, 24, Set.of(PovChatClip.class));
        require(replay.pov.actions.get().size() == 4 && replay.pov.actions.get().contains(authored),
            "Visual take merge must preserve authored clips and both outside fragments");
        PovVisualMerge.merge(replay.pov.actions, take.actions, 20, 24, Set.of(PovChatClip.class));
        require(replay.pov.actions.get().size() == 4, "Applying a visual take twice must not duplicate clips");
        PovToastClip notification = new PovToastClip();
        notification.tick.set(18);
        notification.heading.insert(0F, new PovText("{\"translate\":\"advancements.toast.task\"}", "Captured title"));
        notification.message.insert(0F, new PovText("", "Captured message"));
        notification.recorded.set(true);
        ReplayPov toastTake = new ReplayPov("toast_take");
        toastTake.actions.addClip(notification);
        PovVisualMerge.merge(replay.pov.actions, toastTake.actions, 20, 24, Set.of(PovToastClip.class));
        PovToastClip toast = replay.pov.actions.getClips(PovToastClip.class).getFirst();
        require(toast.tick.get() == 20 && toast.duration.get() == 5 && toast.sourceTick(20F) == 2F,
            "Notification capture must be clipped to both ends of its take without shifting source keys");
        loaded.fromData(replay.toData());
        require(loaded.pov.actions.getClips(PovToastClip.class).getFirst().heading.interpolate(2F).plain().equals("Captured title")
            && loaded.pov.actions.getClips(PovToastClip.class).getFirst().heading.interpolate(2F).rich().contains("advancements.toast.task"),
            "Native notification content did not survive film serialization");
        loaded.pov.shift(5F);
        PovToastClip moved = loaded.pov.actions.getClips(PovToastClip.class).getFirst();
        require(moved.sourceTick(25F) == 2F && moved.heading.interpolate(2F).equals(notification.heading.interpolate(0F)),
            "Moving a trimmed rich notification changed its content source time");
        System.out.println("PASS: native visual clip persistence, activation, split/trim, shifts and bounded take merge");
    }

    private static void verifyMenus()
    {
        Replay replay = new Replay("menus");
        PovMenuClip menu = new PovMenuClip();
        menu.type.set("sleep");
        menu.tick.set(10);
        menu.duration.set(40);
        PovText text = new PovText("{\"translate\":\"menu.game\"}", "Imported title");
        menu.heading.insert(0F, text);
        menu.button(0).text.insert(0F, text);
        menu.button(0).active.insert(0F, false);
        menu.button(0).active.insert(20F, true);
        replay.pov.actions.addClip(menu);
        Replay loaded = new Replay("loaded");
        loaded.fromData(replay.toData());
        PovMenuClip copy = loaded.pov.actions.getClips(PovMenuClip.class).getFirst();
        require(copy.type.get().equals("sleep"), "The POV clip factory replaced the menu's presentation type");
        require(copy.heading.interpolate(0F).equals(text) && copy.button(0).text.interpolate(0F).rich().contains("translate"),
            "Menu templates must preserve rich translation components through native saves");
        copy.button(0).text.insert(0F, new PovText("", "Edited"));
        require(menu.button(0).text.interpolate(0F).equals(text), "Copied menu button tracks must not alias their source");
        PovMenuClip suffix = (PovMenuClip) menu.breakDown(15);
        suffix.tick.set(25);
        require(!suffix.button(0).active.interpolate(suffix.sourceTick(29F), true)
            && suffix.button(0).active.interpolate(suffix.sourceTick(30F), false), "Split menus must retain button activation time");
        require(PovMenuClip.sleepOpacity(0) == 0F && PovMenuClip.sleepOpacity(100) == 1F
            && PovMenuClip.sleepOpacity(105) == 0.5F && PovMenuClip.sleepOpacity(110) == 0F,
            "Sleep overlay must retain vanilla wake-tail fading at replay time");
        System.out.println("PASS: native menu rich text, dynamic button persistence, independent copies, splits and wake fade");
    }

    private static void verifyGuis()
    {
        Replay replay = new Replay("guis");
        PovGuiClip gui = new PovGuiClip();
        gui.tick.set(12);
        gui.duration.set(50);
        gui.type.set("minecraft:furnace");
        String item = HotbarClientItems.encode(new ItemStack(Items.DIAMOND, 7));
        gui.slot(5).item.insert(0F, item);
        gui.property(2).value.insert(0F, 50);
        gui.property(2).value.insert(20F, 150);
        gui.metadata.insert(0F, "{native_snapshot:1}");
        gui.metadata.insert(20F, "{native_snapshot:2}");
        gui.creative.insert(0F, true);
        gui.book.page(0).text.insert(0F, new PovText("", "First page"));
        gui.book.page(1).text.insert(0F, new PovText("", "Unsaved page"));
        gui.book.count.insert(0F, 1);
        gui.book.count.insert(20F, 2);
        gui.book.pageIndex.insert(0F, 0);
        gui.book.pageIndex.insert(20F, 1);
        gui.book.signing.insert(0F, false);
        gui.book.signing.insert(20F, true);
        replay.pov.actions.addClip(gui);
        Replay loaded = new Replay("loaded");
        loaded.fromData(replay.toData());
        PovGuiClip copy = loaded.pov.actions.getClips(PovGuiClip.class).getFirst();
        require(copy.type.get().equals("minecraft:furnace"), "The POV clip factory replaced the native screen type");
        require(copy.slot(5).item.getFactory() == KeyframeFactories.ITEM_SNAPSHOT && copy.slot(5).item.interpolate(0F).equals(item)
            && copy.creative.interpolate(0F, false), "Native GUI slots/player context must survive typed clip serialization");
        copy.slot(5).item.insert(0F, "");
        require(copy.book.state(19.5F).pages().size() == 1 && copy.book.state(19.5F).page() == 0 && !copy.book.state(19.5F).signing()
            && copy.book.state(20F).pages().size() == 2 && copy.book.state(20F).page() == 1 && copy.book.state(20F).signing(),
            "Book page/count/signing must use discrete source-local samples after serialization");
        copy.book.page(1).text.insert(0F, PovText.empty());
        require(gui.book.state(20F).pages().get(1).plain().equals("Unsaved page"), "Book page rows must not alias copies");
        require(gui.slot(5).item.interpolate(0F).equals(item), "Copied GUI item rows must not alias the source");
        PovGuiClip suffix = (PovGuiClip) gui.breakDown(10);
        suffix.tick.set(22);
        require(suffix.property(2).value.interpolate(suffix.sourceTick(32F), 0) == 150
            && suffix.metadata.interpolate(19.5F).equals("{native_snapshot:1}"), "GUI splits and opaque metadata must retain source-local discrete sampling");
        CameraClipContext context = new CameraClipContext();
        Object runtime = context.runtimeData.get("fixture", Object::new);
        context.clipData.clear();
        require(context.runtimeData.get("fixture", Object::new) == runtime, "Per-frame collection cleanup must not discard GUI runtime caches");
        context.shutdown();
        require(context.runtimeData.get("fixture", Object::new) != runtime, "Camera shutdown must release context-owned GUI resources");
        System.out.println("PASS: native GUI slots/properties, independent copies, source-local metadata and cache lifetime");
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
                verifyHurtCamera();
                verifyOverlays();
                verifyHudFeedback();
                verifyVisualClips();
                verifyMenus();
                verifyGuis();
                PovReplayCheckEffects.verify();
                PovReplayCheckParticles.verify();
                PovReplayCheckPointer.verify();
                PovReplayCheckLongSeek.verify();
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
