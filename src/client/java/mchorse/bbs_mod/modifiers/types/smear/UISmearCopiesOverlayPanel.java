package mchorse.bbs_mod.modifiers.types.smear;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.smear.SmearCopies;
import mchorse.bbs_mod.modifiers.types.motion.MotionLabels;
import mchorse.bbs_mod.modifiers.ui.limb.ModifierLimbChooser;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierLimbTreeFiller;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

/** The window of {@link SmearCopiesMenu}: what leaves copies, how many and how far apart, and what of it is animated. */
final class UISmearCopiesOverlayPanel extends UIOverlayPanel
{
    private static final int MARGIN = 6;
    private static final int FOOTER = 32;
    /** Each one draws all of it again. */
    private static final int MAX_COPIES = 100;

    private final Form form;
    private final ModifierLimbChooser chooser;
    private final UIText parts = new UIText().text(SmearLabels.own("copies_parts")).color(Colors.ORANGE, true);
    private final UITrackpad copies = new UITrackpad();
    private final UITrackpad separation = new UITrackpad();
    private final Map<SmearCopies.Value, UIToggle> values = new EnumMap<>(SmearCopies.Value.class);
    private final UIButton confirm;
    private final UIScrollView rows;
    private final Consumer<SmearCopies.Choice> callback;

    UISmearCopiesOverlayPanel(Form form, SmearCopies edit, Consumer<SmearCopies.Choice> callback)
    {
        super(SmearLabels.own("copies_title"));

        this.form = form;
        this.callback = callback;
        /* What hangs from a marked bone goes along with it, and comes back when it is applied */
        this.chooser = new ModifierLimbChooser(form, ModifierLimbTreeFiller.outermost(form, edit.limbs()), this::sync);
        this.copies.limit(1D, MAX_COPIES, true);
        this.copies.setValue(edit.copies());
        this.separation.limit(0D);
        this.separation.setValue(edit.separation());
        this.separation.setEnabled(!edit.isSeparationKeyed());
        this.separation.tooltip(SmearLabels.tip("copies_separation"));
        this.confirm = new UIButton(UIKeys.GENERAL_OK, (b) -> this.confirm());
        this.rows = UI.scrollView(
            5, MARGIN, new UIText().text(SmearLabels.own("copies_intro")), this.chooser.selector, this.parts,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_TRAIL_COPIES, this.copies),
            UI.labelRow(SmearLabels.own("copies_separation"), this.separation),
            UI.label(MotionLabels.own("by_limb_animate"))
        );

        Set<SmearCopies.Value> animated = edit.values();

        for (SmearCopies.Value value : SmearCopies.Value.values())
        {
            String id = "copies_" + value.name().toLowerCase(Locale.ROOT);
            UIToggle toggle = new UIToggle(SmearLabels.own(id), animated.contains(value), null);

            toggle.tooltip(SmearLabels.tip(id));
            this.values.put(value, toggle);
            this.rows.add(toggle);
        }

        this.rows.relative(this.content).w(1F).h(1F, -FOOTER);
        this.confirm.relative(this.content).x(0.5F).y(1F, -MARGIN).w(100).anchor(0.5F, 1F);
        this.content.add(this.rows, this.confirm);
        this.chooser.open();
    }

    private void sync()
    {
        Set<String> limbs = this.chooser.limbs();
        boolean parts = !limbs.stream().allMatch(SmearCopies::isOwn);

        this.confirm.setEnabled(this.canConfirm());

        if (parts != this.parts.isVisible())
        {
            this.parts.setVisible(parts);
            this.rows.resize();
        }
    }

    /** With no limb it is the whole form. With only the ones of a body part there would be nothing to copy. */
    private boolean canConfirm()
    {
        return this.chooser.limbs().isEmpty() || this.chooser.limbs().stream().anyMatch(SmearCopies::isOwn);
    }

    @Override
    public void confirm()
    {
        if (!this.canConfirm())
        {
            return;
        }

        Set<SmearCopies.Value> chosen = EnumSet.noneOf(SmearCopies.Value.class);

        this.values.forEach((value, toggle) ->
        {
            if (toggle.getValue())
            {
                chosen.add(value);
            }
        });

        Set<String> limbs = new TreeSet<>(this.chooser.limbs());
        SmearCopies.Choice choice = new SmearCopies.Choice(
            limbs, ModifierLimbTreeFiller.whole(this.form, limbs), ModifierLimbTreeFiller.outermost(this.form, limbs), (int) this.copies.getValue(), (float) this.separation.getValue(), chosen
        );

        this.close();
        this.callback.accept(choice);
    }
}
