package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;

/**
 * UICreatorToolbar — Sleek top horizontal tool ribbon.
 *
 * <p>Provides quick-insert dropdowns, alignment tools, layer ordering,
 * grouping, and canvas navigation controls, replacing the old fixed palette.</p>
 */
public class UICreatorToolbar extends UIElement
{
    private final UICreatorPanel creator;

    private UIIcon selectTool;
    private UIIcon panTool;

    public UICreatorToolbar(UICreatorPanel creator)
    {
        super();

        this.creator = creator;
        this.setupToolbar();
    }

    private void setupToolbar()
    {
        int x = 6;
        int btnW = 20;
        int btnH = 20;
        int y = 3;

        /* 1. Selection & Pan Modes */
        this.selectTool = new UIIcon(Icons.POINTER, (b) ->
        {
            this.creator.canvas.setPanMode(false);
            this.updateToolHighlights(false);
        });
        this.selectTool.tooltip(UIKeys.SELECTION_VIEW_MODE);
        this.selectTool.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(this.selectTool);
        x += btnW + 2;

        this.panTool = new UIIcon(Icons.ALL_DIRECTIONS, (b) ->
        {
            this.creator.canvas.setPanMode(true);
            this.updateToolHighlights(true);
        });
        this.panTool.tooltip(UIKeys.CAMERA_EDITOR_KEYS_MODES_FLIGHT);
        this.panTool.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(this.panTool);
        x += btnW + 6;

        x = this.addSeparator(x, y, btnH);

        /* 2. Quick Insert Buttons with Dropdown Context Menus */
        UIIcon addShape = new UIIcon(Icons.SHAPES, (b) -> this.openShapeMenu());
        addShape.tooltip(UIKeys.UI_CREATOR_SHAPE);
        addShape.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(addShape);
        x += btnW + 2;

        UIIcon addText = new UIIcon(Icons.FONT, (b) -> this.openTextMenu());
        addText.tooltip(UIKeys.UI_CREATOR_LABEL);
        addText.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(addText);
        x += btnW + 2;

        UIIcon addButton = new UIIcon(Icons.SAVED, (b) -> this.openButtonMenu());
        addButton.tooltip(UIKeys.UI_CREATOR_BUTTON);
        addButton.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(addButton);
        x += btnW + 2;

        UIIcon addInput = new UIIcon(Icons.EDIT, (b) -> this.openInputMenu());
        addInput.tooltip(UIKeys.UI_CREATOR_INPUTS);
        addInput.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(addInput);
        x += btnW + 2;

        UIIcon addContainer = new UIIcon(Icons.FOLDER, (b) -> this.openContainerMenu());
        addContainer.tooltip(UIKeys.UI_CREATOR_CONTAINER);
        addContainer.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(addContainer);
        x += btnW + 2;

        UIIcon addTemplate = new UIIcon(Icons.MORE, (b) -> this.openTemplateMenu());
        addTemplate.tooltip(UIKeys.UI_CREATOR_TEMPLATES_CAPTURE);
        addTemplate.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(addTemplate);
        x += btnW + 6;

        x = this.addSeparator(x, y, btnH);

        /* 3. Quick Alignment Strip */
        UIIcon alignL = new UIIcon(Icons.MOVE_LEFT, (b) -> this.align(0));
        alignL.tooltip(UIKeys.GIZMO_ALIGN_LEFT);
        alignL.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(alignL);
        x += btnW + 2;

        UIIcon alignCH = new UIIcon(Icons.HORIZONTAL, (b) -> this.align(1));
        alignCH.tooltip(UIKeys.GIZMO_ALIGN_HORIZONTAL);
        alignCH.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(alignCH);
        x += btnW + 2;

        UIIcon alignR = new UIIcon(Icons.MOVE_RIGHT, (b) -> this.align(2));
        alignR.tooltip(UIKeys.GIZMO_ALIGN_RIGHT);
        alignR.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(alignR);
        x += btnW + 2;

        UIIcon alignT = new UIIcon(Icons.MOVE_UP, (b) -> this.align(3));
        alignT.tooltip(UIKeys.GIZMO_ALIGN_TOP);
        alignT.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(alignT);
        x += btnW + 2;

        UIIcon alignCV = new UIIcon(Icons.VERTICAL, (b) -> this.align(4));
        alignCV.tooltip(UIKeys.GIZMO_ALIGN_VERTICAL);
        alignCV.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(alignCV);
        x += btnW + 2;

        UIIcon alignB = new UIIcon(Icons.MOVE_DOWN, (b) -> this.align(5));
        alignB.tooltip(UIKeys.GIZMO_ALIGN_BOTTOM);
        alignB.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(alignB);
        x += btnW + 2;

        UIIcon distH = new UIIcon(Icons.ARROW_LEFT, (b) ->
        {
            this.creator.saveHistoryState();
            UICreatorOperations.distributeH(new ArrayList<>(this.creator.canvas.getMultiSelection()));
            this.creator.canvas.resize();
        });
        distH.tooltip(UIKeys.GIZMO_SNAP_THIRDS);
        distH.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(distH);
        x += btnW + 2;

        UIIcon distV = new UIIcon(Icons.ARROW_DOWN, (b) ->
        {
            this.creator.saveHistoryState();
            UICreatorOperations.distributeV(new ArrayList<>(this.creator.canvas.getMultiSelection()));
            this.creator.canvas.resize();
        });
        distV.tooltip(UIKeys.GIZMO_SNAP_EDGES);
        distV.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(distV);
        x += btnW + 6;

        x = this.addSeparator(x, y, btnH);

        /* 4. Layer Ordering & Grouping */
        UIIcon bringFront = new UIIcon(Icons.SHIFT_FORWARD, (b) ->
        {
            UIElement sel = this.creator.canvas.getSelectedElement();
            if (sel != null)
            {
                this.creator.saveHistoryState();
                UICreatorOperations.bringToFront(sel, sel.hasParent() ? sel.getParent() : this.creator.canvas.content);
                this.creator.refreshHierarchy();
            }
        });
        bringFront.tooltip(UIKeys.GENERAL_PRESETS);
        bringFront.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(bringFront);
        x += btnW + 2;

        UIIcon sendBack = new UIIcon(Icons.SHIFT_BACKWARD, (b) ->
        {
            UIElement sel = this.creator.canvas.getSelectedElement();
            if (sel != null)
            {
                this.creator.saveHistoryState();
                UICreatorOperations.sendToBack(sel, sel.hasParent() ? sel.getParent() : this.creator.canvas.content);
                this.creator.refreshHierarchy();
            }
        });
        sendBack.tooltip(UIKeys.GENERAL_PRESETS);
        sendBack.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(sendBack);
        x += btnW + 2;

        UIIcon group = new UIIcon(Icons.SHAPES, (b) -> this.creator.groupSelected());
        group.tooltip(UIKeys.UI_CREATOR_GROUP_SELECTION_INTO_CONTAINER_CTRL_G);
        group.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(group);
        x += btnW + 2;

        UIIcon ungroup = new UIIcon(Icons.MAXIMIZE, (b) ->
        {
            UIElement sel = this.creator.canvas.getSelectedElement();
            if (sel instanceof UICreatorContainer ctn)
            {
                this.creator.saveHistoryState();
                UICreatorOperations.ungroupContainer(ctn, ctn.hasParent() ? ctn.getParent() : this.creator.canvas.content);
                this.creator.canvas.select(null);
                this.creator.refreshHierarchy();
            }
        });
        ungroup.tooltip(UIKeys.UI_CREATOR_CLEAR);
        ungroup.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(ungroup);
        x += btnW + 6;

        x = this.addSeparator(x, y, btnH);

        /* 5. Canvas Zoom Controls */
        UIIcon zoomIn = new UIIcon(Icons.MAXIMIZE, (b) -> this.creator.canvas.zoomIn());
        zoomIn.tooltip(UIKeys.UI_CREATOR_GRID_5PX);
        zoomIn.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(zoomIn);
        x += btnW + 2;

        UIIcon zoomOut = new UIIcon(Icons.MINIMIZE, (b) -> this.creator.canvas.zoomOut());
        zoomOut.tooltip(UIKeys.UI_CREATOR_GRID_20PX);
        zoomOut.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(zoomOut);
        x += btnW + 2;

        UIIcon zoomReset = new UIIcon(Icons.FULLSCREEN, (b) -> this.creator.canvas.resetView());
        zoomReset.tooltip(UIKeys.UI_CREATOR_RESET_VIEW_100_ZOOM_CENTER);
        zoomReset.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(zoomReset);
        x += btnW + 2;

        UIIcon fitAll = new UIIcon(Icons.BLOCK, (b) -> this.creator.canvas.fitAll());
        fitAll.tooltip(UIKeys.UI_CREATOR_FILL_PARENT);
        fitAll.relative(this).x(x).y(y).wh(btnW, btnH);
        this.add(fitAll);
    }

    private int addSeparator(int x, int y, int h)
    {
        UIElement sep = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                context.batcher.box(this.area.x, this.area.y + 2, this.area.x + 1, this.area.ey() - 2, 0x33FFFFFF);
            }
        };
        sep.relative(this).x(x).y(y).wh(1, h);
        this.add(sep);

        return x + 7;
    }

    private void updateToolHighlights(boolean pan)
    {
        /* Primary highlight on active mode icon */
    }

    private void align(int type)
    {
        UIElement sel = this.creator.canvas.getSelectedElement();
        if (sel == null) return;

        UIElement parent = sel.hasParent() ? sel.getParent() : this.creator.canvas.content;
        this.creator.saveHistoryState();

        if (type == 0) UICreatorOperations.alignLeft(sel, parent);
        else if (type == 1) UICreatorOperations.alignCenterH(sel, parent);
        else if (type == 2) UICreatorOperations.alignRight(sel, parent);
        else if (type == 3) UICreatorOperations.alignTop(sel, parent);
        else if (type == 4) UICreatorOperations.alignCenterV(sel, parent);
        else if (type == 5) UICreatorOperations.alignBottom(sel, parent);

        this.creator.canvas.resize();
        this.creator.properties.syncFromTarget();
    }

    /* Submenus for Quick Insert */

    private void openShapeMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            menu.action(Icons.SQUARE, UIKeys.UI_CREATOR_SOLID_RECTANGLE, () -> this.creator.spawnElement(new UICreatorShape(0)));
            menu.action(Icons.OUTLINE, UIKeys.UI_CREATOR_OUTLINE_FRAME, () -> this.creator.spawnElement(new UICreatorShape(1)));
            menu.action(Icons.CIRCLE, UIKeys.UI_CREATOR_SURFACE_BOX, () -> this.creator.spawnElement(new UICreatorShape(2)));
            menu.action(Icons.HORIZONTAL, UIKeys.UI_CREATOR_HORIZONTAL_GRADIENT, () -> this.creator.spawnElement(new UICreatorShape(3)));
            menu.action(Icons.VERTICAL, UIKeys.UI_CREATOR_VERTICAL_GRADIENT, () -> this.creator.spawnElement(new UICreatorShape(4)));
            menu.action(Icons.LINE, UIKeys.UI_CREATOR_SEPARATOR_LINE, () -> this.creator.spawnElement(new UICreatorShape(5)));
            menu.action(Icons.DROP, UIKeys.UI_CREATOR_DROP_SHADOW, () -> this.creator.spawnElement(new UICreatorShape(6)));
            menu.action(Icons.IMAGE, UIKeys.UI_CREATOR_IMAGE, () -> this.creator.spawnElement(new UICreatorImage(Link.assets("textures/icons.png"))));
        });
    }

    private void openTextMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            menu.action(Icons.FONT, UIKeys.UI_CREATOR_LABEL, () ->
            {
                UILabel label = UI.label(UIKeys.UI_CREATOR_LABEL_TEXT);
                label.wh(80, 14);
                this.creator.spawnElement(label);
            });
            menu.action(Icons.MORE, UIKeys.UI_CREATOR_WRAPPED_TEXT, () ->
            {
                UIText text = new UIText();
                text.text(UIKeys.UI_CREATOR_MULTI_LINE_WRAPPED_DESCRIPTION_TEXT);
                text.wh(140, 36);
                this.creator.spawnElement(text);
            });
        });
    }

    private void openButtonMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            menu.action(Icons.SAVED, UIKeys.UI_CREATOR_BUTTON, () ->
            {
                UIButton btn = new UIButton(UIKeys.UI_CREATOR_CLICK_ME, null);
                btn.wh(80, 20);
                this.creator.spawnElement(btn);
            });
            menu.action(Icons.GEAR, UIKeys.UI_CREATOR_ICON_BUTTON, () ->
            {
                UIIcon icon = new UIIcon(Icons.GEAR, null);
                icon.wh(20, 20);
                this.creator.spawnElement(icon);
            });
            menu.action(Icons.CHECKMARK, UIKeys.UI_CREATOR_TOGGLE, () ->
            {
                UIToggle toggle = new UIToggle(UIKeys.UI_CREATOR_OPTION, null);
                toggle.wh(80, 20);
                this.creator.spawnElement(toggle);
            });
            menu.action(Icons.REFRESH, UIKeys.UI_CREATOR_CIRCULATE, () ->
            {
                UICirculate circ = new UICirculate(null);
                circ.addLabel(UIKeys.UI_CREATOR_MODE_A);
                circ.addLabel(UIKeys.UI_CREATOR_MODE_B);
                circ.wh(80, 20);
                this.creator.spawnElement(circ);
            });
        });
    }

    private void openInputMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            menu.action(Icons.EDIT, UIKeys.UI_CREATOR_TEXTBOX, () ->
            {
                UITextbox tb = new UITextbox(null);
                tb.setText(UIKeys.UI_CREATOR_TEXT_FIELD.get());
                tb.wh(100, 20);
                this.creator.spawnElement(tb);
            });
            menu.action(Icons.PROPERTIES, UIKeys.UI_CREATOR_TRACKPAD, () ->
            {
                UITrackpad tp = new UITrackpad(null);
                tp.setValue(10);
                tp.wh(80, 20);
                this.creator.spawnElement(tp);
            });
            menu.action(Icons.COLOR, UIKeys.UI_CREATOR_COLOR_PICKER, () ->
            {
                UIColor clr = new UIColor(null).withAlpha();
                clr.setColor(0xFFFF5555);
                clr.wh(60, 20);
                this.creator.spawnElement(clr);
            });
        });
    }

    private void openContainerMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            menu.action(Icons.FOLDER, UIKeys.UI_CREATOR_CONTAINER, () ->
            {
                UICreatorContainer ctn = new UICreatorContainer();
                ctn.wh(180, 100);
                this.creator.spawnElement(ctn);
            });
            menu.action(Icons.HORIZONTAL, UIKeys.UI_CREATOR_LAYOUT_ROW, () ->
            {
                UICreatorContainer ctn = new UICreatorContainer();
                ctn.layoutMode = 1;
                ctn.wh(200, 40);
                this.creator.spawnElement(ctn);
            });
            menu.action(Icons.VERTICAL, UIKeys.UI_CREATOR_LAYOUT_COLUMN, () ->
            {
                UICreatorContainer ctn = new UICreatorContainer();
                ctn.layoutMode = 2;
                ctn.wh(120, 150);
                this.creator.spawnElement(ctn);
            });
        });
    }

    private void openTemplateMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            menu.action(Icons.EXCLAMATION, UIKeys.UI_CREATOR_CONFIRMATION, () -> this.creator.spawnElement(UICreatorTemplates.createConfirmDialog()));
            menu.action(Icons.SETTINGS, UIKeys.UI_CREATOR_SETTINGS_VIEW, () -> this.creator.spawnElement(UICreatorTemplates.createSettingsRow()));
            menu.action(Icons.LAYOUT, UIKeys.UI_CREATOR_NAVBAR, () -> this.creator.spawnElement(UICreatorTemplates.createHeaderBar()));
            menu.action(Icons.IMAGE, UIKeys.UI_CREATOR_NEW_ITEM, () -> this.creator.spawnElement(UICreatorTemplates.createCardView()));
            menu.action(Icons.SEARCH, UIKeys.GENERAL_SEARCH, () -> this.creator.spawnElement(UICreatorTemplates.createSearchBox()));
        });
    }

    @Override
    public void render(UIContext context)
    {
        Area a = this.area;
        context.batcher.box(a.x, a.y, a.ex(), a.ey(), BBSSettings.surfaceRecessed());
        context.batcher.box(a.x, a.ey() - 1, a.ex(), a.ey(), BBSSettings.surfaceOutline());

        super.render(context);
    }
}
