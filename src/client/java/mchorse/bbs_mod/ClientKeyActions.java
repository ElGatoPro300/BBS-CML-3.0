package mchorse.bbs_mod;

import mchorse.bbs_mod.blocks.entities.ModelProperties;
import mchorse.bbs_mod.client.renderer.item.GunItemRenderer;
import mchorse.bbs_mod.client.renderer.item.ModelBlockItemRenderer;
import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.capture.MobCaptureSetup;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.categories.UserFormCategory;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.capture.UIMobCaptureOverlayPanel;
import mchorse.bbs_mod.ui.film.replays.overlays.UIQuickReplayOverlayPanel;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockEditorMenu;
import mchorse.bbs_mod.ui.structurepicker.UIStructurePickerMenu;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.CollectionUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * Client-side global keybind actions and in-world hotkey triggers for {@link BBSModClient}.
 */
final class ClientKeyActions
{
    private ClientKeyActions()
    {}

    static void onEndKey(int key, int action)
    {
        if (action != InputCodes.PRESS)
        {
            return;
        }

        LocalPlayer player = Minecraft.getInstance().player;

        if (player == null || Minecraft.getInstance().gui.screen() != null)
        {
            return;
        }

        Morph morph = Morph.getMorph(player);

        /* Animation state trigger */
        if (morph != null && morph.getForm() != null && morph.getForm().findState(key, (form, state) ->
        {
            ClientNetwork.sendFormTrigger(state.id.get(), ServerNetwork.STATE_TRIGGER_MORPH);
            form.playState(state);
        }))
        {
            return;
        }

        /* Animation state trigger for items */
        ModelProperties main = BBSModClient.getItemStackProperties(player.getItemInHand(InteractionHand.MAIN_HAND));
        ModelProperties offhand = BBSModClient.getItemStackProperties(player.getItemInHand(InteractionHand.OFF_HAND));

        if (main != null && main.getForm() != null && main.getForm().findState(key, (form, state) ->
        {
            ClientNetwork.sendFormTrigger(state.id.get(), ServerNetwork.STATE_TRIGGER_MAIN_HAND_ITEM);
            form.playState(state);
        }))
        {
            return;
        }

        if (offhand != null && offhand.getForm() != null && offhand.getForm().findState(key, (form, state) ->
        {
            ClientNetwork.sendFormTrigger(state.id.get(), ServerNetwork.STATE_TRIGGER_OFF_HAND_ITEM);
            form.playState(state);
        }))
        {
            return;
        }

        /* Change form based on the hotkey */
        for (Form form : BBSModClient.getFormCategories().getRecentForms().getCategories().get(0).getForms())
        {
            if (form.hotkey.get() == key)
            {
                ClientNetwork.sendPlayerForm(form);

                return;
            }
        }

        for (UserFormCategory category : BBSModClient.getFormCategories().getUserForms().categories)
        {
            for (Form form : category.getForms())
            {
                if (form.hotkey.get() == key)
                {
                    ClientNetwork.sendPlayerForm(form);

                    return;
                }
            }
        }
    }

    static void openModelBlockEditor(Minecraft mc, ModelBlockItemRenderer modelBlockItemRenderer, GunItemRenderer gunItemRenderer)
    {
        ItemStack stack = mc.player.getItemBySlot(EquipmentSlot.MAINHAND);

        if (stack.is(BBSMod.STRUCTURE_PICKER_ITEM))
        {
            UIStructurePickerMenu.open();

            return;
        }
        ModelBlockItemRenderer.Item item = modelBlockItemRenderer.get(stack);
        GunItemRenderer.Item gunItem = gunItemRenderer.get(stack);

        if (item != null)
        {
            UIScreen.open(new UIModelBlockEditorMenu(item.entity.getProperties()));
        }
        else if (gunItem != null)
        {
            UIScreen.open(new UIModelBlockEditorMenu(gunItem.properties));
        }
    }

    static void playFilm()
    {
        if (BBSModClient.getDashboardIfCreated() == null)
        {
            return;
        }

        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

        if (panel.getData() != null)
        {
            Films.playFilm(panel.getData().getId(), false);
        }
    }

    static void pauseFilm()
    {
        if (BBSModClient.getDashboardIfCreated() == null)
        {
            return;
        }

        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

        if (panel.getData() != null)
        {
            Films.pauseFilm(panel.getData().getId());
        }
    }

    static void recordReplay()
    {
        if (CoopSessionClient.isCoopTakeActive())
        {
            Recorder coopRecorder = BBSModClient.getFilms().stopRecording();

            if (coopRecorder != null && !coopRecorder.hasNotStarted())
            {
                CoopSessionClient.sendTakeDirect(coopRecorder);
            }

            return;
        }

        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel panel = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);
        Film film = panel == null ? null : panel.getData();
        Recorder recorder = BBSModClient.getFilms().getRecorder();

        if (recorder != null)
        {
            recorder = BBSModClient.getFilms().stopRecording();

            try
            {
                if (recorder != null && !recorder.hasNotStarted() && film == recorder.film)
                {
                    panel.applyRecordedKeyframes(recorder, film);
                }
            }
            finally
            {
                if (recorder != null)
                {
                    recorder.returnToEditor();
                }
            }

            return;
        }

        Replay replay = film == null ? null : panel.replayEditor.getReplay();

        if (BBSModClient.getFilms().canRecord(film, replay))
        {
            int index = CollectionUtils.getIndex(film.replays.getList(), replay);

            /* With the setting on, the mobs around are picked before the take starts */
            if (BBSSettings.recordingMobCaptureOnAlt.get() && BBSSettings.recordingAutoCaptureMobs.get())
            {
                UIMobCaptureOverlayPanel.openInGame((setup) ->
                {
                    MobCaptureSetup.pending = setup;

                    if (!BBSModClient.getFilms().startRecording(film, index, 0, null))
                    {
                        MobCaptureSetup.pending = null;
                    }
                });

                return;
            }

            BBSModClient.getFilms().startRecording(film, index, 0);
        }
    }

    /** Opens the list of the replays of the film in the editor (or of the one being recorded) to pick the one the editor works on. */
    static void openQuickReplays()
    {
        UIDashboard dashboard = BBSModClient.getDashboard();
        UIFilmPanel panel = dashboard.getPanel(UIFilmPanel.class);
        Recorder recorder = BBSModClient.getFilms().getRecorder();
        Film film = panel != null && panel.getData() != null ? panel.getData() : recorder == null ? null : recorder.film;

        if (film == null || film.replays.getList().isEmpty())
        {
            return;
        }

        Replay current = panel != null && panel.getData() == film ? panel.replayEditor.getReplay() : null;

        UIQuickReplayOverlayPanel.open(new UIQuickReplayOverlayPanel(film.replays.getList(), current, (replay) ->
        {
            if (panel != null && panel.getData() == film)
            {
                panel.replayEditor.setReplay(replay);
            }
        }));
    }

    static void openReplays()
    {
        UIDashboard dashboard = BBSModClient.getDashboard();

        UIScreen.open(dashboard);

        if (dashboard.getPanels().panel instanceof UIFilmPanel panel && panel.getData() != null)
        {
            panel.showPanel(panel.replayEditor);
        }
        else
        {
            dashboard.setPanel(dashboard.getPanel(UIFilmPanel.class));
        }
    }

    static void teleport()
    {
        UIDashboard dashboard = BBSModClient.getDashboard();
        UIFilmPanel panel = dashboard.getPanel(UIFilmPanel.class);

        if (panel != null)
        {
            panel.replayEditor.teleport();
        }
    }
}
