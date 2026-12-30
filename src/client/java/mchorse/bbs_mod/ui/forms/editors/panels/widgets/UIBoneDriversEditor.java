package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.cubic.ik.BoneDriver;
import mchorse.bbs_mod.cubic.ik.DriverChannel;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.bones.UIBonePicker;
import mchorse.bbs_mod.ui.utils.bones.UIBonePickerContextMenu;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/** What a bone copies from its controls: one block of fields for each. */
public class UIBoneDriversEditor extends UIElement
{
    private static final IKey[] KINDS = {UIKeys.TRANSFORMS_TRANSLATE, UIKeys.TRANSFORMS_ROTATE, UIKeys.TRANSFORMS_SCALE, UIKeys.POSE_BEND};
    private static final IKey[] AXES = {UIKeys.GENERAL_X, UIKeys.GENERAL_Y, UIKeys.GENERAL_Z};

    private final Supplier<List<BoneDriver>> reader;
    private final Consumer<List<BoneDriver>> editor;
    private final BiConsumer<UIBonePickerContextMenu, String> menu;
    private final Predicate<String> exists;
    private final Runnable onResize;
    private final UIElement blocks = UI.column(UIConstants.MARGIN);
    private final UIButton add;

    /** What the fields show. An edit of a number changes it too, so the field that is being dragged is not made again. */
    private List<BoneDriver> shown;

    public UIBoneDriversEditor(Supplier<List<BoneDriver>> reader, Consumer<List<BoneDriver>> editor, BiConsumer<UIBonePickerContextMenu, String> menu, Predicate<String> exists, Runnable onResize)
    {
        this.reader = reader;
        this.editor = editor;
        this.menu = menu;
        this.exists = exists;
        this.onResize = onResize;
        this.add = new UIButton(UIKeys.GENERAL_ADD, (b) -> this.edit((drivers) -> drivers.add(BoneDriver.DEFAULT), true));

        this.column(UIConstants.MARGIN).vertical().stretch();
        this.add(this.blocks, this.add);
    }

    private void edit(Consumer<List<BoneDriver>> edit, boolean refill)
    {
        List<BoneDriver> drivers = new ArrayList<>(this.reader.get());

        edit.accept(drivers);
        this.editor.accept(List.copyOf(drivers));

        if (refill)
        {
            this.update(this.add.isEnabled());
            this.onResize.run();
        }
        else
        {
            this.shown = this.reader.get();
        }
    }

    private void edit(int index, UnaryOperator<BoneDriver> edit, boolean refill)
    {
        this.edit((drivers) -> drivers.set(index, edit.apply(drivers.get(index))), refill);
    }

    public void update(boolean enabled)
    {
        List<BoneDriver> drivers = this.reader.get();

        this.add.setEnabled(enabled);

        if (drivers.equals(this.shown))
        {
            return;
        }

        this.shown = drivers;
        this.blocks.removeAll();

        for (int i = 0; i < drivers.size(); i++)
        {
            this.blocks.add(this.createBlock(i, drivers.get(i)));
        }
    }

    private UIElement createBlock(int index, BoneDriver driver)
    {
        String control = driver.control();
        UIBonePicker picker = new UIBonePicker((bone) -> this.edit(index, (d) -> d.withControl(bone), true));
        UIIcon remove = new UIIcon(Icons.REMOVE, (b) -> this.edit((drivers) -> drivers.remove(index), true));

        picker.menu((menu) -> this.menu.accept(menu, control));
        picker.setLabel(IKey.raw(control.isEmpty() ? "-" : control + (this.exists.test(control) ? "" : UIKeys.FORMS_EDITORS_MODEL_IK_DRIVERS_MISSING.get())));
        picker.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_DRIVERS_CONTROL);
        remove.tooltip(UIKeys.GENERAL_REMOVE);

        UIElement header = new UIElement();

        header.row(UIConstants.MARGIN).preferred(0).height(UIConstants.CONTROL_HEIGHT);
        header.add(picker, remove.w(UIConstants.CONTROL_HEIGHT));

        UITrackpad factor = this.number(driver.factor(), (v) -> this.edit(index, (d) -> d.withFactor(v.floatValue()), false));
        UITrackpad min = this.number(driver.min(), (v) -> this.edit(index, (d) -> d.withLimits(v.floatValue(), d.max()), false));
        UITrackpad max = this.number(driver.max(), (v) -> this.edit(index, (d) -> d.withLimits(d.min(), v.floatValue()), false));

        factor.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_DRIVERS_FACTOR_TOOLTIP);
        min.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_MIN);
        max.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_MAX);

        UIToggle shared = new UIToggle(UIKeys.FORMS_EDITORS_MODEL_IK_DRIVERS_SHARED, driver.shared(), (b) -> this.edit(index, (d) -> d.withShared(b.getValue()), false));

        shared.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_DRIVERS_SHARED_TOOLTIP);

        return UI.column(UIConstants.MARGIN,
            header,
            UI.label(UIKeys.FORMS_EDITORS_MODEL_IK_DRIVERS_FROM),
            this.createChannel(driver.from(), (channel) -> this.edit(index, (d) -> d.withFrom(channel), false)),
            UI.label(UIKeys.FORMS_EDITORS_MODEL_IK_DRIVERS_TO),
            this.createChannel(driver.to(), (channel) -> this.edit(index, (d) -> d.withTo(channel), false)),
            UI.labelRow(UIKeys.FORMS_EDITORS_MODEL_IK_DRIVERS_FACTOR, factor),
            UI.row(min, max),
            shared
        ).marginBottom(UIConstants.SECTION_GAP);
    }

    private UITrackpad number(float value, Consumer<Double> callback)
    {
        UITrackpad trackpad = new UITrackpad(callback).values(0.05D);

        trackpad.setValue(value);

        return trackpad;
    }

    private UIElement createChannel(DriverChannel channel, Consumer<DriverChannel> callback)
    {
        UICirculate[] parts = new UICirculate[2];
        Consumer<UICirculate> change = (b) -> callback.accept(DriverChannel.of(DriverChannel.Kind.values()[parts[0].getValue()], parts[1].getValue()));

        parts[0] = new UICirculate(change);
        parts[1] = new UICirculate(change);

        for (IKey kind : KINDS)
        {
            parts[0].addLabel(kind);
        }

        for (IKey axis : AXES)
        {
            parts[1].addLabel(axis);
        }

        parts[0].setValue(channel.getKind().ordinal());
        parts[1].setValue(channel.getAxis());

        return UI.row(parts[0], parts[1]);
    }
}
