package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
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
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.function.Consumer;

/**
 * UICreatorPalette — Tool strip of spawnable BBS widgets and primitives.
 *
 * <p>Provides categorized buttons for adding Buttons, Inputs, Typography,
 * Primitives, and Containers directly onto the canvas.</p>
 */
public class UICreatorPalette extends UIElement
{
    private final UIScrollView scroll;
    private Consumer<UIElement> onSpawn;

    public UICreatorPalette(Consumer<UIElement> onSpawn)
    {
        super();

        this.onSpawn = onSpawn;
        this.scroll = UI.scrollView(4, 8, 130);
        this.scroll.full(this);

        this.setupCategories();
        this.add(this.scroll);
    }

    public void setOnSpawn(Consumer<UIElement> onSpawn)
    {
        this.onSpawn = onSpawn;
    }

    private void setupCategories()
    {
        /* Primitives */
        UIButton addShape = new UIButton(IKey.raw("Shape"), (b) -> this.spawn(new UICreatorShape()));
        UIButton addImage = new UIButton(IKey.raw("Image"), (b) -> this.spawn(new UICreatorImage(Link.assets("textures/icon.png"))));
        UIButton addContainer = new UIButton(IKey.raw("Container"), (b) -> this.spawn(new UICreatorContainer()));

        /* Buttons */
        UIButton addBtn = new UIButton(IKey.raw("Button"), (b) ->
        {
            UIButton btn = new UIButton(IKey.raw("Click Me"), null);
            btn.wh(80, 20);
            this.spawn(btn);
        });

        UIButton addIconBtn = new UIButton(IKey.raw("Icon Button"), (b) ->
        {
            UIIcon icon = new UIIcon(Icons.GEAR, null);
            icon.wh(20, 20);
            this.spawn(icon);
        });

        UIButton addToggle = new UIButton(IKey.raw("Toggle"), (b) ->
        {
            UIToggle toggle = new UIToggle(IKey.raw("Option"), null);
            toggle.wh(80, 20);
            this.spawn(toggle);
        });

        UIButton addCirculate = new UIButton(IKey.raw("Circulate"), (b) ->
        {
            UICirculate circ = new UICirculate(null);
            circ.addLabel(IKey.raw("Mode A"));
            circ.addLabel(IKey.raw("Mode B"));
            circ.wh(80, 20);
            this.spawn(circ);
        });

        /* Inputs */
        UIButton addTextbox = new UIButton(IKey.raw("Textbox"), (b) ->
        {
            UITextbox tb = new UITextbox(null);
            tb.setText("Text field");
            tb.wh(100, 20);
            this.spawn(tb);
        });

        UIButton addTrackpad = new UIButton(IKey.raw("Trackpad"), (b) ->
        {
            UITrackpad tp = new UITrackpad(null);
            tp.setValue(10);
            tp.wh(80, 20);
            this.spawn(tp);
        });

        UIButton addColor = new UIButton(IKey.raw("Color Picker"), (b) ->
        {
            UIColor color = new UIColor(null).withAlpha();
            color.setColor(0xFFFF5555);
            color.wh(60, 20);
            this.spawn(color);
        });

        /* Typography */
        UIButton addLabel = new UIButton(IKey.raw("Label"), (b) ->
        {
            UILabel label = UI.label(IKey.raw("Label Text"));
            label.wh(70, 14);
            this.spawn(label);
        });

        UIButton addText = new UIButton(IKey.raw("Wrapped Text"), (b) ->
        {
            UIText text = new UIText();
            text.text(IKey.raw("Multi-line\nwrapped description text."));
            text.wh(120, 36);
            this.spawn(text);
        });

        this.scroll.add(
            UI.label(IKey.raw("Primitives")),
            UI.row(addShape, addImage),
            addContainer.marginBottom(UIConstants.SECTION_GAP),

            UI.label(IKey.raw("Buttons")),
            UI.row(addBtn, addIconBtn),
            UI.row(addToggle, addCirculate).marginBottom(UIConstants.SECTION_GAP),

            UI.label(IKey.raw("Inputs")),
            addTextbox,
            UI.row(addTrackpad, addColor).marginBottom(UIConstants.SECTION_GAP),

            UI.label(IKey.raw("Typography")),
            addLabel,
            addText
        );
    }

    private void spawn(UIElement element)
    {
        if (this.onSpawn != null && element != null)
        {
            this.onSpawn.accept(element);
        }
    }

    @Override
    public void render(UIContext context)
    {
        /* Palette background and outline */
        Area a = this.area;
        context.batcher.box(a.x, a.y, a.ex(), a.ey(), BBSSettings.surfaceDark());
        context.batcher.outline(a.x, a.y, a.ex(), a.ey(), BBSSettings.surfaceOutline(), 1);

        super.render(context);
    }
}
