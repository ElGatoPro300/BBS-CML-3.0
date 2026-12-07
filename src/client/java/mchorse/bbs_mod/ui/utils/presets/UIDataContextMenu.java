package mchorse.bbs_mod.ui.utils.presets;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.PoseManager;
import mchorse.bbs_mod.utils.pose.PosePresetUtils;
import mchorse.bbs_mod.utils.presets.DataManager;

import java.util.function.Consumer;
import java.util.function.Supplier;

public class UIDataContextMenu extends UIContextMenu
{
    public UIElement row;
    public UIIcon copy;
    public UIIcon paste;
    public UIIcon reset;
    public UIIcon save;

    public UISearchList<String> entries;

    private DataManager manager;
    private String group;
    private MapType data;
    private Supplier<MapType> supplier;
    private Consumer<MapType> callback;
    private String copyGroup = "_CopyPose";

    public UIDataContextMenu(DataManager manager, String group, Supplier<MapType> supplier, Consumer<MapType> callback)
    {
        this.manager = manager;
        this.group = group;
        this.supplier = supplier;
        this.callback = callback;
        this.data = this.manager.getData(group);

        this.copy = new UIIcon(Icons.COPY, (b) -> Window.setClipboard(this.supplier.get(), this.copyGroup));
        this.copy.tooltip(UIKeys.POSE_CONTEXT_COPY);
        this.paste = new UIIcon(Icons.PASTE, (b) ->
        {
            MapType data = Window.getClipboardMap(this.copyGroup);

            if (data != null)
            {
                this.send(data);
            }
        });
        this.paste.tooltip(UIKeys.POSE_CONTEXT_PASTE);
        this.reset = new UIIcon(Icons.REFRESH, (b) -> this.send(new MapType()));
        this.reset.tooltip(UIKeys.POSE_CONTEXT_RESET);
        this.save = new UIIcon(Icons.SAVED, (b) ->
        {
            String name = this.entries.search.getText();

            if (!name.isEmpty())
            {
                this.manager.saveData(this.group, name, this.supplier.get());

                this.data = this.manager.getData(group);

                this.fillPoses();
                this.entries.search.setText("");
            }
        });
        this.save.tooltip(UIKeys.POSE_CONTEXT_SAVE);

        this.entries = new UISearchList<>(new UIStringList((l) -> this.send(this.data.getMap(l.get(0)))));
        this.entries.search.filename();
        this.entries.search.placeholder(UIKeys.POSE_CONTEXT_NAME);
        this.entries.list.context((menu) ->
        {
            String selected = this.entries.list.getCurrentFirst();

            if (selected == null || selected.isEmpty())
            {
                return;
            }

            menu.action(Icons.EDIT, UIKeys.GENERAL_RENAME, () -> this.promptRename(selected));
            menu.action(Icons.TRASH, UIKeys.GENERAL_REMOVE, Colors.NEGATIVE, () -> this.promptDelete(selected));
        });

        this.row = UI.row(this.copy, this.paste, this.reset, this.save);

        this.row.relative(this).xy(5, 5).w(1F, -10).h(20);
        this.entries.relative(this).xy(5, 25).w(1F, -10).hTo(this.area, 1F, -5);

        this.add(this.row);
        this.add(this.entries);

        this.fillPoses();
    }

    public UIDataContextMenu tooltips(String copyGroup, IKey copy, IKey paste, IKey reset, IKey save, IKey name)
    {
        this.copyGroup = copyGroup;
        this.copy.tooltip(copy);
        this.paste.tooltip(paste);
        this.reset.tooltip(reset);
        this.save.tooltip(save);
        this.entries.search.placeholder(name);

        return this;
    }

    private void send(MapType map)
    {
        if (this.callback != null)
        {
            this.callback.accept(map);
        }
    }

    private void fillPoses()
    {
        this.entries.list.clear();
        this.entries.list.add(this.data.keys());
        this.entries.list.sort();
    }

    private void promptRename(String oldName)
    {
        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            UIKeys.OVERLAYS_POSES_RENAME_TITLE,
            UIKeys.OVERLAYS_POSES_RENAME_DESCRIPTION.format(oldName),
            (str) ->
            {
                String newName = str == null ? "" : str.trim();

                if (!newName.isEmpty() && this.manager.renameData(this.group, oldName, newName))
                {
                    if (this.manager == PoseManager.INSTANCE)
                    {
                        PosePresetUtils.renameFavorite(BBSSettings.favoritePoses, this.group, oldName, newName);
                    }

                    this.data = this.manager.getData(this.group);
                    this.fillPoses();
                }
            }
        );

        panel.text.filename();
        panel.text.setText(oldName);
        UIOverlay.addOverlay(context, panel);
    }

    private void promptDelete(String name)
    {
        UIContext context = this.getContext();

        if (context == null)
        {
            return;
        }

        UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(
            UIKeys.OVERLAYS_POSES_DELETE_TITLE,
            UIKeys.OVERLAYS_POSES_DELETE_DESCRIPTION.format(name),
            (confirm) ->
            {
                if (confirm && this.manager.deleteData(this.group, name))
                {
                    if (this.manager == PoseManager.INSTANCE)
                    {
                        PosePresetUtils.removeFavorite(BBSSettings.favoritePoses, this.group, name);
                    }

                    this.data = this.manager.getData(this.group);
                    this.fillPoses();
                }
            }
        );

        UIOverlay.addOverlay(context, panel);
    }

    @Override
    public boolean isEmpty()
    {
        return false;
    }

    @Override
    public void setMouse(UIContext context)
    {
        /* Padding from both side + 4 icon 20px + 3 margin 5px */
        int size = this.row.getChildren().size();

        int i = size * 20 + (size - 1) * 5;

        this.xy(context.mouseX(), context.mouseY()).w(10 + i).h(10 + 40 + UIStringList.DEFAULT_HEIGHT * 12).bounds(context.menu.overlay, 5);
    }
}
