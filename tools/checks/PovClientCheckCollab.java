import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.chat.CommandActionClip;
import mchorse.bbs_mod.collab.film.CollabFilmServer;
import mchorse.bbs_mod.collab.film.CollabPovMerge;
import mchorse.bbs_mod.collab.film.FilmPathResolver;
import mchorse.bbs_mod.collab.film.ReplayStructureHelper;
import mchorse.bbs_mod.collab.permissions.CollabModelCommands;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.resource.language.TranslationStorage;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Language;

import java.util.List;

/** Native collaboration round-trips preserve POV, authored commands and unrelated peer edits. */
public final class PovClientCheckCollab
{
    public static void verify()
    {
        UIElement root = new UIElement() {};
        UIElement child = new UIElement();
        root.add(child);
        require(root.getParent(UIElement.class) == null && child.getParent(UIElement.class) == root,
            "Detached/root editor ancestor lookup failed");
        Replay captured = new Replay("0");
        require(FilmPathResolver.resolveValue(captured, List.of()) == captured, "Root-value undo paths no longer resolve");
        captured.pov.enabled.set(true);
        captured.pov.hud.cursorX.insert(0F, 9D);
        CommandActionClip cue = new CommandActionClip();
        cue.command.set("say authored cue");
        cue.tick.set(100);
        cue.duration.set(1);
        captured.actions.addClip(cue);
        Replay target = new Replay("0");
        ReplayStructureHelper.mergeReplayData(target, captured.toData().asMap(), BBSMod.getFactoryActionClips(), null);
        require(target.pov.toData().equals(captured.pov.toData()), "Recording merge dropped native POV tracks/options");
        require(target.actions.get().stream().anyMatch(clip -> clip instanceof CommandActionClip command
            && command.command.get().equals("say authored cue")), "Recording merge removed an authored command");
        CollabFilmServer.mergeReplayInto(target, captured.toData().asMap());
        require(target.actions.get().stream().anyMatch(clip -> clip instanceof CommandActionClip), "Cooperative merge stripped a command");
        Film stored = new Film();
        stored.replays.addReplay();
        Film incoming = new Film();
        incoming.replays.add(captured);
        ReplayStructureHelper.mergeFilms(stored, incoming, FormUtils::copy);
        require(stored.replays.getList().getFirst().pov.toData().equals(captured.pov.toData()), "A full save dropped POV data");
        verifyConcurrentPov();
        for (String retired : List.of("collab_film_deleted_c2s", "collab_film_renamed_c2s", "collab_film_list_changed_c2s"))
        {
            require(!ServerPlayNetworking.getGlobalReceivers().contains(ServerNetwork.idFor(Identifier.of("bbs", retired))),
                "An unauthoritative lifecycle notification still has a server receiver");
        }
        verifyTranslations();
        System.out.println("PASS: native POV save/recording and cooperative command preservation, three-way peer merge, retired lifecycle receivers and 22-locale native command messages");
    }

    private static void verifyConcurrentPov()
    {
        Film baseline = new Film();
        baseline.replays.addReplay().pov.enabled.set(true);
        MapType baselineData = baseline.toData().asMap();
        Film remote = new Film();
        remote.fromData(baselineData);
        Film local = new Film();
        local.fromData(baselineData);
        remote.replays.getList().getFirst().pov.hud.cursorX.insert(0F, 7D);
        local.replays.getList().getFirst().pov.cameraShake.set(false);
        ReplayStructureHelper.mergeFilms(remote, local, FormUtils::copy, CollabPovMerge.filmBaseline(baselineData));
        Replay merged = remote.replays.getList().getFirst();
        require(!merged.pov.cameraShake.get() && merged.pov.hud.cursorX.getKeyframes().size() == 1,
            "A full save overwrote an unchanged peer POV track");
        Replay recorded = local.replays.getList().getFirst();
        recorded.pov.enabled.set(false);
        MapType recording = recorded.toData().asMap();
        recording.put(CollabPovMerge.BASE_KEY, baseline.replays.getList().getFirst().pov.toData());
        ReplayStructureHelper.mergeReplayData(merged, recording, BBSMod.getFactoryActionClips(), null);
        require(!merged.pov.enabled.get() && merged.pov.hud.cursorX.getKeyframes().size() == 1,
            "A recording overwrote another user's unchanged HUD track");
        MapType withoutPov = new MapType();
        MapType before = merged.pov.toData().asMap();
        ReplayStructureHelper.mergeReplayData(merged, withoutPov, BBSMod.getFactoryActionClips(), null);
        require(before.equals(merged.pov.toData()), "A legacy take without POV cleared the current POV");
    }

    private static void verifyTranslations()
    {
        Language previous = Language.getInstance();
        try
        {
            for (String locale : List.of("ar_ar", "az_az", "de_de", "en_us", "es_es", "fa_ir", "fr_fr", "he_il", "hu_hu", "id_id", "ko_kr",
                "pl_pl", "pt_br", "pt_pt", "ru_ru", "th_th", "tr_tr", "uk_ua", "ur_pk", "vi_vn", "zh_cn", "zh_tw"))
            {
                Language.setInstance(TranslationStorage.load(MinecraftClient.getInstance().getResourceManager(), List.of("en_us", locale), false));
                for (String key : List.of(CollabModelCommands.RESTORED_KEY, CollabModelCommands.INVALID_KEY))
                {
                    String text = Text.translatable(key, "Fixture").getString();
                    require(!text.equals(key) && text.contains("Fixture") && !text.contains("%s"), "Native command translation failed: " + locale);
                }
            }
        }
        finally
        {
            Language.setInstance(previous);
        }
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
