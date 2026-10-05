package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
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
        String panelTitle = data.getString("panelTitle", "Custom UI");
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
            container.title = data.getString("title", "Container");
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
            String label = data.getString("label", "Button");
            elem = new UIButton(IKey.raw(label), (b) -> {});
        }
        else if ("icon".equals(type))
        {
            String iconName = data.getString("icon", "gear");
            elem = new UIIcon(UICreatorExporter.getIconByName(iconName), (b) -> {});
        }
        else if ("toggle".equals(type))
        {
            String label = data.getString("label", "Toggle");
            elem = new UIToggle(IKey.raw(label), data.getBool("value", false), (t) -> {});
        }
        else if ("circulate".equals(type))
        {
            UICirculate circ = new UICirculate((c) -> {});
            ListType options = data.getList("options");

            if (options != null)
            {
                for (BaseType opt : options)
                {
                    circ.addLabel(IKey.raw(opt.asString()));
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
            elem = UI.label(IKey.raw(data.getString("text", "Label")));
        }
        else if ("text".equals(type))
        {
            elem = new UIText().text(IKey.raw(data.getString("text", "")));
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
            creator.setProjectTitle("Move Scene");

            UILabel title = UI.label(IKey.raw("Input relative coordinates:"));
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

            UIButton confirm = new UIButton(IKey.raw("Apply Move"), (b) -> {});
            confirm.relative(creator.canvas.content).xy(20, 80).wh(185, 20);

            creator.canvas.content.add(title, x, y, z, confirm);
        }
        else if ("dialog_confirm".equals(templateId))
        {
            creator.setUIMode(UICreatorExporter.MODE_OVERLAY);
            creator.setProjectTitle("Confirmation");

            UILabel prompt = UI.label(IKey.raw("Are you sure you want to proceed?"));
            prompt.relative(creator.canvas.content).xy(20, 25).wh(220, 16);

            UIButton cancel = new UIButton(IKey.raw("Cancel"), (b) -> {});
            cancel.relative(creator.canvas.content).xy(20, 65).wh(105, 20);

            UIButton ok = new UIButton(IKey.raw("OK"), (b) -> {});
            ok.relative(creator.canvas.content).xy(135, 65).wh(105, 20);

            creator.canvas.content.add(prompt, cancel, ok);
        }
        else if ("dialog_prompt".equals(templateId))
        {
            creator.setUIMode(UICreatorExporter.MODE_OVERLAY);
            creator.setProjectTitle("Name Entry");

            UILabel label = UI.label(IKey.raw("Please enter the name:"));
            label.relative(creator.canvas.content).xy(20, 20).wh(200, 16);

            UITextbox tb = new UITextbox((s) -> {});
            tb.setText("New Item");
            tb.relative(creator.canvas.content).xy(20, 45).wh(200, 20);

            UIButton ok = new UIButton(IKey.raw("Submit"), (b) -> {});
            ok.relative(creator.canvas.content).xy(20, 75).wh(200, 20);

            creator.canvas.content.add(label, tb, ok);
        }
        else if ("dashboard_layout".equals(templateId))
        {
            creator.setUIMode(UICreatorExporter.MODE_DASHBOARD);
            creator.setProjectTitle("Custom Studio");

            UICreatorContainer topNav = new UICreatorContainer();
            topNav.title = "Navbar";
            topNav.relative(creator.canvas.content).xy(10, 10).wh(460, 28);
            topNav.backgroundColor = 0x22000000;

            UILabel logo = UI.label(IKey.raw("BBS STUDIO"));
            logo.relative(topNav).xy(10, 6).wh(80, 16);
            UIButton saveBtn = new UIButton(IKey.raw("Save"), (b) -> {});
            saveBtn.relative(topNav).xy(380, 4).wh(70, 20);
            topNav.add(logo, saveBtn);

            UICreatorContainer sideNav = new UICreatorContainer();
            sideNav.title = "Sidebar";
            sideNav.relative(creator.canvas.content).xy(10, 45).wh(100, 220);
            sideNav.backgroundColor = 0x22000000;

            UIIcon btn1 = new UIIcon(Icons.FOLDER, (b) -> {});
            btn1.relative(sideNav).xy(10, 10).wh(20, 20);
            UIIcon btn2 = new UIIcon(Icons.GEAR, (b) -> {});
            btn2.relative(sideNav).xy(10, 35).wh(20, 20);
            sideNav.add(btn1, btn2);

            UICreatorContainer mainView = new UICreatorContainer();
            mainView.title = "Main Viewport";
            mainView.relative(creator.canvas.content).xy(120, 45).wh(350, 220);
            mainView.backgroundColor = 0x15FFFFFF;

            creator.canvas.content.add(topNav, sideNav, mainView);
        }
        else if ("settings_form".equals(templateId))
        {
            creator.setUIMode(UICreatorExporter.MODE_ELEMENT);
            creator.setProjectTitle("Settings View");

            UILabel heading = UI.label(IKey.raw("Configuration Settings"));
            heading.relative(creator.canvas.content).xy(20, 15).wh(200, 16);

            UIToggle t1 = new UIToggle(IKey.raw("Enable Advanced Mode"), true, (b) -> {});
            t1.relative(creator.canvas.content).xy(20, 40).wh(180, 20);

            UIToggle t2 = new UIToggle(IKey.raw("Auto-save on change"), false, (b) -> {});
            t2.relative(creator.canvas.content).xy(20, 65).wh(180, 20);

            UILabel clrLabel = UI.label(IKey.raw("Accent Color:"));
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
        creator.setProjectTitle("Captured " + target.getClass().getSimpleName());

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
            String label = btn.label != null ? btn.label.get() : "Button";
            clone = new UIButton(IKey.raw(label), (c) -> {});
        }
        else if (current instanceof UIIcon icon)
        {
            clone = new UIIcon(icon.getIcon(), (c) -> {});
        }
        else if (current instanceof UIToggle toggle)
        {
            String label = toggle.label != null ? toggle.label.get() : "Toggle";
            clone = new UIToggle(IKey.raw(label), toggle.getValue(), (t) -> {});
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
                clone = UI.label(IKey.raw(label));
            }
        }
        else if (current instanceof UIText txt)
        {
            String text = txt.getText() != null ? txt.getText().get() : "";

            if (!text.trim().isEmpty())
            {
                clone = new UIText().text(IKey.raw(text));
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
