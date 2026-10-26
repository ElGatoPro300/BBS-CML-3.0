package mchorse.bbs_mod.ui.utils.presets;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.framework.tooltips.ITooltip;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.presets.PresetManager;

import net.minecraft.util.Util;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class UIPresetsOverlayPanel extends UIListOverlayPanel
{

    private String cwd = "";
    private final UICopyPasteController controller;
    private final int mouseX;
    private final int mouseY;
    private final Map<String, CompletableFuture<MapType>> previewData = new HashMap<>();
    private final Map<String, ITooltip> previews = new HashMap<>();

    public UIPresetsOverlayPanel(UICopyPasteController controller, int mouseX, int mouseY)
    {
        super(UIKeys.PRESETS_TITLE, null);

        this.controller = controller;
        this.mouseX = mouseX;
        this.mouseY = mouseY;

        this.callback = (l) ->
        {
            String pick = l.get(0);

            if ("..".equals(pick))
            {
                this.goUp();
                this.refreshList();

                return;
            }

            if (pick.endsWith("/"))
            {
                String name = pick.substring(0, pick.length() - 1);
                this.cwd = PresetManager.joinRelative(this.cwd, name);
                this.refreshList();

                return;
            }

            String id = PresetManager.joinRelative(this.cwd, pick);
            MapType load = this.controller.manager.load(id);

            if (load != null)
            {
                this.controller.getConsumer().paste(load, this.mouseX, this.mouseY);
                this.close();
            }
        };

        this.refreshList();

        UIIcon save = new UIIcon(Icons.SAVED, (b) ->
        {
            MapType type = this.controller.getSupplier().get();

            if (type != null)
            {
                UIPromptOverlayPanel pane = new UIPromptOverlayPanel(UIKeys.PRESETS_SAVE_TITLE, UIKeys.PRESETS_SAVE_DESCRIPTION, (t) ->
                {
                    this.controller.manager.save(t, type);
                    this.refreshList();
                });

                pane.text.filename();
                UIOverlay.addOverlay(this.getContext(), pane);
            }
        });

        save.setEnabled(controller.canCopy());

        UIIcon folder = new UIIcon(Icons.FOLDER, (b) ->
        {
            UIUtils.openFolder(this.controller.manager.getFolder());
        });

        save.tooltip(UIKeys.PRESETS_SAVE, Direction.LEFT);
        folder.tooltip(UIKeys.PRESETS_OPEN, Direction.LEFT);
        this.icons.add(save, folder);
    }

    private void goUp()
    {
        if (this.cwd.isEmpty())
        {
            return;
        }

        int i = this.cwd.lastIndexOf('/');
        this.cwd = i < 0 ? "" : this.cwd.substring(0, i);
    }

    private void refreshList()
    {
        this.previewData.clear();
        this.previews.clear();
        this.list.list.tooltip((ITooltip) null);
        this.list.list.clear();
        this.addValues(this.controller.manager.listDirectory(this.cwd));
    }

    @Override
    public void render(UIContext context)
    {
        this.list.list.tooltip(this.hoverPreview(context));
        super.render(context);
    }

    private ITooltip hoverPreview(UIContext context)
    {
        if (this.controller.getPreview() == null || (this.list.list.scroll.hasScrollbar()
            && this.list.list.scroll.getScrollArea().isInside(context)))
        {
            return null;
        }

        int index = this.list.list.getHoveredIndex(context);
        List<String> visible = this.list.list.getVisibleList();
        if (index < 0 || index >= visible.size())
        {
            return null;
        }

        String name = visible.get(index);
        if (name.equals("..") || name.endsWith("/"))
        {
            return null;
        }

        String id = PresetManager.joinRelative(this.cwd, name);
        CompletableFuture<MapType> future = this.previewData.computeIfAbsent(id, key ->
            CompletableFuture.supplyAsync(() -> this.controller.manager.load(key), Util.getIoWorkerExecutor())
                .exceptionally(error -> null));

        if (!future.isDone())
        {
            return null;
        }

        MapType data = future.getNow(null);
        return data == null ? null : this.previews.computeIfAbsent(id,
            key -> this.controller.getPreview().apply(name, data));
    }
}
