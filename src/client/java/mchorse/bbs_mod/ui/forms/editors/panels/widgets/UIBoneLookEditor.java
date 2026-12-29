package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.cubic.ik.LookSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** How a bone looks at its target: whether it slides or turns, and how far. */
public class UIBoneLookEditor extends UIElement
{
    private final UIToggle slide;
    private final UITrackpad travel;
    private final UITrackpad minX;
    private final UITrackpad maxX;
    private final UITrackpad minY;
    private final UITrackpad maxY;
    private final UITrackpad angle;
    private final UIElement slideFields;
    private final UIElement angleRow;

    public UIBoneLookEditor(Supplier<LookSettings> reader, Consumer<LookSettings> editor, Runnable onChange)
    {
        this.slide = new UIToggle(UIKeys.FORMS_EDITORS_MODEL_IK_LOOK_SLIDE, (b) ->
        {
            editor.accept(reader.get().withSlide(b.getValue()));
            onChange.run();
        });
        this.slide.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_LOOK_SLIDE_TOOLTIP);
        this.travel = new UITrackpad((v) -> editor.accept(reader.get().withTravel(v.floatValue())));
        this.travel.limit(0D).values(0.1D).tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_LOOK_TRAVEL_TOOLTIP);
        this.minX = limit((v) -> editor.accept(reader.get().withSides(v.floatValue(), reader.get().maxX())), Colors.RED);
        this.maxX = limit((v) -> editor.accept(reader.get().withSides(reader.get().minX(), v.floatValue())), Colors.RED);
        this.minY = limit((v) -> editor.accept(reader.get().withHeights(v.floatValue(), reader.get().maxY())), Colors.GREEN);
        this.maxY = limit((v) -> editor.accept(reader.get().withHeights(reader.get().minY(), v.floatValue())), Colors.GREEN);
        this.angle = new UITrackpad((v) -> editor.accept(reader.get().withAngle(v.floatValue())));
        this.angle.limit(0D, 180D).degrees();

        this.slideFields = UI.column(UIConstants.MARGIN,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODEL_IK_LOOK_TRAVEL, this.travel),
            UI.label(UIKeys.FORMS_EDITORS_MODEL_IK_LOOK_SIDES),
            UI.row(this.minX, this.maxX),
            UI.label(UIKeys.FORMS_EDITORS_MODEL_IK_LOOK_HEIGHTS),
            UI.row(this.minY, this.maxY)
        );
        this.angleRow = UI.labelRow(UIKeys.FORMS_EDITORS_MODEL_IK_LOOK_ANGLE, this.angle);

        this.column(UIConstants.MARGIN).vertical().stretch();
        this.add(this.slide, this.slideFields, this.angleRow);
    }

    private static UITrackpad limit(Consumer<Double> callback, int color)
    {
        UITrackpad trackpad = new UITrackpad(callback).values(0.05D);

        trackpad.textbox.setColor(color);

        return trackpad;
    }

    public void update(LookSettings look, boolean enabled)
    {
        this.slide.setValue(look.slide());
        this.travel.setValue(look.travel());
        this.minX.setValue(look.minX());
        this.maxX.setValue(look.maxX());
        this.minY.setValue(look.minY());
        this.maxY.setValue(look.maxY());
        this.angle.setValue(look.angle());
        this.slideFields.setVisible(look.slide());
        this.angleRow.setVisible(!look.slide());

        for (UIElement element : new UIElement[] {this.slide, this.travel, this.minX, this.maxX, this.minY, this.maxY, this.angle})
        {
            element.setEnabled(enabled);
        }
    }
}
