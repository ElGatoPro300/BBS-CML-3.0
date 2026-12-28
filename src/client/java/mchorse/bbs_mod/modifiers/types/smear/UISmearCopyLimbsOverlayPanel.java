package mchorse.bbs_mod.modifiers.types.smear;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ui.limb.ModifierLimbChooser;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/** The window that says which limbs of a Smear Frames leave copies, when they are not the ones that smear. */
final class UISmearCopyLimbsOverlayPanel extends UIOverlayPanel
{
    static final int WIDTH = 380;
    static final float HEIGHT = 0.7F;

    private static final int MARGIN = 6;
    private static final int FOOTER = 32;

    private final ModifierLimbChooser chooser;
    private final Consumer<Set<String>> callback;

    UISmearCopyLimbsOverlayPanel(Form form, Set<String> limbs, Consumer<Set<String>> callback)
    {
        super(SmearLabels.own("copy_limbs_title"));

        this.callback = callback;
        this.chooser = new ModifierLimbChooser(form, limbs, () -> {});

        UIScrollView rows = UI.scrollView(5, MARGIN, new UIText().text(SmearLabels.own("copy_limbs_intro")), this.chooser.selector);
        UIButton confirm = new UIButton(UIKeys.GENERAL_OK, (b) -> this.confirm());

        rows.relative(this.content).w(1F).h(1F, -FOOTER);
        confirm.relative(this.content).x(0.5F).y(1F, -MARGIN).w(100).anchor(0.5F, 1F);
        this.content.add(rows, confirm);
        this.chooser.open();
    }

    @Override
    public void confirm()
    {
        this.close();
        this.callback.accept(new HashSet<>(this.chooser.limbs()));
    }
}
