package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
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
        UIButton addShape = new UIButton(UIKeys.UI_CREATOR_SHAPE, (b) -> this.spawn(new UICreatorShape()));
        UIButton addImage = new UIButton(UIKeys.UI_CREATOR_IMAGE, (b) -> this.spawn(new UICreatorImage(Link.assets("textures/icon.png"))));
        UIButton addContainer = new UIButton(UIKeys.UI_CREATOR_CONTAINER, (b) -> this.spawn(new UICreatorContainer()));

        /* Buttons */
        UIButton addBtn = new UIButton(UIKeys.UI_CREATOR_BUTTON, (b) ->
        {
            UIButton btn = new UIButton(UIKeys.UI_CREATOR_CLICK_ME, null);
            btn.wh(80, 20);
            this.spawn(btn);
        });

        UIButton addIconBtn = new UIButton(UIKeys.UI_CREATOR_ICON_BUTTON, (b) ->
        {
            UIIcon icon = new UIIcon(Icons.GEAR, null);
            icon.wh(20, 20);
            this.spawn(icon);
        });

        UIButton addToggle = new UIButton(UIKeys.UI_CREATOR_TOGGLE, (b) ->
        {
            UIToggle toggle = new UIToggle(UIKeys.UI_CREATOR_OPTION, null);
            toggle.wh(80, 20);
            this.spawn(toggle);
        });

        UIButton addCirculate = new UIButton(UIKeys.UI_CREATOR_CIRCULATE, (b) ->
        {
            UICirculate circ = new UICirculate(null);
            circ.addLabel(UIKeys.UI_CREATOR_MODE_A);
            circ.addLabel(UIKeys.UI_CREATOR_MODE_B);
            circ.wh(80, 20);
            this.spawn(circ);
        });

        /* Inputs */
        UIButton addTextbox = new UIButton(UIKeys.UI_CREATOR_TEXTBOX, (b) ->
        {
            UITextbox tb = new UITextbox(null);
            tb.setText(UIKeys.UI_CREATOR_TEXT_FIELD.get());
            tb.wh(100, 20);
            this.spawn(tb);
        });

        UIButton addTrackpad = new UIButton(UIKeys.UI_CREATOR_TRACKPAD, (b) ->
        {
            UITrackpad tp = new UITrackpad(null);
            tp.setValue(10);
            tp.wh(80, 20);
            this.spawn(tp);
        });

        UIButton addColor = new UIButton(UIKeys.UI_CREATOR_COLOR_PICKER, (b) ->
        {
            UIColor color = new UIColor(null).withAlpha();
            color.setColor(0xFFFF5555);
            color.wh(60, 20);
            this.spawn(color);
        });

        /* Typography */
        UIButton addLabel = new UIButton(UIKeys.UI_CREATOR_LABEL, (b) ->
        {
            UILabel label = UI.label(UIKeys.UI_CREATOR_LABEL_TEXT);
            label.wh(70, 14);
            this.spawn(label);
        });

        UIButton addText = new UIButton(UIKeys.UI_CREATOR_WRAPPED_TEXT, (b) ->
        {
            UIText text = new UIText();
            text.text(UIKeys.UI_CREATOR_MULTI_LINE_WRAPPED_DESCRIPTION_TEXT);
            text.wh(120, 36);
            this.spawn(text);
        });

        this.scroll.add(
            UI.label(UIKeys.UI_CREATOR_PRIMITIVES),
            UI.row(addShape, addImage),
            addContainer.marginBottom(UIConstants.SECTION_GAP),

            UI.label(UIKeys.UI_CREATOR_BUTTONS),
            UI.row(addBtn, addIconBtn),
            UI.row(addToggle, addCirculate).marginBottom(UIConstants.SECTION_GAP),

            UI.label(UIKeys.UI_CREATOR_INPUTS),
            addTextbox,
            UI.row(addTrackpad, addColor).marginBottom(UIConstants.SECTION_GAP),

            UI.label(UIKeys.UI_CREATOR_TYPOGRAPHY),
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
