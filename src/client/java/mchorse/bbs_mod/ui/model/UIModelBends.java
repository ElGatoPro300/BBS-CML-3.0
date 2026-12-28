package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.bend.BoneBend;
import mchorse.bbs_mod.cubic.bend.BoneBends;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.data.types.ByteType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/** The joints inside the bones of a model ({@code bends}): which bones bend, where and how far. One bone is edited at a time. */
final class UIModelBends
{
    private static final int HEIGHT = 120;
    private static final int MARKER_COLOR = 0xffffaa00;
    private static final IKey[] AXES = {IKey.constant("X"), IKey.constant("Y"), IKey.constant("Z")};

    private final IModelSettingsHost panel;
    /** Kept when the fields are made again (an undo), so the same bone stays open. */
    private String bone = "";
    private ModelSettings settings;
    private Model model;

    private final List<UIElement> jointFields = new ArrayList<>();
    private UIToggle enabled;
    private UIToggle follow;
    private UICirculate axis;
    private UIToggle positive;
    private UITrackpad offset;
    private UIToggle smooth;
    private UITrackpad size;
    private UIToggle[] around;
    private UIToggle[] inverted;
    private UITrackpad[] rest;
    private UITrackpad[] min;
    private UITrackpad[] max;
    private UITrackpad[] test;

    UIModelBends(IModelSettingsHost panel)
    {
        this.panel = panel;
    }

    /** @return the section of the bends of the model, or {@code null} when its bones cannot bend */
    UISection create(ModelSettings settings)
    {
        ModelInstance instance = BBSModClient.getModels().getModel(settings.getId());

        this.panel.preview().testBend("", new Vector3f());

        if (instance == null || !(instance.model instanceof Model cubic))
        {
            return null;
        }

        if (this.settings != settings || cubic.getGroup(this.bone) == null)
        {
            this.bone = "";
        }

        this.settings = settings;
        this.model = cubic;

        UIBoneTreeList bones = new UIBoneTreeList((selected) -> this.pick(selected.isEmpty() ? "" : selected.get(0)));

        bones.background();
        bones.fillBones(cubic, null);
        bones.markers((bone) -> this.hasJoint(bone) ? new UIBoneTreeList.Marker[] {new UIBoneTreeList.Marker(MARKER_COLOR, false)} : new UIBoneTreeList.Marker[0]);
        bones.setCurrent(this.bone);
        bones.h(HEIGHT);

        this.createFields();
        this.fill();

        UIToggle ikBones = new UIToggle(UIKeys.MODELS_BENDS_IK_BONES, (b) -> this.panel.change(() -> settings.ikBones.set(b.getValue())));

        ikBones.setValue(settings.ikBones.get());
        ikBones.tooltip(UIKeys.MODELS_BENDS_IK_BONES_TOOLTIP);

        return new UISection(UIKeys.MODELS_BENDS,
            ikBones,
            bones,
            this.enabled,
            UI.label(UIKeys.MODELS_BENDS_AXIS), this.axis, this.positive,
            UI.label(UIKeys.MODELS_BENDS_OFFSET), this.offset,
            this.smooth,
            UI.label(UIKeys.MODELS_BENDS_SIZE), this.size,
            UI.label(UIKeys.MODELS_BENDS_AROUND), UI.row(this.around),
            UI.label(UIKeys.MODELS_LOOK_AT_INVERT), UI.row(this.inverted),
            UI.label(UIKeys.MODELS_BENDS_REST), UI.row(this.rest),
            UI.label(UIKeys.MODELS_BENDS_MIN), UI.row(this.min),
            UI.label(UIKeys.MODELS_BENDS_MAX), UI.row(this.max),
            UI.label(UIKeys.MODELS_BENDS_TEST), UI.row(this.test),
            this.follow
        );
    }

    private void createFields()
    {
        this.jointFields.clear();

        this.enabled = new UIToggle(UIKeys.MODELS_BENDS_ENABLED, (b) -> this.setJoint(b.getValue()));
        this.enabled.tooltip(UIKeys.MODELS_BENDS_ENABLED_TOOLTIP);
        this.follow = new UIToggle(UIKeys.MODELS_BENDS_FOLLOW, (b) -> this.setFollow(b.getValue()));
        this.follow.tooltip(UIKeys.MODELS_BENDS_FOLLOW_TOOLTIP);

        this.axis = this.field(new UICirculate((b) -> this.edit((bend) ->
        {
            /* A position along another axis means nothing: the joint goes to the middle again */
            bend.axis = b.getValue();
            bend.offset = BoneBends.getCenter(this.getGroup(), bend);
        }, true)));

        for (IKey label : AXES)
        {
            this.axis.addLabel(label);
        }

        this.positive = this.field(new UIToggle(UIKeys.MODELS_BENDS_POSITIVE, (b) -> this.edit((bend) -> bend.positive = b.getValue(), false)));
        this.positive.tooltip(UIKeys.MODELS_BENDS_POSITIVE_TOOLTIP);
        this.offset = this.field(new UITrackpad((v) -> this.edit((bend) -> bend.offset = v.floatValue(), false)));
        this.offset.tooltip(UIKeys.MODELS_BENDS_OFFSET_TOOLTIP);
        this.smooth = this.field(new UIToggle(UIKeys.MODELS_BENDS_SMOOTH, (b) -> this.edit((bend) -> bend.smooth = b.getValue(), true)));
        this.smooth.tooltip(UIKeys.MODELS_BENDS_SMOOTH_TOOLTIP);
        this.size = this.field(new UITrackpad((v) -> this.edit((bend) -> bend.size = v.floatValue(), false)));
        this.size.limit(0D, 1000D).tooltip(UIKeys.MODELS_BENDS_SIZE_TOOLTIP);
        this.around = this.toggles((bend, i) -> bend.setEnabled(i, this.around[i].getValue()));
        this.inverted = this.toggles((bend, i) -> bend.setInverted(i, this.inverted[i].getValue()));
        this.rest = this.angles((bend) -> bend.rest);
        this.min = this.angles((bend) -> bend.min);
        this.max = this.angles((bend) -> bend.max);
        this.test = new UITrackpad[3];

        for (int i = 0; i < 3; i++)
        {
            this.test[i] = this.field(new UITrackpad((v) -> this.test()));
            this.test[i].degrees().tooltip(UIKeys.MODELS_BENDS_TEST_TOOLTIP);
        }
    }

    private <T extends UIElement> T field(T element)
    {
        this.jointFields.add(element);

        return element;
    }

    private UIToggle[] toggles(BiConsumer<BoneBend, Integer> setter)
    {
        UIToggle[] toggles = new UIToggle[3];

        for (int i = 0; i < 3; i++)
        {
            int component = i;

            toggles[i] = this.field(new UIToggle(AXES[i], (b) -> this.edit((bend) -> setter.accept(bend, component), true)));
        }

        return toggles;
    }

    private UITrackpad[] angles(Function<BoneBend, Vector3f> getter)
    {
        UITrackpad[] trackpads = new UITrackpad[3];

        for (int i = 0; i < 3; i++)
        {
            int component = i;

            trackpads[i] = this.field(new UITrackpad((v) -> this.edit((bend) -> getter.apply(bend).setComponent(component, v.floatValue()), false)));
            trackpads[i].degrees();
        }

        return trackpads;
    }

    private ModelGroup getGroup()
    {
        return this.model.getGroup(this.bone);
    }

    private boolean hasJoint(String bone)
    {
        BoneBend bend = this.read(this.model.getGroup(bone));

        return bend != null && bend.bends();
    }

    /** The bend of a bone as the edited settings have it. */
    private BoneBend read(ModelGroup group)
    {
        return group == null ? null : BoneBends.read(group, this.settings.bends.get());
    }

    private void pick(String bone)
    {
        this.bone = bone;
        this.fill();
    }

    private void fill()
    {
        ModelGroup group = this.getGroup();
        BoneBend bend = this.read(group);
        boolean bends = bend != null && bend.bends();

        this.enabled.setEnabled(group != null);
        this.enabled.setValue(bends);
        this.follow.setEnabled(group != null && group.parent != null);
        this.follow.setValue(group == null || this.settings.bendFollow.get().getBool(this.bone, group.importedFollow));

        for (UIElement field : this.jointFields)
        {
            field.setEnabled(bends);
        }

        BoneBend shown = bend == null ? new BoneBend() : bend;

        this.axis.setValue(shown.axis);
        this.positive.setValue(shown.positive);
        this.offset.setValue(shown.offset);
        this.smooth.setValue(shown.smooth);
        this.size.setValue(shown.size);
        /* A corner has no length; only its twist is spread */
        this.size.setEnabled(bends && (shown.smooth || shown.isEnabled(shown.axis)));

        for (int i = 0; i < 3; i++)
        {
            this.around[i].setValue(shown.isEnabled(i));
            this.inverted[i].setValue(shown.isInverted(i));
            this.rest[i].setValue(shown.rest.get(i));
            this.min[i].setValue(shown.min.get(i));
            this.max[i].setValue(shown.max.get(i));
            this.test[i].setValue(0D);

            for (UITrackpad angle : new UITrackpad[] {this.rest[i], this.min[i], this.max[i], this.test[i]})
            {
                angle.setEnabled(bends && shown.isEnabled(i));
            }
        }

        this.test();
    }

    private void edit(Consumer<BoneBend> edit, boolean refill)
    {
        ModelGroup group = this.getGroup();
        BoneBend bend = this.read(group);

        if (bend == null)
        {
            return;
        }

        edit.accept(bend);
        this.panel.change(() -> this.settings.bends.merge(this.bone, bend.toData().asMap()));

        if (refill)
        {
            this.fill();
        }
    }

    private void setJoint(boolean joint)
    {
        ModelGroup group = this.getGroup();

        if (group == null)
        {
            return;
        }

        boolean imported = group.importedJoint != null && group.importedJoint.bends();

        this.panel.change(() ->
        {
            if (joint == imported)
            {
                this.settings.bends.remove(this.bone);
            }
            else
            {
                /* The file of the model has a bend here: one around no axis takes its place */
                this.settings.bends.put(this.bone, (joint ? BoneBends.createDefault(group) : new BoneBend()).toData());
            }
        });
        this.fill();
    }

    private void setFollow(boolean follow)
    {
        ModelGroup group = this.getGroup();

        if (group == null)
        {
            return;
        }

        this.panel.change(() ->
        {
            if (follow == group.importedFollow)
            {
                this.settings.bendFollow.remove(this.bone);
            }
            else
            {
                this.settings.bendFollow.put(this.bone, new ByteType(follow));
            }
        });
    }

    private void test()
    {
        this.panel.preview().testBend(this.bone, new Vector3f(
            (float) this.test[0].getValue(),
            (float) this.test[1].getValue(),
            (float) this.test[2].getValue()
        ));
    }
}
