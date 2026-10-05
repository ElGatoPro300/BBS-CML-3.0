package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextarea;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.TextLine;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * UIOpenUIOverlayPanel — Open, template, and code import dialog for UICreator.
 *
 * <p>Provides 3 tabs:
 * 1. Saved Projects: browse exported BBS UI files in run/bbs_export/
 * 2. BBS Templates & Live Capture: inspect active screen or pick built-in templates
 * 3. Paste Code: raw Java or JSON editor for code pasting.</p>
 */
public class UIOpenUIOverlayPanel extends UIOverlayPanel
{
    private static final Map<String, Boolean> META_CACHE = new HashMap<>();

    public static boolean hasMetadataCached(File file)
    {
        if (file == null || !file.exists() || file.isDirectory())
        {
            return false;
        }

        String path = file.getAbsolutePath();
        Boolean cached = META_CACHE.get(path);

        if (cached != null)
        {
            return cached;
        }

        boolean result = false;

        try
        {
            String str = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            result = str.contains(UICreatorImporter.METADATA_HEADER) || (str.trim().startsWith("{") && str.contains("\"elements\""));
        }
        catch (Exception ignored)
        {}

        META_CACHE.put(path, result);

        return result;
    }

    private final UICreatorPanel creator;

    private int activeTab = 0;
    private UIElement tabRow;
    private UIElement projectsView;
    private UIElement templatesView;
    private UIElement pasteView;

    /* Tab 1: Saved Projects */
    private UIProjectFileList fileList;
    private UISearchList<File> searchList;
    private File selectedFile;
    private UILabel selectedFileName;
    private UILabel selectedFileInfo;
    private UILabel selectedFileBadge;
    private UIButton openProjectBtn;
    private UIButton openFolderBtn;
    private UIButton refreshBtn;

    /* Tab 2: Paste Code */
    private UITextarea<TextLine> codeArea;
    private UIButton pasteClipboardBtn;
    private UIButton clearCodeBtn;
    private UIButton importCodeBtn;

    public UIOpenUIOverlayPanel(UICreatorPanel creator)
    {
        super(IKey.raw("Open & Import UI"));

        this.creator = creator;

        /* Tab Switcher Bar */
        this.tabRow = new UIElement();
        this.tabRow.relative(this.content).xy(6, 4).w(1F, -12).h(20);

        UIButton tabProjects = new UIButton(IKey.raw("Saved Projects"), (b) -> this.switchTab(0));
        UIButton tabTemplates = new UIButton(IKey.raw("Templates & Capture"), (b) -> this.switchTab(1));
        UIButton tabPaste = new UIButton(IKey.raw("Paste Code"), (b) -> this.switchTab(2));

        this.tabRow.add(UI.row(tabProjects, tabTemplates, tabPaste));
        this.content.add(this.tabRow);

        this.setupProjectsView();
        this.setupTemplatesView();
        this.setupPasteView();

        this.switchTab(0);
        this.refreshProjectFiles();
    }

    private void setupProjectsView()
    {
        this.projectsView = new UIElement();
        this.projectsView.relative(this.content).xy(6, 28).w(1F, -12).h(1F, -34);

        this.fileList = new UIProjectFileList((files) ->
        {
            if (files != null && !files.isEmpty())
            {
                this.selectProjectFile(files.get(0));
            }
        });
        this.fileList.doubleClickCallback = this::openCurrentSelectedFile;

        this.searchList = new UISearchList<>(this.fileList);
        this.searchList.label(IKey.raw("Search exported UI files..."));
        this.searchList.relative(this.projectsView).xy(0, 0).w(1F, -130).h(1F);

        /* Details side panel */
        UIElement details = new UIElement();
        details.relative(this.projectsView).x(1F, -125).y(0).w(125).h(1F);

        this.selectedFileName = UI.label(IKey.raw("No file selected"));
        this.selectedFileInfo = UI.label(IKey.raw(""));
        this.selectedFileBadge = UI.label(IKey.raw(""));

        this.openProjectBtn = new UIButton(IKey.raw("Open Project"), (b) -> this.openCurrentSelectedFile());
        this.openFolderBtn = new UIButton(IKey.raw("Open Folder"), (b) ->
        {
            File folder = new File(BBSMod.getGameFolder(), "bbs_export");
            folder.mkdirs();
            UIUtils.openFolder(folder);
        });
        this.refreshBtn = new UIButton(IKey.raw("Refresh"), (b) -> this.refreshProjectFiles());

        details.add(
            this.selectedFileName,
            this.selectedFileInfo,
            this.selectedFileBadge,
            this.openProjectBtn.marginTop(8),
            this.openFolderBtn,
            this.refreshBtn
        );

        this.projectsView.add(this.searchList, details);
        this.content.add(this.projectsView);
    }

    private void setupTemplatesView()
    {
        this.templatesView = new UIElement();
        this.templatesView.relative(this.content).xy(6, 28).w(1F, -12).h(1F, -34);

        /* Card 1: Active in-game screen capture */
        UILabel liveTitle = UI.label(IKey.raw("Live In-Game Screen Capture")).background();
        UILabel liveDesc = UI.label(IKey.raw("Capture and clone any BBS screen or overlay behind this editor:"));

        UIButton liveBtn = new UIButton(IKey.raw("Capture Active In-Game UI"), (b) ->
        {
            this.close();
            UICreatorImporter.captureActiveUI(this.creator);
        });
        liveBtn.tooltip(IKey.raw("Inspect and clone whatever BBS UI is currently visible"));

        /* Card 2: Built-in templates */
        UILabel tmplTitle = UI.label(IKey.raw("Built-in BBS Templates")).background();
        tmplTitle.marginTop(10);
        UILabel tmplDesc = UI.label(IKey.raw("Pick a pre-configured BBS template to kickstart your layout:"));

        UIButton tmplMove = new UIButton(IKey.raw("Move Scene Dialog (3 Trackpads + Actions)"), (b) ->
        {
            this.close();
            UICreatorImporter.loadTemplate("dialog_move", this.creator);
        });

        UIButton tmplConfirm = new UIButton(IKey.raw("Confirmation Dialog (Prompt + OK / Cancel)"), (b) ->
        {
            this.close();
            UICreatorImporter.loadTemplate("dialog_confirm", this.creator);
        });

        UIButton tmplPrompt = new UIButton(IKey.raw("Name Prompt Dialog (Label + Textbox + Submit)"), (b) ->
        {
            this.close();
            UICreatorImporter.loadTemplate("dialog_prompt", this.creator);
        });

        UIButton tmplDash = new UIButton(IKey.raw("Dashboard Studio Layout (Navbar + Sidebar + Viewport)"), (b) ->
        {
            this.close();
            UICreatorImporter.loadTemplate("dashboard_layout", this.creator);
        });

        UIButton tmplSettings = new UIButton(IKey.raw("Settings Form (Toggles + Colors + Inputs)"), (b) ->
        {
            this.close();
            UICreatorImporter.loadTemplate("settings_form", this.creator);
        });

        UIScrollView scroll = UI.scrollView(6, 6,
            liveTitle,
            liveDesc,
            liveBtn,
            tmplTitle,
            tmplDesc,
            tmplMove,
            tmplConfirm,
            tmplPrompt,
            tmplDash,
            tmplSettings
        );
        scroll.relative(this.templatesView).xy(0, 0).w(1F).h(1F);

        this.templatesView.add(scroll);
        this.content.add(this.templatesView);
    }

    private void setupPasteView()
    {
        this.pasteView = new UIElement();
        this.pasteView.relative(this.content).xy(6, 28).w(1F, -12).h(1F, -34);

        UILabel pasteLabel = UI.label(IKey.raw("Paste BBS Java or JSON UI Code:"));

        this.pasteClipboardBtn = new UIButton(IKey.raw("Paste Clipboard"), (b) ->
        {
            String clip = Window.getClipboard();

            if (clip != null && !clip.isEmpty())
            {
                this.codeArea.setText(clip);
            }
        });

        this.clearCodeBtn = new UIButton(IKey.raw("Clear"), (b) -> this.codeArea.setText(""));

        UIElement topRow = UI.row(pasteLabel, this.pasteClipboardBtn, this.clearCodeBtn);
        topRow.relative(this.pasteView).xy(0, 0).w(1F).h(20);

        this.codeArea = new UITextarea<>(null).background();
        this.codeArea.relative(this.pasteView).xy(0, 24).w(1F).h(1F, -48);

        this.importCodeBtn = new UIButton(IKey.raw("Import Code Snippet"), (b) ->
        {
            String code = this.codeArea.getText();

            if (code != null && !code.trim().isEmpty())
            {
                boolean ok = UICreatorImporter.importContent(code, this.creator);

                if (ok)
                {
                    this.close();
                }
            }
        });
        this.importCodeBtn.relative(this.pasteView).x(0).y(1F, -20).w(1F).h(20);

        this.pasteView.add(topRow, this.codeArea, this.importCodeBtn);
        this.content.add(this.pasteView);
    }

    private void switchTab(int index)
    {
        this.activeTab = index;
        this.projectsView.setVisible(index == 0);
        this.templatesView.setVisible(index == 1);
        this.pasteView.setVisible(index == 2);
    }

    private void refreshProjectFiles()
    {
        File folder = new File(BBSMod.getGameFolder(), "bbs_export");
        List<File> files = new ArrayList<>();

        if (folder.exists() && folder.isDirectory())
        {
            File[] list = folder.listFiles();

            if (list != null)
            {
                for (File f : list)
                {
                    if (f.isFile() && (f.getName().endsWith(".java") || f.getName().endsWith(".json")))
                    {
                        files.add(f);
                    }
                }
            }
        }

        this.fileList.setList(files);

        if (!files.isEmpty())
        {
            this.fileList.setIndex(0);
            this.selectProjectFile(files.get(0));
        }
        else
        {
            this.selectProjectFile(null);
        }
    }

    private void selectProjectFile(File file)
    {
        this.selectedFile = file;

        if (file == null)
        {
            this.selectedFileName.label = IKey.raw("No file selected");
            this.selectedFileInfo.label = IKey.raw("");
            this.selectedFileBadge.label = IKey.raw("");
            this.openProjectBtn.setEnabled(false);

            return;
        }

        this.openProjectBtn.setEnabled(true);
        this.selectedFileName.label = IKey.raw(file.getName());

        long kb = Math.max(1, file.length() / 1024);
        this.selectedFileInfo.label = IKey.raw(kb + " KB");

        boolean hasMeta = hasMetadataCached(file);

        if (hasMeta)
        {
            this.selectedFileBadge.label = IKey.raw("[Lossless BBS Project]");
            this.selectedFileBadge.color(0xFF4ADE80, true);
        }
        else
        {
            this.selectedFileBadge.label = IKey.raw("[BBS Code Snippet]");
            this.selectedFileBadge.color(0xFF60A5FA, true);
        }
    }

    private void openCurrentSelectedFile()
    {
        if (this.selectedFile != null && this.selectedFile.exists())
        {
            boolean ok = UICreatorImporter.importFile(this.selectedFile, this.creator);

            if (ok)
            {
                this.close();
            }
        }
    }

    public static class UIProjectFileList extends UIList<File>
    {
        private final SimpleDateFormat dateFormat = new SimpleDateFormat("MM-dd HH:mm");
        public Runnable doubleClickCallback;
        private long lastClickTime;

        public UIProjectFileList(Consumer<List<File>> callback)
        {
            super(callback);

            this.scroll.scrollItemSize = 22;
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            boolean result = super.subMouseClicked(context);

            if (result && context.mouseButton == 0 && this.isSelected())
            {
                long now = System.currentTimeMillis();

                if (now - this.lastClickTime < 300)
                {
                    if (this.doubleClickCallback != null)
                    {
                        this.doubleClickCallback.run();
                    }
                }

                this.lastClickTime = now;
            }

            return result;
        }

        @Override
        protected boolean sortElements()
        {
            this.list.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));

            return true;
        }

        @Override
        protected String elementToString(UIContext context, int i, File file)
        {
            return file.getName();
        }

        @Override
        protected void renderElementPart(UIContext context, File file, int i, int x, int y, boolean hover, boolean selected)
        {
            boolean hasMeta = hasMetadataCached(file);
            Icon icon = hasMeta ? Icons.SAVED : Icons.CODE;
            int iconColor = hasMeta ? 0xFF4ADE80 : 0xFF60A5FA;

            context.batcher.icon(icon, iconColor, x + 3, y + 3);

            int textX = x + 22;
            String name = file.getName();
            int color = selected ? BBSSettings.primaryColor.get() : (hover ? Colors.WHITE : Colors.LIGHTEST_GRAY);

            context.batcher.textShadow(name, textX, y + 4, color);

            String dateStr = this.dateFormat.format(new Date(file.lastModified()));
            int dateW = context.batcher.getFont().getWidth(dateStr);

            context.batcher.text(dateStr, x + this.area.w - dateW - 6, y + 5, 0x88FFFFFF);
        }
    }
}
