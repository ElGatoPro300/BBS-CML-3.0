package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.ik.RigBones;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.bones.UIBoneTreeList;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The controls a model gets for its eyes ({@code ik_looks}) and for the curves of its chains ({@code ik_curves}). */
final class UIModelRigBones extends UIElement
{
    private static final int HEIGHT = 100;
    private static final int MARKER_COLOR = 0xff00ffff;
    private static final int DEFAULT_POINTS = 4;

    private final IModelSettingsHost panel;
    private final ModelSettings settings;
    private final Model model;
    private final UIBoneTreeList eyes;
    private final UIBoneTreeList chains;
    private final UITrackpad points;
    private final UIText empty = new UIText(UIKeys.MODELS_BENDS_IK_CURVES_EMPTY).color(Colors.LIGHTER_GRAY, true);
    private String chain = "";

    UIModelRigBones(IModelSettingsHost panel, ModelSettings settings, Model model)
    {
        this.panel = panel;
        this.settings = settings;
        this.model = model;

        UIToggle looks = new UIToggle(UIKeys.MODELS_BENDS_IK_LOOKS, (b) -> this.turnLooks(b.getValue()));

        looks.tooltip(UIKeys.MODELS_BENDS_IK_LOOKS_TOOLTIP);
        looks.setValue(!settings.ikLooks.get().isEmpty());

        this.eyes = new UIBoneTreeList((checked) -> this.setLooks(checked)).checks();
        this.eyes.background();
        this.eyes.fillBones(model, null);
        this.eyes.setCurrent(new ArrayList<>(settings.ikLooks.get()));
        this.eyes.h(HEIGHT);
        this.eyes.setVisible(looks.getValue());

        UIToggle curves = new UIToggle(UIKeys.MODELS_BENDS_IK_CURVES, (b) -> this.turnCurves(b.getValue()));

        curves.tooltip(UIKeys.MODELS_BENDS_IK_CURVES_TOOLTIP);
        curves.setValue(!settings.ikCurves.get().isEmpty());

        this.chains = new UIBoneTreeList((selected) -> this.pick(selected.isEmpty() ? "" : selected.get(0)));
        this.chains.background();
        this.chains.markers((bone) -> this.getPoints(bone) > 0 ? new UIBoneTreeList.Marker[] {new UIBoneTreeList.Marker(MARKER_COLOR, false)} : new UIBoneTreeList.Marker[0]);
        this.chains.fillBones(model, this.getShort());
        this.chains.h(HEIGHT);

        this.points = new UITrackpad((v) -> this.setPoints(v.intValue()));
        this.points.limit(0D, RigBones.MAX_POINTS, true);

        this.column(UIConstants.MARGIN).vertical().stretch();
        this.add(looks, this.eyes, curves, this.empty, this.chains, UI.labelRow(UIKeys.MODELS_BENDS_IK_CURVES_POINTS, this.points));
        this.pick("");
        this.showChains(curves.getValue());
    }

    /** The bones that do not end a chain long enough to follow a curve. */
    private Set<String> getShort()
    {
        Set<String> hidden = new HashSet<>();

        for (ModelGroup group : this.model.getOrderedGroups())
        {
            boolean ends = group.children.stream().allMatch((child) -> child.limbPart);

            if (group.limbPart || this.getPoints(group.id) == 0 && (!ends || RigBones.getChain(group).size() < RigBones.MIN_CHAIN))
            {
                hidden.add(group.id);
            }
        }

        return hidden;
    }

    private void turnLooks(boolean on)
    {
        List<String> checked = on ? RigBones.findEyes(this.model) : List.of();

        this.setLooks(checked);
        this.eyes.setCurrent(new ArrayList<>(checked));
        this.eyes.setVisible(on);
        this.getParentContainer().resize();
    }

    private void setLooks(List<String> checked)
    {
        this.panel.change(() -> this.settings.ikLooks.set(new HashSet<>(checked)));
    }

    private void turnCurves(boolean on)
    {
        if (!on)
        {
            this.panel.change(() ->
            {
                for (String tip : List.copyOf(this.settings.ikCurves.get().keys()))
                {
                    this.settings.ikCurves.remove(tip);
                }
            });
        }

        this.pick("");
        this.showChains(on);
        this.getParentContainer().resize();
    }

    private void showChains(boolean shown)
    {
        /* The arms and the legs of most models are too short: an empty box would not say why */
        boolean any = !this.chains.getList().isEmpty();

        this.empty.setVisible(shown && !any);
        this.chains.setVisible(shown && any);
        this.points.getParent().setVisible(shown && any);
    }

    /** Picking a chain that has no points gives it some. */
    private void pick(String bone)
    {
        this.chain = bone;
        this.points.setEnabled(!bone.isEmpty());

        if (!bone.isEmpty() && this.getPoints(bone) == 0)
        {
            this.setPoints(DEFAULT_POINTS);
        }

        this.points.setValue(this.getPoints(bone));
    }

    private int getPoints(String bone)
    {
        return this.settings.ikCurves.get().getInt(bone);
    }

    private void setPoints(int points)
    {
        this.panel.change(() ->
        {
            if (points <= 0)
            {
                this.settings.ikCurves.remove(this.chain);
            }
            else
            {
                this.settings.ikCurves.put(this.chain, new IntType(points));
            }
        });
    }
}
