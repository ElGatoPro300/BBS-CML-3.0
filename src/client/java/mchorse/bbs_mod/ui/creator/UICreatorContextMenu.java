package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.context.UISubmenuAction;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.List;

/**
 * Context menu factory for UI Creator canvas and elements.
 * Built with cascading submenus matching UIPlacementGizmo2DContextMenu in film.
 */
public class UICreatorContextMenu
{
    /**
     * Opens right-click context menu for an element or multi-selection.
     */
    public static void openElement(UIContext context, UICreatorCanvas canvas, UIElement hit, int localX, int localY)
    {
        Area mouseArea = new Area(context.mouseX, context.mouseY, 0, 0);
        UIDropdown.UIDropdownList rootList = new UIDropdown.UIDropdownList(mouseArea, true);
        ContextMenuManager manager = new ContextMenuManager().custom(rootList);

        UIElement parent = hit.hasParent() ? hit.getParent() : canvas.getContent();

        /* Submenu 1: Anchor Point (9-slice presets + Fill Parent) */
        manager.action(new UISubmenuAction(rootList, Icons.MOVE_TO, UIKeys.GIZMO_MENU_ANCHOR, (sub) ->
        {
            sub.action(Icons.ARROW_LEFT, UIKeys.GIZMO_ANCHOR_TOP_LEFT, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.anchor(hit, parent, 0, 0);
                canvas.notifyChanged();
                canvas.resize();
            });
            sub.action(Icons.ARROW_UP, UIKeys.GIZMO_ANCHOR_TOP_CENTER, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.anchor(hit, parent, 1, 0);
                canvas.notifyChanged();
                canvas.resize();
            });
            sub.action(Icons.ARROW_RIGHT, UIKeys.GIZMO_ANCHOR_TOP_RIGHT, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.anchor(hit, parent, 2, 0);
                canvas.notifyChanged();
                canvas.resize();
            });
            sub.action(Icons.MOVE_LEFT, UIKeys.GIZMO_ANCHOR_CENTER_LEFT, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.anchor(hit, parent, 0, 1);
                canvas.notifyChanged();
                canvas.resize();
            });
            sub.action(Icons.ALL_DIRECTIONS, UIKeys.GIZMO_ANCHOR_CENTER, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.anchor(hit, parent, 1, 1);
                canvas.notifyChanged();
                canvas.resize();
            });
            sub.action(Icons.MOVE_RIGHT, UIKeys.GIZMO_ANCHOR_CENTER_RIGHT, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.anchor(hit, parent, 2, 1);
                canvas.notifyChanged();
                canvas.resize();
            });
            sub.action(Icons.MOVE_DOWN, UIKeys.GIZMO_ANCHOR_BOTTOM_LEFT, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.anchor(hit, parent, 0, 2);
                canvas.notifyChanged();
                canvas.resize();
            });
            sub.action(Icons.ARROW_DOWN, UIKeys.GIZMO_ANCHOR_BOTTOM_CENTER, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.anchor(hit, parent, 1, 2);
                canvas.notifyChanged();
                canvas.resize();
            });
            sub.action(Icons.SHIFT_TO, UIKeys.GIZMO_ANCHOR_BOTTOM_RIGHT, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.anchor(hit, parent, 2, 2);
                canvas.notifyChanged();
                canvas.resize();
            });
            sub.action(Icons.FULLSCREEN, UIKeys.UI_CREATOR_FILL_PARENT, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.alignFill(hit, parent);
                canvas.notifyChanged();
                canvas.resize();
            });
        }));

        /* Submenu 2: Alignment */
        manager.action(new UISubmenuAction(rootList, Icons.ALL_DIRECTIONS, UIKeys.GIZMO_MENU_ALIGN, (sub) ->
        {
            sub.action(Icons.MOVE_LEFT, UIKeys.GIZMO_ALIGN_LEFT, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.alignLeft(hit, parent);
                canvas.notifyChanged();
                canvas.resize();
            });
            sub.action(Icons.HORIZONTAL, UIKeys.GIZMO_ALIGN_HORIZONTAL, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.alignCenterH(hit, parent);
                canvas.notifyChanged();
                canvas.resize();
            });
            sub.action(Icons.MOVE_RIGHT, UIKeys.GIZMO_ALIGN_RIGHT, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.alignRight(hit, parent);
                canvas.notifyChanged();
                canvas.resize();
            });
            sub.action(Icons.ARROW_UP, UIKeys.GIZMO_ALIGN_TOP, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.alignTop(hit, parent);
                canvas.notifyChanged();
                canvas.resize();
            });
            sub.action(Icons.VERTICAL, UIKeys.GIZMO_ALIGN_VERTICAL, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.alignCenterV(hit, parent);
                canvas.notifyChanged();
                canvas.resize();
            });
            sub.action(Icons.ARROW_DOWN, UIKeys.GIZMO_ALIGN_BOTTOM, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.alignBottom(hit, parent);
                canvas.notifyChanged();
                canvas.resize();
            });
            sub.action(Icons.ALL_DIRECTIONS, UIKeys.GIZMO_ALIGN_BOTH, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.alignCenterBoth(hit, parent);
                canvas.notifyChanged();
                canvas.resize();
            });
        }));

        /* Submenu 3: Snapping */
        manager.action(new UISubmenuAction(rootList, Icons.PROPERTIES, UIKeys.GIZMO_MENU_SNAPPING, (sub) ->
        {
            sub.action(Icons.PROPERTIES, UIKeys.UI_CREATOR_SNAP_TO_GRID, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.snapToGrid(hit, parent, canvas.getGridSize());
                canvas.notifyChanged();
                canvas.resize();
            });
        }));

        /* Submenu 4: Layering & Order */
        manager.action(new UISubmenuAction(rootList, Icons.MORE, UIKeys.UI_CREATOR_ORDER, (sub) ->
        {
            sub.action(Icons.SHIFT_FORWARD, UIKeys.UI_CREATOR_BRING_TO_FRONT, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.bringToFront(hit, parent);
                canvas.notifyChanged();
            });
            sub.action(Icons.MOVE_UP, UIKeys.UI_CREATOR_BRING_FORWARD, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.bringForward(hit, parent);
                canvas.notifyChanged();
            });
            sub.action(Icons.MOVE_DOWN, UIKeys.UI_CREATOR_SEND_BACKWARD, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.sendBackward(hit, parent);
                canvas.notifyChanged();
            });
            sub.action(Icons.SHIFT_BACKWARD, UIKeys.UI_CREATOR_SEND_TO_BACK, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.sendToBack(hit, parent);
                canvas.notifyChanged();
            });
        }));

        /* Submenu 5: Add Element */
        UIElement spawnTarget = hit instanceof UICreatorContainer ctn ? ctn : parent;
        buildAddElementSubmenu(rootList, manager, canvas, spawnTarget, localX, localY);

        /* Grouping Actions */
        if (canvas.getMultiSelection().size() > 1)
        {
            manager.action(Icons.SHAPES, UIKeys.UI_CREATOR_GROUP_SELECTION_INTO_CONTAINER_CTRL_G, () ->
            {
                canvas.notifyModified();
                UICreatorContainer c = UICreatorOperations.groupIntoContainer(canvas.getMultiSelection(), canvas.getContent());
                if (c != null)
                {
                    canvas.select(c);
                }
                canvas.notifyChanged();
            });
        }

        if (hit instanceof UICreatorContainer ctn)
        {
            manager.action(Icons.MAXIMIZE, UIKeys.UI_CREATOR_UNGROUP, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.ungroupContainer(ctn, canvas.getContent());
                canvas.select(null);
                canvas.notifyChanged();
            });

            manager.action(Icons.MINIMIZE, UIKeys.UI_CREATOR_PACK_CONTAINER, () ->
            {
                canvas.notifyModified();
                UICreatorOperations.packContainer(ctn);
                canvas.notifyChanged();
                canvas.resize();
            });
        }

        /* Direct Clipboard Actions */
        manager.action(Icons.CUT, UIKeys.CAMERA_TIMELINE_CONTEXT_CUT, () ->
        {
            canvas.notifyModified();
            UICreatorOperations.copyElements(canvas.getMultiSelection());
            canvas.deleteSelectedElements();
        });

        manager.action(Icons.COPY, UIKeys.GENERAL_COPY, () ->
        {
            UICreatorOperations.copyElements(canvas.getMultiSelection());
        });

        if (UICreatorOperations.hasClipboard())
        {
            manager.action(Icons.PASTE, UIKeys.GENERAL_PASTE, () ->
            {
                canvas.notifyModified();
                UIElement pasteParent = hit instanceof UICreatorContainer ctn ? ctn : canvas.getContent();
                List<UIElement> pasted = UICreatorOperations.pasteElements(pasteParent, localX, localY);
                if (!pasted.isEmpty())
                {
                    canvas.select(pasted.get(0));
                }
                canvas.notifyChanged();
            });
        }

        manager.action(Icons.DUPE, UIKeys.GENERAL_DUPE, () ->
        {
            canvas.notifyModified();
            List<UIElement> dupes = UICreatorOperations.duplicateElements(canvas.getMultiSelection(), canvas.getContent());
            if (!dupes.isEmpty())
            {
                canvas.select(dupes.get(0));
            }
            canvas.notifyChanged();
        });

        manager.action(Icons.REMOVE, UIKeys.GENERAL_REMOVE, canvas::deleteSelectedElements);

        context.setContextMenu(manager.create());
    }

    /**
     * Opens right-click context menu for empty canvas.
     */
    public static void openCanvas(UIContext context, UICreatorCanvas canvas, int localX, int localY)
    {
        Area mouseArea = new Area(context.mouseX, context.mouseY, 0, 0);
        UIDropdown.UIDropdownList rootList = new UIDropdown.UIDropdownList(mouseArea, true);
        ContextMenuManager manager = new ContextMenuManager().custom(rootList);

        /* Submenu: Add Element */
        buildAddElementSubmenu(rootList, manager, canvas, canvas.getContent(), localX, localY);

        /* Clipboard Paste at Cursor */
        if (UICreatorOperations.hasClipboard())
        {
            manager.action(Icons.PASTE, UIKeys.GENERAL_PASTE, () ->
            {
                canvas.notifyModified();
                List<UIElement> pasted = UICreatorOperations.pasteElements(canvas.getContent(), localX, localY);
                if (!pasted.isEmpty())
                {
                    canvas.select(pasted.get(0));
                }
                canvas.notifyChanged();
            });
        }

        manager.action(Icons.ALL_DIRECTIONS, UIKeys.UI_CREATOR_SELECT_ALL, canvas::selectAll);
        manager.action(Icons.FULLSCREEN, UIKeys.UI_CREATOR_RESET_VIEW_100_ZOOM_CENTER, canvas::resetView);
        manager.action(Icons.BLOCK, UIKeys.UI_CREATOR_FILL_PARENT, canvas::fitAll);
        manager.action(Icons.REMOVE, UIKeys.UI_CREATOR_CLEAR_CANVAS, canvas::clearCanvas);

        context.setContextMenu(manager.create());
    }

    /**
     * Builds nested Add Element submenus with cascading categories.
     */
    private static void buildAddElementSubmenu(UIDropdown.UIDropdownList rootList, ContextMenuManager manager, UICreatorCanvas canvas, UIElement targetContainer, int localX, int localY)
    {
        manager.action(new UISubmenuAction(rootList, Icons.ADD, UIKeys.UI_CREATOR_ADD_ELEMENT, (addMenu) ->
        {
            UIDropdown.UIDropdownList addList = getDropdownList(addMenu);

            /* Primitives */
            addMenu.action(new UISubmenuAction(addList, Icons.SQUARE, UIKeys.UI_CREATOR_PRIMITIVES, (sub) ->
            {
                sub.action(Icons.SQUARE, UIKeys.UI_CREATOR_SOLID_RECTANGLE, () -> canvas.spawnElementAt(new UICreatorShape(0), localX, localY, targetContainer));
                sub.action(Icons.OUTLINE, UIKeys.UI_CREATOR_OUTLINE_FRAME, () -> canvas.spawnElementAt(new UICreatorShape(1), localX, localY, targetContainer));
                sub.action(Icons.CIRCLE, UIKeys.UI_CREATOR_SURFACE_BOX, () -> canvas.spawnElementAt(new UICreatorShape(2), localX, localY, targetContainer));
                sub.action(Icons.HORIZONTAL, UIKeys.UI_CREATOR_HORIZONTAL_GRADIENT, () -> canvas.spawnElementAt(new UICreatorShape(3), localX, localY, targetContainer));
                sub.action(Icons.VERTICAL, UIKeys.UI_CREATOR_VERTICAL_GRADIENT, () -> canvas.spawnElementAt(new UICreatorShape(4), localX, localY, targetContainer));
                sub.action(Icons.LINE, UIKeys.UI_CREATOR_SEPARATOR_LINE, () -> canvas.spawnElementAt(new UICreatorShape(5), localX, localY, targetContainer));
                sub.action(Icons.DROP, UIKeys.UI_CREATOR_DROP_SHADOW, () -> canvas.spawnElementAt(new UICreatorShape(6), localX, localY, targetContainer));
                sub.action(Icons.IMAGE, UIKeys.UI_CREATOR_IMAGE, () -> canvas.spawnElementAt(new UICreatorImage(Link.assets("textures/icons.png")), localX, localY, targetContainer));
            }));

            /* Controls / Buttons */
            addMenu.action(new UISubmenuAction(addList, Icons.SAVED, UIKeys.UI_CREATOR_BUTTONS, (sub) ->
            {
                sub.action(Icons.SAVED, UIKeys.UI_CREATOR_BUTTON, () ->
                {
                    UIButton btn = new UIButton(UIKeys.UI_CREATOR_CLICK_ME, null);
                    btn.wh(80, 20);
                    canvas.spawnElementAt(btn, localX, localY, targetContainer);
                });
                sub.action(Icons.GEAR, UIKeys.UI_CREATOR_ICON_BUTTON, () ->
                {
                    UIIcon icon = new UIIcon(Icons.GEAR, null);
                    icon.wh(20, 20);
                    canvas.spawnElementAt(icon, localX, localY, targetContainer);
                });
                sub.action(Icons.CHECKMARK, UIKeys.UI_CREATOR_TOGGLE, () ->
                {
                    UIToggle toggle = new UIToggle(UIKeys.UI_CREATOR_OPTION, null);
                    toggle.wh(80, 20);
                    canvas.spawnElementAt(toggle, localX, localY, targetContainer);
                });
                sub.action(Icons.REFRESH, UIKeys.UI_CREATOR_CIRCULATE, () ->
                {
                    UICirculate circ = new UICirculate(null);
                    circ.addLabel(UIKeys.UI_CREATOR_MODE_A);
                    circ.addLabel(UIKeys.UI_CREATOR_MODE_B);
                    circ.wh(80, 20);
                    canvas.spawnElementAt(circ, localX, localY, targetContainer);
                });
            }));

            /* Typography */
            addMenu.action(new UISubmenuAction(addList, Icons.FONT, UIKeys.UI_CREATOR_TYPOGRAPHY, (sub) ->
            {
                sub.action(Icons.FONT, UIKeys.UI_CREATOR_LABEL, () ->
                {
                    UILabel label = UI.label(UIKeys.UI_CREATOR_LABEL_TEXT);
                    label.wh(80, 14);
                    canvas.spawnElementAt(label, localX, localY, targetContainer);
                });
                sub.action(Icons.MORE, UIKeys.UI_CREATOR_WRAPPED_TEXT, () ->
                {
                    UIText text = new UIText();
                    text.text(UIKeys.UI_CREATOR_MULTI_LINE_WRAPPED_DESCRIPTION_TEXT);
                    text.wh(140, 36);
                    canvas.spawnElementAt(text, localX, localY, targetContainer);
                });
            }));

            /* Inputs */
            addMenu.action(new UISubmenuAction(addList, Icons.EDIT, UIKeys.UI_CREATOR_INPUTS, (sub) ->
            {
                sub.action(Icons.EDIT, UIKeys.UI_CREATOR_TEXTBOX, () ->
                {
                    UITextbox tb = new UITextbox(null);
                    tb.wh(100, 20);
                    canvas.spawnElementAt(tb, localX, localY, targetContainer);
                });
                sub.action(Icons.MOVE_RIGHT, UIKeys.UI_CREATOR_TRACKPAD, () ->
                {
                    UITrackpad tp = new UITrackpad(null);
                    tp.wh(80, 20);
                    canvas.spawnElementAt(tp, localX, localY, targetContainer);
                });
                sub.action(Icons.COLOR, UIKeys.UI_CREATOR_COLOR_PICKER, () ->
                {
                    UIColor clr = new UIColor(null).withAlpha();
                    clr.wh(60, 20);
                    canvas.spawnElementAt(clr, localX, localY, targetContainer);
                });
            }));

            /* Containers */
            addMenu.action(new UISubmenuAction(addList, Icons.FOLDER, UIKeys.UI_CREATOR_CONTAINER_LAYOUT, (sub) ->
            {
                sub.action(Icons.FOLDER, UIKeys.UI_CREATOR_CONTAINER, () ->
                {
                    UICreatorContainer ctn = new UICreatorContainer();
                    ctn.wh(180, 100);
                    canvas.spawnElementAt(ctn, localX, localY, targetContainer);
                });
                sub.action(Icons.HORIZONTAL, UIKeys.UI_CREATOR_LAYOUT_ROW, () ->
                {
                    UICreatorContainer ctn = new UICreatorContainer();
                    ctn.layoutMode = 1;
                    ctn.wh(200, 40);
                    canvas.spawnElementAt(ctn, localX, localY, targetContainer);
                });
                sub.action(Icons.VERTICAL, UIKeys.UI_CREATOR_LAYOUT_COLUMN, () ->
                {
                    UICreatorContainer ctn = new UICreatorContainer();
                    ctn.layoutMode = 2;
                    ctn.wh(120, 150);
                    canvas.spawnElementAt(ctn, localX, localY, targetContainer);
                });
            }));

            /* Built-in Templates */
            addMenu.action(new UISubmenuAction(addList, Icons.MORE, UIKeys.UI_CREATOR_BUILT_IN_BBS_TEMPLATES, (sub) ->
            {
                sub.action(Icons.EXCLAMATION, UIKeys.UI_CREATOR_CONFIRMATION, () -> canvas.spawnElementAt(UICreatorTemplates.createConfirmDialog(), localX, localY, targetContainer));
                sub.action(Icons.SETTINGS, UIKeys.UI_CREATOR_SETTINGS_VIEW, () -> canvas.spawnElementAt(UICreatorTemplates.createSettingsRow(), localX, localY, targetContainer));
                sub.action(Icons.LAYOUT, UIKeys.UI_CREATOR_NAVBAR, () -> canvas.spawnElementAt(UICreatorTemplates.createHeaderBar(), localX, localY, targetContainer));
                sub.action(Icons.IMAGE, UIKeys.UI_CREATOR_NEW_ITEM, () -> canvas.spawnElementAt(UICreatorTemplates.createCardView(), localX, localY, targetContainer));
                sub.action(Icons.SEARCH, UIKeys.GENERAL_SEARCH, () -> canvas.spawnElementAt(UICreatorTemplates.createSearchBox(), localX, localY, targetContainer));
            }));
        }));
    }

    private static UIDropdown.UIDropdownList getDropdownList(ContextMenuManager manager)
    {
        return manager.menu instanceof UIDropdown.UIDropdownList list ? list : null;
    }
}
