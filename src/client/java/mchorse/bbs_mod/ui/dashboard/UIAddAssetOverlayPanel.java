package mchorse.bbs_mod.ui.dashboard;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.ContentType;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.DataPath;

import java.util.Arrays;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * What to call a new asset and where to put it.
 *
 * <p>Three things stated plainly: what is being made, what to call it, and which folder
 * it goes in. The row that was clicked already answered the first, so it comes in
 * already picked, but it is a dropdown rather than a label because arriving at this
 * window having meant the other one is not worth starting over for. The folder is
 * picked in a window of its own rather than typed as part of the name, so a path
 * cannot be half typed into existence.</p>
 */
public class UIAddAssetOverlayPanel extends UIWindowOverlayPanel
{
    private static final int PADDING = 10;
    private static final int ROW_H = 20;
    /** Rows of one window, not sections of a page: close enough to read as a group. */
    private static final int ROW_GAP = 6;
    private static final int LABEL_W = 84;
    private static final int GAP = 4;
    private static final int BUTTON_W = 104;
    private static final int ROWS = 3;
    /** Rows, then a breath, then the buttons: the window is exactly as tall as that. */
    private static final int BUTTON_GAP = 12;

    public static final int W = 268;
    public static final int H = TITLE_H + PADDING * 2
        + ROW_H * ROWS + ROW_GAP * (ROWS - 1) + BUTTON_GAP + ROW_H;

    /** What this window can make, in the order the dropdown offers them. */
    private static final List<ContentType> TYPES =
        Arrays.asList(ContentType.FILMS, ContentType.PARTICLES);

    private final BiConsumer<ContentType, String> callback;

    private final UITextbox name;
    private final UIButton folder;

    private ContentType type;
    private DataPath target;

    public UIAddAssetOverlayPanel(ContentType type, DataPath folder, BiConsumer<ContentType, String> callback)
    {
        super(UIKeys.GENERAL_ADD);

        this.type = type;
        this.callback = callback;
        this.target = folder == null ? DataPath.EMPTY.copy() : folder.copy();

        UILabel typeLabel = this.field(UIKeys.ADD_TYPE, 0);
        UIDropdown typeValue = new UIDropdown((b) -> this.setType(TYPES.get(b.getValue())));

        for (ContentType option : TYPES)
        {
            typeValue.addLabel(labelFor(option));
        }

        typeValue.setValue(Math.max(0, TYPES.indexOf(type)));
        typeValue.relative(this.content).x(PADDING + LABEL_W).y(this.rowY(0))
            .w(1F, -(PADDING * 2 + LABEL_W)).h(ROW_H);

        UILabel nameLabel = this.field(UIKeys.ADD_NAME, 1);

        this.name = new UITextbox(null);
        this.name.filename();
        /* Its chrome comes from the window, the same as every other field in one */
        this.name.noBorder().background(false);
        this.name.relative(this.content).x(PADDING + LABEL_W).y(this.rowY(1))
            .w(1F, -(PADDING * 2 + LABEL_W)).h(ROW_H);

        UILabel folderLabel = this.field(UIKeys.ADD_FOLDER, 2);

        this.folder = new UIButton(IKey.EMPTY, (b) -> this.pickFolder());
        this.folder.relative(this.content).x(PADDING + LABEL_W).y(this.rowY(2))
            .w(1F, -(PADDING * 2 + LABEL_W)).h(ROW_H);

        UIButton confirm = new UIButton(UIKeys.GENERAL_CONFIRM, (b) -> this.confirm());
        UIButton cancel = new UIButton(UIKeys.GENERAL_CANCEL, (b) -> this.close());

        confirm.relative(this.content).x(0.5F, -GAP / 2).y(1F, -PADDING).wh(BUTTON_W, ROW_H).anchor(1F, 1F);
        cancel.relative(this.content).x(0.5F, GAP / 2).y(1F, -PADDING).wh(BUTTON_W, ROW_H).anchor(0F, 1F);

        this.content.add(typeLabel, typeValue, nameLabel,
            new UIRenderable(this::renderName), this.name,
            folderLabel, this.folder, confirm, cancel);

        this.updateFolder();
    }

    private void renderName(UIContext context)
    {
        this.renderField(context, this.name.area, this.name.isFocused());
    }

    /** Singular, because this is one asset being made rather than a list of them. */
    private static IKey labelFor(ContentType type)
    {
        return type == ContentType.PARTICLES ? UIKeys.ADD_PARTICLE : UIKeys.ADD_FILM;
    }

    private UILabel field(IKey label, int row)
    {
        UILabel element = UI.label(label);

        element.labelAnchor(0F, 0.5F);
        element.relative(this.content).xy(PADDING, this.rowY(row)).w(LABEL_W).h(ROW_H);

        return element;
    }

    private int rowY(int row)
    {
        return PADDING + row * (ROW_H + ROW_GAP);
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        parent.getContext().focus(this.name);
    }

    /* Actions */

    /**
     * Change what is being made. The folder goes back to the root with it: it was
     * chosen out of the other repository and need not exist in this one.
     */
    private void setType(ContentType type)
    {
        if (type == null || type == this.type)
        {
            return;
        }

        this.type = type;
        this.target = DataPath.EMPTY.copy();

        this.updateFolder();
    }

    private void pickFolder()
    {
        UIOverlay.addOverlay(this.getContext(),
            new UISelectFolderOverlayPanel(this.type, this.target, (picked) ->
            {
                this.target = picked;
                this.updateFolder();
            }),
            UISelectFolderOverlayPanel.W, UISelectFolderOverlayPanel.H);
    }

    private void updateFolder()
    {
        this.folder.label = this.target.strings.isEmpty()
            ? UIKeys.ADD_ROOT
            : IKey.raw("/" + this.target.toString());
    }

    @Override
    public void confirm()
    {
        String name = this.name.getText();

        if (name.trim().isEmpty())
        {
            this.getContext().notifyError(UIKeys.PANELS_MODALS_EMPTY);

            return;
        }

        if (this.callback != null)
        {
            this.callback.accept(this.type, this.target.getChild(name).toString());
        }

        this.close();
    }
}
