package mchorse.bbs_mod.ui.utility;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSResources;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.world.ServerCommandGuard;
import mchorse.bbs_mod.collab.sync.CollabAssetSyncClient;
import mchorse.bbs_mod.cubic.model.cache.ModelDiskCache;
import mchorse.bbs_mod.l10n.L10nUtils;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.platform.ClientCalls;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanels;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageFolderOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIStatusLogOverlayPanel;
import mchorse.bbs_mod.ui.utility.audio.UIAudioEditorPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.resources.CDNAssetSyncService;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.platform.Window;

import java.io.File;
import java.util.Arrays;
import java.util.List;

public class UIUtilityOverlayPanel extends UIOverlayPanel
{
    public Runnable callback;

    public UIScrollView view;
    public UITrackpad width;
    public UITrackpad height;

    private Window window;

    public UIUtilityOverlayPanel(IKey title, Runnable callback)
    {
        super(title);

        this.resizable(240, 160);

        this.window = Minecraft.getInstance().getWindow();
        this.callback = callback;

        this.view = UI.scrollView(5, 10, 140);
        this.view.full(this.content);

        UIButton openGameDirectory = new UIButton(UIKeys.UTILITY_OPEN_GAME_FOLDER, (b) -> this.openFolder(BBSMod.getGameFolder()));
        UIButton openAudioDirectory = new UIButton(UIKeys.UTILITY_OPEN_AUDIO_FOLDER, (b) -> this.openFolder(BBSMod.getAudioFolder()));
        UIButton openModelsDirectory = new UIButton(UIKeys.UTILITY_OPEN_MODELS_FOLDER, (b) -> this.openFolder(BBSMod.getAssetsPath("models")));

        UIIcon textures = new UIIcon(Icons.MATERIAL, (b) ->
        {
            this.print("Reloading textures!");
            BBSModClient.getTextures().delete();
            this.close();
        });
        textures.w(0).tooltip(UIKeys.UTILITY_RELOAD_TEXTURES);
        UIIcon language = new UIIcon(Icons.GLOBE, (b) ->
        {
            this.print("Reloading languages!");
            BBSModClient.getL10n().reload();
            this.close();
        });
        language.w(0).tooltip(UIKeys.UTILITY_RELOAD_LANG);
        UIIcon models = new UIIcon(Icons.POSE, (b) ->
        {
            this.print("Reloading models");
            BBSModClient.getModels().reload();
            this.close();
        });
        models.w(0).tooltip(UIKeys.UTILITY_RELOAD_MODELS);
        UIIcon sounds = new UIIcon(Icons.SOUND, (b) ->
        {
            this.print("Reloading sounds");
            BBSModClient.getSounds().deleteSounds();
            this.close();
        });
        sounds.w(0).tooltip(UIKeys.UTILITY_RELOAD_SOUNDS);
        UIIcon terrain = new UIIcon(Icons.TREE, (b) ->
        {
            Minecraft client = Minecraft.getInstance();

            if (client.level != null)
            {
                client.levelRenderer.allChanged();
            }
            BBSPrograms.setup();
            this.close();
        });
        terrain.w(0).tooltip(UIKeys.UTILITY_RELOAD_TERRAIN);

        this.width = new UITrackpad((v) ->
        {
            this.window.setWindowed((int) this.width.getValue(), (int) this.height.getValue());
        });
        this.height = new UITrackpad((v) ->
        {
            this.window.setWindowed((int) this.width.getValue(), (int) this.height.getValue());
        });

        this.width.delayedInput().limit(2, 4096, true).values(2, 1, 10).setValue(this.window.getScreenWidth());
        this.height.delayedInput().limit(2, 4096, true).values(2, 1, 10).setValue(this.window.getScreenHeight());

        UIButton analyze = new UIButton(UIKeys.UTILITY_ANALYZE_LANG, (b) -> this.analyzeLanguageStrings());
        UIButton compile = new UIButton(UIKeys.UTILITY_COMPILE_LANG, (b) -> this.compileLanguageStrings());
        UIButton langEditor = new UIButton(UIKeys.UTILITY_LANG_EDITOR, (b) -> this.openLangEditor());
        UIButton openAudioEditor = new UIButton(UIKeys.UTILITY_OPEN_AUDIO_EDITOR, (b) -> this.openAudioEditor());
        UIButton defaultCommands = new UIButton(UIKeys.UTILITY_EXECUTE_DEFAULT_COMMANDS, (b) -> this.executeDefaultCommands());
        UIButton clearModelCache = new UIButton(UIKeys.UTILITY_CLEAR_MODEL_CACHE, (b) ->
        {
            int deleted = ModelDiskCache.clearAll() + BBSModClient.getTextures().getModelPreviews().clearDisk();

            this.print("Cleared model & form preview disk cache (" + deleted + " files)");
            BBSModClient.getModels().reload();
            this.getContext().notifyInfo(UIKeys.UTILITY_CLEAR_MODEL_CACHE_DONE.format(deleted));
            this.close();
        });
        clearModelCache.tooltip(UIKeys.UTILITY_CLEAR_MODEL_CACHE_TOOLTIP);

        UIButton cdnDownload = new UIButton(UIKeys.GENERAL_DOWNLOAD, (b) ->
        {
            UIStatusLogOverlayPanel panel = new UIStatusLogOverlayPanel(UIKeys.CDN_DOWNLOADING_TITLE);

            UIOverlay.addOverlay(this.getContext(), panel);

            Thread thread = new Thread(() ->
            {
                BBSResources.stopWatchdog();

                try
                {
                    CDNAssetSyncService syncService = new CDNAssetSyncService(BBSSettings.cdnUrl.get(), BBSMod.getAssetsFolder().toPath(), (p) ->
                    {
                        Minecraft.getInstance().execute(() -> panel.list.add(new Pair<>(p.a.color, p.b)));
                    });

                    syncService.syncOnce();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                BBSResources.setupWatchdog();
                
                Minecraft.getInstance().execute(() ->
                {
                    BBSModClient.getTextures().delete();
                    BBSModClient.getSounds().deleteSounds();
                    BBSModClient.getModels().reload();
                });
            }, "CDNDownloadThread");

            thread.start();
        });

        UIButton cdnUpload = new UIButton(UIKeys.GENERAL_UPLOAD, (b) ->
        {
            UIStatusLogOverlayPanel panel = new UIStatusLogOverlayPanel(UIKeys.CDN_UPLOADING_TITLE);

            UIOverlay.addOverlay(this.getContext(), panel);

            Thread thread = new Thread(() ->
            {
                try
                {
                    CDNAssetSyncService syncService = new CDNAssetSyncService(BBSSettings.cdnUrl.get(), BBSMod.getAssetsFolder().toPath(), (p) ->
                    {
                        Minecraft.getInstance().execute(() -> panel.list.add(new Pair<>(p.a.color, p.b)));
                    });

                    syncService.pushChangedFiles(BBSSettings.cdnToken.get());
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }, "CDNUploadThread");

            thread.start();
        });

        this.view.add(UI.label(UIKeys.UTILITY_OPEN_FOLDER), UI.row(openGameDirectory, openModelsDirectory, openAudioDirectory).marginBottom(UIConstants.SECTION_GAP));
        this.view.add(UI.label(UIKeys.UTILITY_RELOAD_LABEL), UI.row(textures, language, models, sounds, terrain));
        this.view.add(clearModelCache);
        this.view.add(defaultCommands.marginBottom(UIConstants.SECTION_GAP));
        this.view.add(UI.column(UI.label(UIKeys.UTILITY_RESIZE_WINDOW), UI.row(this.width, this.height)).marginBottom(UIConstants.SECTION_GAP));
        this.view.add(UI.label(UIKeys.UTILITY_LANG_LABEL), UI.row(analyze, compile), langEditor.marginBottom(UIConstants.SECTION_GAP));
        UIToggle devMode = new UIToggle(UIKeys.UTILITY_DEV_MODE, (b) ->
        {
            BBSSettings.devMode.set(b.getValue());
        });
        devMode.setValue(BBSSettings.devMode.get());

        this.view.add(UI.label(UIKeys.UTILITY_AUDIO), openAudioEditor.marginBottom(UIConstants.SECTION_GAP));
        this.view.add(UI.label(UIKeys.UTILITY_DEV_MODE), devMode.marginBottom(UIConstants.SECTION_GAP));

        UIToggle syncDownload = new UIToggle(UIKeys.COLLAB_UTILITY_SYNC_DOWNLOAD, (b) -> BBSSettings.assetSyncDownload.set(b.getValue()));
        syncDownload.setValue(BBSSettings.assetSyncDownload.get());
        UIToggle syncUpload = new UIToggle(UIKeys.COLLAB_UTILITY_SYNC_UPLOAD, (b) -> BBSSettings.assetSyncUpload.set(b.getValue()));
        syncUpload.setValue(BBSSettings.assetSyncUpload.get());
        UIToggle syncReceive = new UIToggle(UIKeys.COLLAB_UTILITY_SYNC_RECEIVE, (b) ->
        {
            BBSSettings.assetSyncReceive.set(b.getValue());
            CollabAssetSyncClient.sendSyncPref();
        });
        syncReceive.setValue(BBSSettings.assetSyncReceive.get());
        UIToggle syncProgress = new UIToggle(UIKeys.COLLAB_UTILITY_SYNC_PROGRESS, (b) -> BBSSettings.assetSyncProgressBar.set(b.getValue()));
        syncProgress.setValue(BBSSettings.assetSyncProgressBar.get());
        UIToggle syncProgressAlways = new UIToggle(UIKeys.COLLAB_UTILITY_SYNC_PROGRESS_ALWAYS, (b) -> BBSSettings.assetSyncProgressBarAlways.set(b.getValue()));
        syncProgressAlways.setValue(BBSSettings.assetSyncProgressBarAlways.get());
        UIButton collabDownload = new UIButton(UIKeys.COLLAB_UTILITY_SYNC_BTN_DOWNLOAD, (b) -> CollabAssetSyncClient.requestModelResync());
        UIButton collabUpload = new UIButton(UIKeys.COLLAB_UTILITY_SYNC_BTN_UPLOAD, (b) -> CollabAssetSyncClient.forceUploadModels());

        this.view.add(UI.label(UIKeys.COLLAB_UTILITY_SYNC_TITLE), UI.row(collabDownload, collabUpload).marginBottom(4), UI.column(syncDownload, syncUpload, syncReceive, syncProgress, syncProgressAlways).marginBottom(UIConstants.SECTION_GAP));
        this.view.add(UI.label(IKey.raw("CDN")), UI.row(cdnDownload, cdnUpload));
        this.content.add(this.view);
    }

    private void executeDefaultCommands()
    {
        if (!ServerCommandGuard.allow())
        {
            return;
        }

        List<String> commands = Arrays.asList(
            "gamerule doDaylightCycle false",
            "gamerule doWeatherCycle false",
            "gamerule doWardenSpawning false",
            "gamerule doMobSpawning false",
            "gamerule doTraderSpawning false",
            "gamerule randomTickSpeed 3"
        );

        for (String command : commands)
        {
            ClientCalls.command(Minecraft.getInstance().player, command);
        }
    }

    private void openFolder(File gameFolder)
    {
        gameFolder.mkdirs();

        UIUtils.openFolder(gameFolder);
    }

    private void openLangEditor()
    {
        UIContext context = this.getContext();

        this.close();

        UIOverlay.addOverlay(context, new UILanguageEditorOverlayPanel(), 0.6F, 0.9F);
    }

    private void openAudioEditor()
    {
        UIContext context = this.getContext();

        this.close();

        for (UIDashboardPanels child : context.menu.getRoot().getChildren(UIDashboardPanels.class))
        {
            UIAudioEditorPanel panel = child.getPanel(UIAudioEditorPanel.class);
            child.setPanel(panel);
            panel.openDataManager();
        }
    }

    private void analyzeLanguageStrings()
    {
        this.print(L10nUtils.analyzeStrings(BBSModClient.getL10n()));
    }

    private void compileLanguageStrings()
    {
        L10nUtils.compile(BBSMod.getExportFolder(), BBSModClient.getL10n().getStrings());

        UIMessageFolderOverlayPanel panel = new UIMessageFolderOverlayPanel(UIKeys.GENERAL_SUCCESS, UIKeys.UTILITY_COMPILE_LANG_DESCRIPTION, BBSMod.getExportFolder());
        UIOverlay.addOverlay(this.getContext(), panel);
    }

    private void print(String string)
    {
        int longest = 0;
        String[] splits = string.split("\n");

        for (String s : splits)
        {
            longest = Math.max(s.length(), longest);
        }

        String separator = StringUtils.repeat("-", longest);

        System.out.println(separator);

        for (String s : splits)
        {
            System.out.println(s);
        }

        System.out.println(separator);
    }

    @Override
    public void resize()
    {
        super.resize();

        this.width.setValue(this.window.getScreenWidth());
        this.height.setValue(this.window.getScreenHeight());
    }

    @Override
    public void onClose()
    {
        super.onClose();

        if (this.callback != null)
        {
            this.callback.run();
        }
    }
}
