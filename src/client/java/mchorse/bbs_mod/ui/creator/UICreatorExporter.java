package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.l10n.keys.LangKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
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
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

/**
 * UICreatorExporter — Generates idiomatic BBS CML 3.0 Java code from canvas elements.
 *
 * <p>Supports generating UIOverlayPanel, UIDashboardPanel, ContextMenu, or standalone UIElement
 * classes. Embeds a lossless JSON metadata block inside comments for two-way round-trip editing.</p>
 */
public class UICreatorExporter
{
    public static final int MODE_ELEMENT = 0;
    public static final int MODE_OVERLAY = 1;
    public static final int MODE_DASHBOARD = 2;
    public static final int MODE_CONTEXT_MENU = 3;

    public static final IKey[] MODE_NAMES = new IKey[] {
        UIKeys.UI_CREATOR_STANDALONE_ELEMENT,
        UIKeys.UI_CREATOR_OVERLAY_MODAL_DIALOG,
        UIKeys.UI_CREATOR_DASHBOARD_PANEL,
        UIKeys.UI_CREATOR_CONTEXT_MENU
    };

    public static String export(UIElement canvas, int uiMode, String panelTitle, int ratioIndex)
    {
        return export(canvas, uiMode, panelTitle == null ? UIKeys.UI_CREATOR_CUSTOM_UI : IKey.raw(panelTitle), ratioIndex);
    }

    public static String export(UIElement canvas, int uiMode, IKey panelTitle, int ratioIndex)
    {
        StringBuilder builder = new StringBuilder();
        Map<Class<?>, Integer> counts = new HashMap<>();

        IKey title = panelTitle == null || panelTitle.get().trim().isEmpty() ? UIKeys.UI_CREATOR_CUSTOM_UI : panelTitle;
        String safeTitle = title.get().trim();
        String className = toClassName(safeTitle);

        builder.append("/* BBS CML 3.0 UI Creator Generated Code */\n");
        builder.append("package mchorse.bbs_mod.ui.custom;\n\n");
        appendImports(builder, uiMode);

        if (uiMode == MODE_OVERLAY)
        {
            builder.append("public class ").append(className).append("OverlayPanel extends UIOverlayPanel\n{\n");
            builder.append("    public ").append(className).append("OverlayPanel()\n    {\n");
            builder.append("        super(").append(UICreatorText.expression(title)).append(");\n\n");
            builder.append("        this.setupUI();\n");
            builder.append("    }\n\n");
            builder.append("    private void setupUI()\n    {\n");
            exportChildren(builder, canvas, "this.content", "        ", counts);
            builder.append("    }\n}\n");
        }
        else if (uiMode == MODE_DASHBOARD)
        {
            builder.append("public class ").append(className).append("DashboardPanel extends UIDashboardPanel\n{\n");
            builder.append("    public ").append(className).append("DashboardPanel(UIDashboard dashboard)\n    {\n");
            builder.append("        super(dashboard);\n\n");
            builder.append("        this.setupUI();\n");
            builder.append("    }\n\n");
            builder.append("    private void setupUI()\n    {\n");
            exportChildren(builder, canvas, "this", "        ", counts);
            builder.append("    }\n}\n");
        }
        else if (uiMode == MODE_CONTEXT_MENU)
        {
            builder.append("public class ").append(className).append("Menu\n{\n");
            builder.append("    public static void build(ContextMenuManager menu)\n    {\n");
            exportChildren(builder, canvas, "menu", "        ", counts);
            builder.append("    }\n}\n");
        }
        else
        {
            builder.append("public class ").append(className).append("Element extends UIElement\n{\n");
            builder.append("    public ").append(className).append("Element()\n    {\n");
            builder.append("        super();\n\n");
            builder.append("        this.setupUI();\n");
            builder.append("    }\n\n");
            builder.append("    private void setupUI()\n    {\n");
            exportChildren(builder, canvas, "this", "        ", counts);
            builder.append("    }\n}\n");
        }

        /* Embed lossless metadata block */
        MapType metadata = toData(canvas, uiMode, title, ratioIndex);
        builder.append("\n/*\nBBS_UI_CREATOR_DATA:\n");
        builder.append(DataToString.toString(metadata, false));
        builder.append("\n*/\n");

        String code = builder.toString();

        /* Copy to system clipboard */
        Window.setClipboard(code);

        /* Write to run/bbs_export/ directory */
        saveToFile(className, code);

        return code;
    }

    private static void appendImports(StringBuilder sb, int uiMode)
    {
        sb.append("import mchorse.bbs_mod.l10n.keys.IKey;\n");
        sb.append("import mchorse.bbs_mod.l10n.L10n;\n");
        sb.append("import mchorse.bbs_mod.ui.UIKeys;\n");
        sb.append("import mchorse.bbs_mod.resources.Link;\n");
        sb.append("import mchorse.bbs_mod.ui.framework.elements.UIElement;\n");
        sb.append("import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;\n");
        sb.append("import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;\n");
        sb.append("import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;\n");
        sb.append("import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;\n");
        sb.append("import mchorse.bbs_mod.ui.framework.elements.input.UIColor;\n");
        sb.append("import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;\n");
        sb.append("import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;\n");
        sb.append("import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;\n");
        sb.append("import mchorse.bbs_mod.ui.framework.elements.utils.UIText;\n");
        sb.append("import mchorse.bbs_mod.ui.utils.UI;\n");
        sb.append("import mchorse.bbs_mod.ui.utils.icons.Icons;\n");
        sb.append("import mchorse.bbs_mod.ui.creator.UICreatorShape;\n");
        sb.append("import mchorse.bbs_mod.ui.creator.UICreatorImage;\n");
        sb.append("import mchorse.bbs_mod.ui.creator.UICreatorContainer;\n");

        if (uiMode == MODE_OVERLAY)
        {
            sb.append("import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;\n");
        }
        else if (uiMode == MODE_DASHBOARD)
        {
            sb.append("import mchorse.bbs_mod.ui.dashboard.UIDashboard;\n");
            sb.append("import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;\n");
        }

        sb.append("\n");
    }

    private static void exportChildren(StringBuilder sb, UIElement parent, String parentRef, String indent, Map<Class<?>, Integer> counts)
    {
        for (IUIElement child : parent.getChildren())
        {
            if (child instanceof UIElement elem)
            {
                exportElement(sb, elem, parentRef, indent, counts);
            }
        }
    }

    private static void exportElement(StringBuilder sb, UIElement elem, String parentRef, String indent, Map<Class<?>, Integer> counts)
    {
        String var = getNextVariableName(elem.getClass(), counts);
        int x = elem.getFlex().x.offset;
        int y = elem.getFlex().y.offset;
        int w = elem.area.w;
        int h = elem.area.h;

        if (elem instanceof UICreatorContainer ctn)
        {
            sb.append(indent).append("UICreatorContainer ").append(var).append(" = new UICreatorContainer();\n");
            sb.append(indent).append(var).append(".setTitle(").append(UICreatorText.expression(ctn.getTitleKey())).append(");\n");
            sb.append(indent).append(var).append(".layoutMode = ").append(ctn.layoutMode).append(";\n");
            sb.append(indent).append(var).append(".padding = ").append(ctn.padding).append(";\n");
            sb.append(indent).append(var).append(".margin = ").append(ctn.margin).append(";\n");
            sb.append(indent).append(var).append(".backgroundColor = 0x").append(Integer.toHexString(ctn.backgroundColor)).append(";\n");
            sb.append(indent).append(var).append(".borderColor = 0x").append(Integer.toHexString(ctn.borderColor)).append(";\n");
            sb.append(indent).append(var).append(".relative(").append(parentRef).append(").xy(").append(x).append(", ").append(y).append(").wh(").append(w).append(", ").append(h).append(");\n");
            exportChildren(sb, ctn, var, indent, counts);
            sb.append(indent).append(parentRef).append(".add(").append(var).append(");\n\n");
        }
        else if (elem instanceof UICreatorShape shape)
        {
            sb.append(indent).append("UICreatorShape ").append(var).append(" = new UICreatorShape(").append(shape.shapeType).append(");\n");
            sb.append(indent).append(var).append(".primaryColor = 0x").append(Integer.toHexString(shape.primaryColor)).append(";\n");
            sb.append(indent).append(var).append(".secondaryColor = 0x").append(Integer.toHexString(shape.secondaryColor)).append(";\n");
            sb.append(indent).append(var).append(".thickness = ").append(shape.thickness).append(";\n");
            sb.append(indent).append(var).append(".shadow = ").append(shape.shadow).append(";\n");
            sb.append(indent).append(var).append(".border = ").append(shape.border).append(";\n");
            sb.append(indent).append(var).append(".relative(").append(parentRef).append(").xy(").append(x).append(", ").append(y).append(").wh(").append(w).append(", ").append(h).append(");\n");
            sb.append(indent).append(parentRef).append(".add(").append(var).append(");\n\n");
        }
        else if (elem instanceof UICreatorImage img)
        {
            String path = img.texture != null ? img.texture.path : "textures/icons.png";
            sb.append(indent).append("UICreatorImage ").append(var).append(" = new UICreatorImage(Link.assets(\"").append(escape(path)).append("\"));\n");
            sb.append(indent).append(var).append(".displayMode = ").append(img.displayMode).append(";\n");
            sb.append(indent).append(var).append(".color = 0x").append(Integer.toHexString(img.color)).append(";\n");
            sb.append(indent).append(var).append(".relative(").append(parentRef).append(").xy(").append(x).append(", ").append(y).append(").wh(").append(w).append(", ").append(h).append(");\n");
            sb.append(indent).append(parentRef).append(".add(").append(var).append(");\n\n");
        }
        else if (elem instanceof UIButton btn)
        {
            IKey label = btn.label != null ? btn.label : UIKeys.UI_CREATOR_BUTTON;
            sb.append(indent).append("UIButton ").append(var).append(" = new UIButton(").append(UICreatorText.expression(label)).append(", (b) -> {});\n");
            sb.append(indent).append(var).append(".relative(").append(parentRef).append(").xy(").append(x).append(", ").append(y).append(").wh(").append(w).append(", ").append(h).append(");\n");
            sb.append(indent).append(parentRef).append(".add(").append(var).append(");\n\n");
        }
        else if (elem instanceof UIIcon icon)
        {
            String iconName = getIconConstName(icon.getIcon());
            sb.append(indent).append("UIIcon ").append(var).append(" = new UIIcon(").append(iconName).append(", (b) -> {});\n");
            sb.append(indent).append(var).append(".relative(").append(parentRef).append(").xy(").append(x).append(", ").append(y).append(").wh(").append(w).append(", ").append(h).append(");\n");
            sb.append(indent).append(parentRef).append(".add(").append(var).append(");\n\n");
        }
        else if (elem instanceof UIToggle toggle)
        {
            IKey label = toggle.label != null ? toggle.label : UIKeys.UI_CREATOR_TOGGLE;
            sb.append(indent).append("UIToggle ").append(var).append(" = new UIToggle(").append(UICreatorText.expression(label)).append(", ").append(toggle.getValue()).append(", (b) -> {});\n");
            sb.append(indent).append(var).append(".relative(").append(parentRef).append(").xy(").append(x).append(", ").append(y).append(").wh(").append(w).append(", ").append(h).append(");\n");
            sb.append(indent).append(parentRef).append(".add(").append(var).append(");\n\n");
        }
        else if (elem instanceof UICirculate circ)
        {
            sb.append(indent).append("UICirculate ").append(var).append(" = new UICirculate((b) -> {});\n");

            for (IKey lbl : circ.getLabels())
            {
                sb.append(indent).append(var).append(".addLabel(").append(UICreatorText.expression(lbl)).append(");\n");
            }

            sb.append(indent).append(var).append(".setValue(").append(circ.getValue()).append(");\n");
            sb.append(indent).append(var).append(".relative(").append(parentRef).append(").xy(").append(x).append(", ").append(y).append(").wh(").append(w).append(", ").append(h).append(");\n");
            sb.append(indent).append(parentRef).append(".add(").append(var).append(");\n\n");
        }
        else if (elem instanceof UITrackpad pad)
        {
            sb.append(indent).append("UITrackpad ").append(var).append(" = new UITrackpad((v) -> {});\n");
            sb.append(indent).append(var).append(".setValue(").append(doubleLiteral(pad.getValue())).append(");\n");
            sb.append(indent).append(var).append(".limit(").append(doubleLiteral(pad.min)).append(", ").append(doubleLiteral(pad.max)).append(", ").append(pad.integer).append(");\n");
            sb.append(indent).append(var).append(".relative(").append(parentRef).append(").xy(").append(x).append(", ").append(y).append(").wh(").append(w).append(", ").append(h).append(");\n");
            sb.append(indent).append(parentRef).append(".add(").append(var).append(");\n\n");
        }
        else if (elem instanceof UITextbox tb)
        {
            sb.append(indent).append("UITextbox ").append(var).append(" = new UITextbox((s) -> {});\n");
            sb.append(indent).append(var).append(".setText(\"").append(escape(tb.getText())).append("\");\n");
            sb.append(indent).append(var).append(".relative(").append(parentRef).append(").xy(").append(x).append(", ").append(y).append(").wh(").append(w).append(", ").append(h).append(");\n");
            sb.append(indent).append(parentRef).append(".add(").append(var).append(");\n\n");
        }
        else if (elem instanceof UIColor clr)
        {
            sb.append(indent).append("UIColor ").append(var).append(" = new UIColor((c) -> {}).withAlpha();\n");
            sb.append(indent).append(var).append(".picker.color.set(0x").append(Integer.toHexString(clr.picker.color.getARGBColor())).append(");\n");
            sb.append(indent).append(var).append(".relative(").append(parentRef).append(").xy(").append(x).append(", ").append(y).append(").wh(").append(w).append(", ").append(h).append(");\n");
            sb.append(indent).append(parentRef).append(".add(").append(var).append(");\n\n");
        }
        else if (elem instanceof UILabel lbl)
        {
            IKey label = lbl.label != null ? lbl.label : UIKeys.UI_CREATOR_LABEL;
            sb.append(indent).append("UILabel ").append(var).append(" = UI.label(").append(UICreatorText.expression(label)).append(");\n");
            sb.append(indent).append(var).append(".relative(").append(parentRef).append(").xy(").append(x).append(", ").append(y).append(");\n");
            sb.append(indent).append(parentRef).append(".add(").append(var).append(");\n\n");
        }
        else if (elem instanceof UIText txt)
        {
            IKey label = txt.getText() != null ? txt.getText() : IKey.EMPTY;
            sb.append(indent).append("UIText ").append(var).append(" = new UIText().text(").append(UICreatorText.expression(label)).append(");\n");
            sb.append(indent).append(var).append(".relative(").append(parentRef).append(").xy(").append(x).append(", ").append(y).append(").w(").append(w).append(");\n");
            sb.append(indent).append(parentRef).append(".add(").append(var).append(");\n\n");
        }
        else
        {
            sb.append(indent).append("UIElement ").append(var).append(" = new UIElement();\n");
            sb.append(indent).append(var).append(".relative(").append(parentRef).append(").xy(").append(x).append(", ").append(y).append(").wh(").append(w).append(", ").append(h).append(");\n");
            sb.append(indent).append(parentRef).append(".add(").append(var).append(");\n\n");
        }
    }

    private static String doubleLiteral(double value)
    {
        if (Double.isNaN(value))
        {
            return "Double.NaN";
        }

        if (Double.isInfinite(value))
        {
            return value < 0D ? "Double.NEGATIVE_INFINITY" : "Double.POSITIVE_INFINITY";
        }

        return Double.toString(value) + "D";
    }

    public static MapType toData(UIElement canvas, int uiMode, String panelTitle, int ratioIndex)
    {
        return toData(canvas, uiMode, panelTitle == null ? UIKeys.UI_CREATOR_CUSTOM_UI : IKey.raw(panelTitle), ratioIndex);
    }

    public static MapType toData(UIElement canvas, int uiMode, IKey panelTitle, int ratioIndex)
    {
        MapType data = new MapType();

        data.putInt("version", 1);
        data.putInt("uiMode", uiMode);
        UICreatorText.write(data, "panelTitle", panelTitle == null ? UIKeys.UI_CREATOR_CUSTOM_UI : panelTitle);
        data.putInt("ratioIndex", ratioIndex);

        ListType list = new ListType();

        for (IUIElement child : canvas.getChildren())
        {
            if (child instanceof UIElement childElement)
            {
                list.add(elementToData(childElement));
            }
        }

        data.put("elements", list);

        return data;
    }

    public static MapType elementToData(UIElement element)
    {
        MapType data = new MapType();

        data.putInt("x", element.getFlex().x.offset);
        data.putInt("y", element.getFlex().y.offset);
        data.putInt("w", element.area.w);
        data.putInt("h", element.area.h);

        if (element instanceof UICreatorContainer ctn)
        {
            data.putString("type", "container");
            UICreatorText.write(data, "title", ctn.getTitleKey());
            data.putInt("layoutMode", ctn.layoutMode);
            data.putInt("padding", ctn.padding);
            data.putInt("margin", ctn.margin);
            data.putInt("bgColor", ctn.backgroundColor);
            data.putInt("borderColor", ctn.borderColor);

            ListType children = new ListType();

            for (IUIElement child : ctn.getChildren())
            {
                if (child instanceof UIElement ce)
                {
                    children.add(elementToData(ce));
                }
            }

            data.put("children", children);
        }
        else if (element instanceof UICreatorShape shape)
        {
            data.putString("type", "shape");
            data.putInt("shapeType", shape.shapeType);
            data.putInt("primaryColor", shape.primaryColor);
            data.putInt("secondaryColor", shape.secondaryColor);
            data.putInt("thickness", shape.thickness);
            data.putBool("shadow", shape.shadow);
            data.putBool("border", shape.border);
        }
        else if (element instanceof UICreatorImage img)
        {
            data.putString("type", "image");
            data.putString("texture", img.texture != null ? img.texture.path : "");
            data.putInt("displayMode", img.displayMode);
            data.putInt("color", img.color);
        }
        else if (element instanceof UIButton btn)
        {
            data.putString("type", "button");
            UICreatorText.write(data, "label", btn.label != null ? btn.label : UIKeys.UI_CREATOR_BUTTON);
        }
        else if (element instanceof UIIcon icon)
        {
            data.putString("type", "icon");
            data.putString("icon", getIconName(icon.getIcon()));
        }
        else if (element instanceof UIToggle toggle)
        {
            data.putString("type", "toggle");
            UICreatorText.write(data, "label", toggle.label != null ? toggle.label : UIKeys.UI_CREATOR_TOGGLE);
            data.putBool("value", toggle.getValue());
        }
        else if (element instanceof UICirculate circ)
        {
            data.putString("type", "circulate");
            data.putInt("value", circ.getValue());

            ListType options = new ListType();
            ListType keys = new ListType();
            ListType labels = new ListType();

            for (IKey lbl : circ.getLabels())
            {
                options.add(new StringType(lbl.get()));
                keys.add(new StringType(lbl instanceof LangKey lang ? lang.key : ""));
                MapType label = new MapType();
                UICreatorText.write(label, "value", lbl);
                labels.add(label);
            }

            data.put("options", options);
            data.put("option_keys", keys);
            data.put("option_labels", labels);
        }
        else if (element instanceof UITrackpad pad)
        {
            data.putString("type", "trackpad");
            data.putDouble("value", pad.getValue());
            data.putDouble("min", pad.min);
            data.putDouble("max", pad.max);
            data.putBool("integer", pad.integer);
        }
        else if (element instanceof UITextbox tb)
        {
            data.putString("type", "textbox");
            data.putString("text", tb.getText());
        }
        else if (element instanceof UIColor clr)
        {
            data.putString("type", "color");
            data.putInt("value", clr.picker.color.getARGBColor());
        }
        else if (element instanceof UILabel lbl)
        {
            data.putString("type", "label");
            UICreatorText.write(data, "text", lbl.label != null ? lbl.label : UIKeys.UI_CREATOR_LABEL);
        }
        else if (element instanceof UIText txt)
        {
            data.putString("type", "text");
            UICreatorText.write(data, "text", txt.getText() != null ? txt.getText() : IKey.EMPTY);
        }
        else
        {
            data.putString("type", "element");
        }

        return data;
    }

    private static String getNextVariableName(Class<?> clazz, Map<Class<?>, Integer> counts)
    {
        int count = counts.getOrDefault(clazz, 1);
        counts.put(clazz, count + 1);

        String simpleName = clazz.getSimpleName();

        if (simpleName.startsWith("UI"))
        {
            simpleName = simpleName.substring(2);
        }

        if (simpleName.startsWith("Creator"))
        {
            simpleName = simpleName.substring(7);
        }

        return Character.toLowerCase(simpleName.charAt(0)) + simpleName.substring(1) + count;
    }

    public static String getIconConstName(Icon cur)
    {
        if (cur == Icons.GEAR) return "Icons.GEAR";
        if (cur == Icons.ADD) return "Icons.ADD";
        if (cur == Icons.CLOSE) return "Icons.CLOSE";
        if (cur == Icons.EDIT) return "Icons.EDIT";
        if (cur == Icons.SAVED) return "Icons.SAVED";
        if (cur == Icons.SAVE) return "Icons.SAVE";
        if (cur == Icons.FOLDER) return "Icons.FOLDER";
        if (cur == Icons.DOWNLOAD) return "Icons.DOWNLOAD";
        if (cur == Icons.UPLOAD) return "Icons.UPLOAD";
        if (cur == Icons.PLAY) return "Icons.PLAY";
        if (cur == Icons.PAUSE) return "Icons.PAUSE";
        if (cur == Icons.REFRESH) return "Icons.REFRESH";
        if (cur == Icons.REMOVE) return "Icons.REMOVE";
        if (cur == Icons.VISIBLE) return "Icons.VISIBLE";
        if (cur == Icons.SHAPES) return "Icons.SHAPES";
        if (cur == Icons.CODE) return "Icons.CODE";
        if (cur == Icons.FONT) return "Icons.FONT";
        if (cur == Icons.LAYOUT) return "Icons.LAYOUT";
        if (cur == Icons.FULLSCREEN) return "Icons.FULLSCREEN";
        if (cur == Icons.MINIMIZE) return "Icons.MINIMIZE";
        if (cur == Icons.MOVE_LEFT) return "Icons.MOVE_LEFT";
        if (cur == Icons.MOVE_RIGHT) return "Icons.MOVE_RIGHT";
        if (cur == Icons.MORE) return "Icons.MORE";
        if (cur == Icons.CHECKMARK) return "Icons.CHECKMARK";
        if (cur == Icons.ACTION) return "Icons.ACTION";

        return "Icons.GEAR";
    }

    public static String getIconName(Icon cur)
    {
        String constName = getIconConstName(cur);

        if (constName.startsWith("Icons."))
        {
            return constName.substring(6).toLowerCase();
        }

        return "gear";
    }

    public static Icon getIconByName(String name)
    {
        if (name == null)
        {
            return Icons.GEAR;
        }

        String lower = name.toLowerCase();

        switch (lower)
        {
            case "add": return Icons.ADD;
            case "close": return Icons.CLOSE;
            case "edit": return Icons.EDIT;
            case "saved":
            case "save": return Icons.SAVED;
            case "folder": return Icons.FOLDER;
            case "download": return Icons.DOWNLOAD;
            case "upload": return Icons.UPLOAD;
            case "play": return Icons.PLAY;
            case "pause": return Icons.PAUSE;
            case "refresh": return Icons.REFRESH;
            case "remove": return Icons.REMOVE;
            case "visible": return Icons.VISIBLE;
            case "shapes": return Icons.SHAPES;
            case "code": return Icons.CODE;
            case "font": return Icons.FONT;
            case "layout": return Icons.LAYOUT;
            case "fullscreen": return Icons.FULLSCREEN;
            case "minimize": return Icons.MINIMIZE;
            case "move_left": return Icons.MOVE_LEFT;
            case "move_right": return Icons.MOVE_RIGHT;
            case "more": return Icons.MORE;
            case "checkmark": return Icons.CHECKMARK;
            case "action": return Icons.ACTION;
            default: return Icons.GEAR;
        }
    }

    private static String toClassName(String title)
    {
        StringBuilder sb = new StringBuilder();

        for (String part : title.split("[^a-zA-Z0-9]+"))
        {
            if (!part.isEmpty())
            {
                sb.append(Character.toUpperCase(part.charAt(0)));

                if (part.length() > 1)
                {
                    sb.append(part.substring(1));
                }
            }
        }

        if (sb.length() == 0)
        {
            return "CustomUI";
        }

        if (!sb.toString().startsWith("UI"))
        {
            sb.insert(0, "UI");
        }

        return sb.toString();
    }

    private static void saveToFile(String className, String code)
    {
        try
        {
            File folder = new File(BBSMod.getGameFolder(), "bbs_export");
            folder.mkdirs();
            File file = new File(folder, className + "_" + System.currentTimeMillis() + ".java");

            Files.write(file.toPath(), code.getBytes(StandardCharsets.UTF_8));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private static String escape(String str)
    {
        if (str == null)
        {
            return "";
        }

        return str.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "");
    }
}
