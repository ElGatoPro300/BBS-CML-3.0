package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanels;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * UICreatorImporter — Imports, deserializes, and clones BBS UI elements.
 *
 * <p>Supports reading embedded BBS_UI_CREATOR_DATA metadata blocks, restoring
 * built-in templates, and live in-game UI screen capture.</p>
 */
public class UICreatorImporter
{
    public static final String METADATA_HEADER = "BBS_UI_CREATOR_DATA:";

    public static boolean importFile(File file, UICreatorPanel creator)
    {
        if (file == null || !file.exists())
        {
            return false;
        }

        try
        {
            String content = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);

            return importContent(content, creator);
        }
        catch (Exception e)
        {
            e.printStackTrace();

            return false;
        }
    }

    public static boolean importContent(String content, UICreatorPanel creator)
    {
        if (content == null || content.trim().isEmpty() || creator == null)
        {
            return false;
        }

        /* 1. Check for embedded metadata comment */
        int metaIdx = content.indexOf(METADATA_HEADER);

        if (metaIdx != -1)
        {
            String jsonPart = content.substring(metaIdx + METADATA_HEADER.length());
            int endComment = jsonPart.indexOf("*/");

            if (endComment != -1)
            {
                jsonPart = jsonPart.substring(0, endComment);
            }

            MapType map = DataToString.mapFromString(jsonPart.trim());

            if (map != null && map.has("elements"))
            {
                return importFromData(map, creator);
            }
        }

        /* 2. Check for raw JSON string */
        String trimmed = content.trim();

        if (trimmed.startsWith("{") && trimmed.endsWith("}"))
        {
            MapType map = DataToString.mapFromString(trimmed);

            if (map != null && map.has("elements"))
            {
                return importFromData(map, creator);
            }
        }

        return false;
    }

    public static boolean importFromData(MapType data, UICreatorPanel creator)
    {
        return importFromData(data, creator, true);
    }

    public static boolean importFromData(MapType data, UICreatorPanel creator, boolean saveHistory)
    {
        if (data == null || creator == null)
        {
            return false;
        }

        creator.clearCanvas();

        int uiMode = data.getInt("uiMode", 0);
        IKey panelTitle = UICreatorText.read(data, "panelTitle", UIKeys.UI_CREATOR_CUSTOM_UI);
        int ratioIndex = data.getInt("ratioIndex", 0);

        creator.setUIMode(uiMode);
        creator.setProjectTitle(panelTitle);
        creator.canvas.setRatioIndex(ratioIndex);

        ListType elements = data.getList("elements");

        if (elements != null)
        {
            for (BaseType childType : elements)
            {
                if (childType instanceof MapType childMap)
                {
                    UIElement childElement = elementFromData(childMap);

                    if (childElement != null)
                    {
                        childElement.relative(creator.canvas.content);
                        creator.canvas.content.add(childElement);
                    }
                }
            }
        }

        creator.refreshHierarchy();
        creator.canvas.resize();

        if (saveHistory)
        {
            creator.saveHistoryState();
        }

        return true;
    }

    public static UIElement elementFromData(MapType data)
    {
        if (data == null)
        {
            return null;
        }

        String type = data.getString("type", "element");
        UIElement elem;

        if ("container".equals(type))
        {
            UICreatorContainer container = new UICreatorContainer();
            container.setTitle(UICreatorText.read(data, "title", UIKeys.UI_CREATOR_CONTAINER));
            container.layoutMode = data.getInt("layoutMode", 0);
            container.padding = data.getInt("padding", 4);
            container.margin = data.getInt("margin", 4);
            container.backgroundColor = data.getInt("bgColor", 0x1AFFFFFF);
            container.borderColor = data.getInt("borderColor", 0x55FFFFFF);

            ListType children = data.getList("children");

            if (children != null)
            {
                for (BaseType child : children)
                {
                    if (child instanceof MapType childMap)
                    {
                        UIElement ce = elementFromData(childMap);

                        if (ce != null)
                        {
                            ce.relative(container);
                            container.add(ce);
                        }
                    }
                }
            }

            elem = container;
        }
        else if ("shape".equals(type))
        {
            UICreatorShape shape = new UICreatorShape(data.getInt("shapeType", 0));
            shape.primaryColor = data.getInt("primaryColor", Colors.WHITE);
            shape.secondaryColor = data.getInt("secondaryColor", Colors.LIGHTEST_GRAY);
            shape.thickness = data.getInt("thickness", 1);
            shape.shadow = data.getBool("shadow", false);
            shape.border = data.getBool("border", true);
            elem = shape;
        }
        else if ("image".equals(type))
        {
            String texture = data.getString("texture", "textures/icons.png");
            UICreatorImage img = new UICreatorImage(Link.assets(texture));
            img.displayMode = data.getInt("displayMode", 0);
            img.color = data.getInt("color", Colors.WHITE);
            elem = img;
        }
        else if ("button".equals(type))
        {
            IKey label = UICreatorText.read(data, "label", UIKeys.UI_CREATOR_BUTTON);
            elem = new UIButton(label, (b) -> {});
        }
        else if ("icon".equals(type))
        {
            String iconName = data.getString("icon", "gear");
            elem = new UIIcon(UICreatorExporter.getIconByName(iconName), (b) -> {});
        }
        else if ("toggle".equals(type))
        {
            IKey label = UICreatorText.read(data, "label", UIKeys.UI_CREATOR_TOGGLE);
            elem = new UIToggle(label, data.getBool("value", false), (t) -> {});
        }
        else if ("circulate".equals(type))
        {
            UICirculate circ = new UICirculate((c) -> {});
            ListType options = data.getList("options");

            if (options != null)
            {
                ListType keys = data.getList("option_keys");
                ListType labels = data.getList("option_labels");

                for (int i = 0; i < options.size(); i++)
                {
                    String key = keys != null && i < keys.size() ? keys.get(i).asString() : "";
                    IKey fallback = key.isEmpty() ? IKey.raw(options.get(i).asString()) : L10n.lang(key);
                    circ.addLabel(labels.has(i) ? UICreatorText.read(labels.getMap(i), "value", fallback) : fallback);
                }
            }

            circ.setValue(data.getInt("value", 0));
            elem = circ;
        }
        else if ("trackpad".equals(type))
        {
            UITrackpad pad = new UITrackpad((t) -> {});
            pad.setValue(data.getDouble("value", 0D));
            pad.limit(data.getDouble("min", -1000D), data.getDouble("max", 1000D), data.getBool("integer", false));
            elem = pad;
        }
        else if ("textbox".equals(type))
        {
            UITextbox tb = new UITextbox((s) -> {});
            tb.setText(data.getString("text", ""));
            elem = tb;
        }
        else if ("color".equals(type))
        {
            UIColor clr = new UIColor((c) -> {}).withAlpha();
            clr.picker.color.set(data.getInt("value", Colors.WHITE));
            elem = clr;
        }
        else if ("label".equals(type))
        {
            elem = UI.label(UICreatorText.read(data, "text", UIKeys.UI_CREATOR_LABEL));
        }
        else if ("text".equals(type))
        {
            elem = new UIText().text(UICreatorText.read(data, "text", IKey.EMPTY));
        }
        else
        {
            elem = new UIElement();
        }

        int x = data.getInt("x", 20);
        int y = data.getInt("y", 20);
        int w = data.getInt("w", 80);
        int h = data.getInt("h", 20);

        elem.xy(x, y).wh(w, h);

        return elem;
    }

    public static boolean loadTemplate(String templateId, UICreatorPanel creator)
    {
        if (creator == null || templateId == null)
        {
            return false;
        }

        creator.clearCanvas();

        if ("dialog_move".equals(templateId))
        {
            creator.setUIMode(UICreatorExporter.MODE_OVERLAY);
            creator.setProjectTitle(UIKeys.UI_CREATOR_MOVE_SCENE);

            UILabel title = UI.label(UIKeys.UI_CREATOR_INPUT_RELATIVE_COORDINATES);
            title.relative(creator.canvas.content).xy(20, 20).wh(180, 16);

            UITrackpad x = new UITrackpad((v) -> {});
            x.setValue(0D);
            x.relative(creator.canvas.content).xy(20, 45).wh(55, 20);

            UITrackpad y = new UITrackpad((v) -> {});
            y.setValue(0D);
            y.relative(creator.canvas.content).xy(85, 45).wh(55, 20);

            UITrackpad z = new UITrackpad((v) -> {});
            z.setValue(0D);
            z.relative(creator.canvas.content).xy(150, 45).wh(55, 20);

            UIButton confirm = new UIButton(UIKeys.UI_CREATOR_APPLY_MOVE, (b) -> {});
            confirm.relative(creator.canvas.content).xy(20, 80).wh(185, 20);

            creator.canvas.content.add(title, x, y, z, confirm);
        }
        else if ("dialog_confirm".equals(templateId))
        {
            creator.setUIMode(UICreatorExporter.MODE_OVERLAY);
            creator.setProjectTitle(UIKeys.UI_CREATOR_CONFIRMATION);

            UILabel prompt = UI.label(UIKeys.UI_CREATOR_ARE_YOU_SURE_YOU_WANT_TO_PROCEED);
            prompt.relative(creator.canvas.content).xy(20, 25).wh(220, 16);

            UIButton cancel = new UIButton(UIKeys.GENERAL_CANCEL, (b) -> {});
            cancel.relative(creator.canvas.content).xy(20, 65).wh(105, 20);

            UIButton ok = new UIButton(UIKeys.GENERAL_OK, (b) -> {});
            ok.relative(creator.canvas.content).xy(135, 65).wh(105, 20);

            creator.canvas.content.add(prompt, cancel, ok);
        }
        else if ("dialog_prompt".equals(templateId))
        {
            creator.setUIMode(UICreatorExporter.MODE_OVERLAY);
            creator.setProjectTitle(UIKeys.UI_CREATOR_NAME_ENTRY);

            UILabel label = UI.label(UIKeys.UI_CREATOR_PLEASE_ENTER_THE_NAME);
            label.relative(creator.canvas.content).xy(20, 20).wh(200, 16);

            UITextbox tb = new UITextbox((s) -> {});
            tb.setText(UIKeys.UI_CREATOR_NEW_ITEM.get());
            tb.relative(creator.canvas.content).xy(20, 45).wh(200, 20);

            UIButton ok = new UIButton(UIKeys.UI_CREATOR_SUBMIT, (b) -> {});
            ok.relative(creator.canvas.content).xy(20, 75).wh(200, 20);

            creator.canvas.content.add(label, tb, ok);
        }
        else if ("dashboard_layout".equals(templateId))
        {
            creator.setUIMode(UICreatorExporter.MODE_DASHBOARD);
            creator.setProjectTitle(UIKeys.UI_CREATOR_CUSTOM_STUDIO);

            UICreatorContainer topNav = new UICreatorContainer();
            topNav.setTitle(UIKeys.UI_CREATOR_NAVBAR);
            topNav.relative(creator.canvas.content).xy(10, 10).wh(460, 28);
            topNav.backgroundColor = 0x22000000;

            UILabel logo = UI.label(UIKeys.UI_CREATOR_BBS_STUDIO);
            logo.relative(topNav).xy(10, 6).wh(80, 16);
            UIButton saveBtn = new UIButton(UIKeys.GENERAL_SAVE, (b) -> {});
            saveBtn.relative(topNav).xy(380, 4).wh(70, 20);
            topNav.add(logo, saveBtn);

            UICreatorContainer sideNav = new UICreatorContainer();
            sideNav.setTitle(UIKeys.UI_CREATOR_SIDEBAR);
            sideNav.relative(creator.canvas.content).xy(10, 45).wh(100, 220);
            sideNav.backgroundColor = 0x22000000;

            UIIcon btn1 = new UIIcon(Icons.FOLDER, (b) -> {});
            btn1.relative(sideNav).xy(10, 10).wh(20, 20);
            UIIcon btn2 = new UIIcon(Icons.GEAR, (b) -> {});
            btn2.relative(sideNav).xy(10, 35).wh(20, 20);
            sideNav.add(btn1, btn2);

            UICreatorContainer mainView = new UICreatorContainer();
            mainView.setTitle(UIKeys.UI_CREATOR_MAIN_VIEWPORT);
            mainView.relative(creator.canvas.content).xy(120, 45).wh(350, 220);
            mainView.backgroundColor = 0x15FFFFFF;

            creator.canvas.content.add(topNav, sideNav, mainView);
        }
        else if ("settings_form".equals(templateId))
        {
            creator.setUIMode(UICreatorExporter.MODE_ELEMENT);
            creator.setProjectTitle(UIKeys.UI_CREATOR_SETTINGS_VIEW);

            UILabel heading = UI.label(UIKeys.UI_CREATOR_CONFIGURATION_SETTINGS);
            heading.relative(creator.canvas.content).xy(20, 15).wh(200, 16);

            UIToggle t1 = new UIToggle(UIKeys.UI_CREATOR_ENABLE_ADVANCED_MODE, true, (b) -> {});
            t1.relative(creator.canvas.content).xy(20, 40).wh(180, 20);

            UIToggle t2 = new UIToggle(UIKeys.UI_CREATOR_AUTO_SAVE_ON_CHANGE, false, (b) -> {});
            t2.relative(creator.canvas.content).xy(20, 65).wh(180, 20);

            UILabel clrLabel = UI.label(UIKeys.UI_CREATOR_ACCENT_COLOR);
            clrLabel.relative(creator.canvas.content).xy(20, 95).wh(100, 16);

            UIColor clr = new UIColor((c) -> {}).withAlpha();
            clr.picker.color.set(Colors.ACTIVE);
            clr.relative(creator.canvas.content).xy(120, 93).wh(80, 20);

            creator.canvas.content.add(heading, t1, t2, clrLabel, clr);
        }

        creator.refreshHierarchy();
        creator.canvas.resize();
        creator.saveHistoryState();

        return true;
    }

    public static boolean captureActiveUI(UICreatorPanel creator)
    {
        if (creator == null)
        {
            return false;
        }

        UIElement target = findActiveTarget(creator);

        if (target == null)
        {
            return false;
        }

        creator.clearCanvas();
        creator.setProjectTitle(UIKeys.UI_CREATOR_CAPTURED_S.format(target.getClass().getSimpleName()));

        Area rootArea = new Area(target.area);

        if (rootArea.w <= 0 || rootArea.h <= 0)
        {
            MinecraftClient mc = MinecraftClient.getInstance();
            int winW = mc != null && mc.getWindow() != null ? mc.getWindow().getScaledWidth() : 854;
            int winH = mc != null && mc.getWindow() != null ? mc.getWindow().getScaledHeight() : 480;
            rootArea.set(0, 0, winW, winH);
        }

        int count = cloneElementHierarchy(target, creator.canvas.content, creator, rootArea);

        creator.refreshHierarchy();
        creator.canvas.resize();
        creator.saveHistoryState();

        return count > 0;
    }

    private static UIElement findActiveTarget(UICreatorPanel creator)
    {
        UIContext context = creator.getContext();

        if (context == null || context.menu == null)
        {
            return null;
        }

        UIBaseMenu menu = context.menu;

        /* Check for active overlays first */
        if (menu.overlay != null && !menu.overlay.getChildren().isEmpty())
        {
            for (IUIElement child : menu.overlay.getChildren())
            {
                if (child instanceof UIOverlayPanel panel && panel.isVisible() && !(panel instanceof UIOpenUIOverlayPanel))
                {
                    return panel;
                }
            }
        }

        /* Check main dashboard / screen elements */
        if (menu.main != null && !menu.main.getChildren().isEmpty())
        {
            for (IUIElement child : menu.main.getChildren())
            {
                if (child instanceof UIElement elem && elem.isVisible() && elem != creator)
                {
                    if (elem instanceof UIDashboardPanels dbPanels)
                    {
                        if (dbPanels.panel != null && dbPanels.panel.isVisible() && dbPanels.panel != creator)
                        {
                            return dbPanels.panel;
                        }
                    }

                    return elem;
                }
            }

            return menu.main;
        }

        return menu.getRoot();
    }

    private static int cloneElementHierarchy(UIElement current, UIElement targetParent, UICreatorPanel creator, Area rootArea)
    {
        if (current == null || !current.isVisible() || current == creator || current instanceof UIOpenUIOverlayPanel)
        {
            return 0;
        }

        if (current instanceof UIOverlay overlay)
        {
            for (IUIElement p : overlay.getChildren())
            {
                if (p == creator || p instanceof UIOpenUIOverlayPanel)
                {
                    return 0;
                }
            }
        }

        int count = 0;
        UIElement clone = null;

        if (current instanceof UIButton btn)
        {
            IKey label = btn.label != null ? btn.label : UIKeys.UI_CREATOR_BUTTON;
            clone = new UIButton(label, (c) -> {});
        }
        else if (current instanceof UIIcon icon)
        {
            clone = new UIIcon(icon.getIcon(), (c) -> {});
        }
        else if (current instanceof UIToggle toggle)
        {
            IKey label = toggle.label != null ? toggle.label : UIKeys.UI_CREATOR_TOGGLE;
            clone = new UIToggle(label, toggle.getValue(), (t) -> {});
        }
        else if (current instanceof UICirculate circ)
        {
            UICirculate c = new UICirculate((btnClick) -> {});

            for (IKey lbl : circ.getLabels())
            {
                c.addLabel(lbl);
            }

            c.setValue(circ.getValue());
            clone = c;
        }
        else if (current instanceof UITrackpad pad)
        {
            UITrackpad p = new UITrackpad((t) -> {});
            p.setValue(pad.getValue());
            p.limit(pad.min, pad.max, pad.integer);
            clone = p;
        }
        else if (current instanceof UITextbox tb)
        {
            UITextbox copy = new UITextbox((t) -> {});
            copy.setText(tb.getText());
            clone = copy;
        }
        else if (current instanceof UIColor clr)
        {
            UIColor c = new UIColor((clrVal) -> {}).withAlpha();
            c.picker.color.set(clr.picker.color.getARGBColor());
            clone = c;
        }
        else if (current instanceof UILabel lbl)
        {
            String label = lbl.label != null ? lbl.label.get() : "";

            if (!label.trim().isEmpty())
            {
                clone = UI.label(lbl.label);
            }
        }
        else if (current instanceof UIText txt)
        {
            String text = txt.getText() != null ? txt.getText().get() : "";

            if (!text.trim().isEmpty())
            {
                clone = new UIText().text(txt.getText());
            }
        }

        if (clone != null)
        {
            if (current.area.w > 0 && current.area.h > 0)
            {
                int relX = Math.max(10, current.area.x - rootArea.x);
                int relY = Math.max(10, current.area.y - rootArea.y);

                clone.relative(targetParent).xy(relX, relY).wh(current.area.w, current.area.h);
                targetParent.add(clone);
                count++;
            }
        }
        else
        {
            for (IUIElement sub : current.getChildren())
            {
                if (sub instanceof UIElement subElement && subElement != current && subElement.isVisible())
                {
                    count += cloneElementHierarchy(subElement, targetParent, creator, rootArea);
                }
            }
        }

        return count;
    }
}
