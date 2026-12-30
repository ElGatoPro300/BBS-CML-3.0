package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.camera.clips.overwrite.KeyframeClip;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIChainKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPathPointsKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPoseKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPoseTransformKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UITransformKeyframeFactory;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public class UIKeyframeEditor extends UIElement
{
    public static final int[] COLORS = {Colors.RED, Colors.GREEN, Colors.BLUE, Colors.CYAN, Colors.MAGENTA, Colors.YELLOW, Colors.LIGHTEST_GRAY & 0xffffff, Colors.DEEP_PINK};

    /** Fixed top offset (px) for the parameters panel when target is set (space for drag icon). */
    private static final int EDIT_PANEL_TOP_OFFSET_PX = 20;

    public UIKeyframes view;
    public UIKeyframeFactory editor;

    private UIElement target;
    private UIElement editPanel;
    private Supplier<Integer> editPanelTopOffsetPx;
    private Runnable pickListener;
    private Consumer<UIElement> mountListener;
    private Runnable unmountListener;
    private Function<Keyframe, UIElement> editPanelProvider;
    private boolean timelineVisible = true;
    private boolean propertiesVisible = true;
    private boolean sidePanelOnDemand;

    public UIKeyframeEditor(Function<Consumer<Keyframe>, UIKeyframes> factory)
    {
        this.view = factory.apply(this::pickKeyframe);
        this.view.changed(() ->
        {
            if (this.editor != null)
            {
                this.editor.update();
            }
        });

        this.add(this.view.full(this).w(1F, -140));
    }

    /**
     * The side panel of the picked keyframe takes its room only while a keyframe is picked; with none, the view has all the width. By default
     * the room is always kept (the panel can be mounted mid-render).
     */
    public UIKeyframeEditor sidePanelOnDemand()
    {
        this.sidePanelOnDemand = true;
        this.updateViewWidth();

        return this;
    }

    private void updateViewWidth()
    {
        if (this.sidePanelOnDemand && this.target == null)
        {
            this.view.w(1F, this.editPanel != null ? -140 : 0);
        }
    }

    public UIKeyframeEditor target(UIElement target)
    {
        this.target = target;

        this.view.resetFlex().full(this).w(1F);

        return this;
    }

    /** Whether the panel of the picked keyframe goes to another place, and not beside the view. */
    public boolean hasTarget()
    {
        return this.target != null;
    }

    /** Called right after a side panel is mounted and laid out, before anything is drawn (a frame can mount one mid-render). */
    public UIKeyframeEditor mountListener(Consumer<UIElement> mountListener)
    {
        this.mountListener = mountListener;

        return this;
    }

    /** Called when the side panel that was mounted is taken away (the key was deselected, another one was picked, or the editor left). */
    public UIKeyframeEditor unmountListener(Runnable unmountListener)
    {
        this.unmountListener = unmountListener;

        return this;
    }

    public UIKeyframeEditor pickListener(Runnable pickListener)
    {
        this.pickListener = pickListener;

        return this;
    }

    /**
     * When set, used instead of {@link UIKeyframeFactory#createPanel} if it
     * returns a non-null element for the picked keyframe (e.g. modifier inspector).
     */
    public UIKeyframeEditor editPanelProvider(Function<Keyframe, UIElement> provider)
    {
        this.editPanelProvider = provider;

        return this;
    }

    /** Optional: supply top offset in px for the parameters panel (e.g. 0 when layout locked). */
    public UIKeyframeEditor editPanelTopOffset(Supplier<Integer> supplier)
    {
        this.editPanelTopOffsetPx = supplier;
        return this;
    }

    private int getEditPanelTopOffsetPx()
    {
        return this.editPanelTopOffsetPx != null ? this.editPanelTopOffsetPx.get() : EDIT_PANEL_TOP_OFFSET_PX;
    }

    /** @return the side panel mounted for the picked key (or the one shown by {@link #showEditPanel}), or {@code null} */
    public UIElement getEditPanel()
    {
        return this.editPanel;
    }

    private void clearEditPanel()
    {
        UIKeyframeFactory.saveScroll(this.editor);

        if (this.editPanel != null)
        {
            this.editPanel.removeFromParent();
            this.editPanel = null;

            if (this.unmountListener != null)
            {
                this.unmountListener.run();
            }
        }

        this.editor = null;
    }

    private void mountEditPanel(UIElement panel)
    {
        this.editPanel = panel;

        if (this.target != null)
        {
            int top = this.getEditPanelTopOffsetPx();

            panel.relative(this.target).x(0).y(0, top).w(1F).h(1F, -top);
            this.target.add(panel);
            this.target.resize();
        }
        else
        {
            panel.relative(this).x(1F, -140).w(140).h(1F);
            this.add(panel);
        }

        panel.setVisible(this.propertiesVisible);
    }

    /**
     * Mount an edit panel without a picked {@link Keyframe} (e.g. modifier
     * track label click with empty channels).
     */
    public void showEditPanel(UIElement panel)
    {
        this.clearEditPanel();

        if (panel == null)
        {
            this.updateViewWidth();
            this.resize();

            return;
        }

        if (panel instanceof UIKeyframeFactory factory)
        {
            this.editor = factory;
            this.view.posePending.configure(this.editor);
        }

        this.mountEditPanel(panel);
        this.updateViewWidth();

        if (this.pickListener != null)
        {
            this.pickListener.run();
        }

        this.resize();
        this.notifyMounted();
    }

    private void notifyMounted()
    {
        if (this.mountListener != null && this.editPanel != null)
        {
            this.mountListener.accept(this.editPanel);
        }
    }

    private void pickKeyframe(Keyframe keyframe)
    {
        this.clearEditPanel();

        if (keyframe != null)
        {
            UIElement panel = this.editPanelProvider != null ? this.editPanelProvider.apply(keyframe) : null;

            if (panel == null)
            {
                this.editor = UIKeyframeFactory.createPanel(keyframe, this.view);
                this.view.posePending.configure(this.editor);
                panel = this.editor;
            }
            else if (panel instanceof UIKeyframeFactory factory)
            {
                this.editor = factory;
                this.view.posePending.configure(this.editor);
            }

            if (panel != null)
            {
                this.mountEditPanel(panel);
            }

            this.updateViewWidth();

            if (this.pickListener != null)
            {
                this.pickListener.run();
            }

            this.resize();
            this.notifyMounted();
        }

        this.updateViewWidth();
        this.resize();
    }

    @Override
    public void removeFromParent()
    {
        this.view.posePending.clear();

        if (this.editPanel != null && this.target != null)
        {
            this.editPanel.removeFromParent();

            if (this.unmountListener != null)
            {
                this.unmountListener.run();
            }
        }

        super.removeFromParent();
    }

    @Override
    public void setVisible(boolean visible)
    {
        super.setVisible(visible);

        if (this.editPanel != null && this.target != null)
        {
            this.editPanel.setVisible(visible && this.propertiesVisible);
        }
    }

    public void setTimelineVisible(boolean visible)
    {
        this.timelineVisible = visible;
        this.view.setVisible(visible);
    }

    public void setPropertiesVisible(boolean visible)
    {
        this.propertiesVisible = visible;

        if (this.editPanel != null)
        {
            this.editPanel.setVisible(visible);
        }
    }

    /** Re-applies edit panel position (e.g. after layout lock toggle). */
    public void refreshEditPanelOffset()
    {
        if (this.editPanel != null && this.target != null)
        {
            int top = this.getEditPanelTopOffsetPx();

            this.editPanel.relative(this.target).x(0).y(0, top).w(1F).h(1F, -top);
            this.target.resize();
            this.resize();
        }
    }

    public void setChannel(KeyframeChannel channel, int color)
    {
        this.view.removeAllSheets();
        this.view.addSheet(new UIKeyframeSheet(color, false, channel, null));

        this.pickKeyframe(null);
    }

    /** One sheet per channel, coloured in order; the channels' own ids name the tracks. */
    public void setChannels(KeyframeChannel[] channels)
    {
        this.view.removeAllSheets();

        for (int i = 0; i < channels.length; i++)
        {
            this.view.addSheet(new UIKeyframeSheet(COLORS[i % COLORS.length], false, channels[i], null));
        }

        this.view.organizeTracks();
        this.pickKeyframe(null);
    }

    public void setClip(KeyframeClip clip)
    {
        this.view.removeAllSheets();

        for (int i = 0; i < clip.channels.length; i++)
        {
            KeyframeChannel channel = clip.channels[i];

            this.view.addSheet(new UIKeyframeSheet(COLORS[i], false, channel, null));
        }

        this.view.organizeTracks();
        this.pickKeyframe(null);
    }

    public UIKeyframeSheet getSheet(Keyframe keyframe)
    {
        if (keyframe == null)
        {
            return null;
        }

        for (UIKeyframeSheet sheet : this.view.getGraph().getSheets())
        {
            if (sheet.channel == keyframe.getParent())
            {
                return sheet;
            }
        }

        return null;
    }

    public Pair<String, TransformSpace> getBone()
    {
        UIKeyframeFactory editor = this.editor;
        String bone = null;
        TransformSpace space = TransformSpace.LOCAL;

        if (editor instanceof UIPoseKeyframeFactory pose)
        {
            UIKeyframeSheet sheet = this.getSheet(editor.getKeyframe());
            String currentFirst = pose.poseEditor.groups.getCurrentFirst();

            if (sheet != null)
            {
                String id = StringUtils.fileName(sheet.id);

                if (id.startsWith("pose"))
                {
                    PerLimbService.PoseBonePath path = PerLimbService.parsePoseBonePath(sheet.id);
                    if (path != null)
                    {
                        bone = path.formPath().isEmpty() ? currentFirst : path.formPath() + "/" + currentFirst;
                    }
                    else
                    {
                        int i = sheet.id.lastIndexOf('/');
                        bone = i >= 0 ? sheet.id.substring(0, i + 1) + currentFirst : currentFirst;
                    }
                    space = pose.poseEditor.transform.getSpace();
                }
            }
        }
        else if (editor instanceof UITransformKeyframeFactory transform)
        {
            UIKeyframeSheet sheet = this.getSheet(editor.getKeyframe());

            if (sheet != null)
            {
                String id = StringUtils.fileName(sheet.id);

                PerLimbService.PoseBonePath poseBonePath = PerLimbService.parsePoseBonePath(sheet.id);

                if (poseBonePath != null)
                {
                    bone = poseBonePath.formPath().isEmpty() ? poseBonePath.bone() : poseBonePath.formPath() + "/" + poseBonePath.bone();
                    space = transform.transform.getSpace();
                }
                else if (id.startsWith("transform"))
                {
                    int i = sheet.id.lastIndexOf('/');

                    bone = i >= 0 ? sheet.id.substring(0, i) : "";
                    space = transform.transform.getSpace();
                }
            }
        }
        else if (editor instanceof UIPoseTransformKeyframeFactory poseTransform)
        {
            UIKeyframeSheet sheet = this.getSheet(editor.getKeyframe());

            if (sheet != null)
            {
                PerLimbService.PoseBonePath poseBonePath = PerLimbService.parsePoseBonePath(sheet.id);

                if (poseBonePath != null)
                {
                    bone = poseBonePath.formPath().isEmpty() ? poseBonePath.bone() : poseBonePath.formPath() + "/" + poseBonePath.bone();
                    space = poseTransform.transform.getSpace();
                }
            }
        }
        else if (editor instanceof UIPathPointsKeyframeFactory path)
        {
            bone = StringUtils.combinePaths(path.getFormPath(), PathForm.POINT + path.points.getIndex());
            space = path.points.transform.getSpace();
        }

        if (bone != null)
        {
            return new Pair<>(bone, space);
        }

        return null;
    }

    /** The path of the bone that is being edited, also in the tracks with nothing to move by hand, or {@code null}. */
    public String getEditedBone()
    {
        if (this.editor instanceof UIChainKeyframeFactory<?, ?> chain)
        {
            UIKeyframeSheet sheet = this.getSheet(chain.getKeyframe());

            return sheet == null ? null : StringUtils.combinePaths(StringUtils.parentPath(sheet.id), chain.getSelected());
        }

        Pair<String, TransformSpace> bone = this.getBone();

        return bone == null ? null : bone.a;
    }

    public TransformSpace getBoneSpace()
    {
        UIKeyframeFactory editor = this.editor;

        if (editor instanceof UIPoseKeyframeFactory pose)
        {
            return pose.poseEditor.transform.getSpace();
        }
        else if (editor instanceof UITransformKeyframeFactory transform)
        {
            return transform.transform.getSpace();
        }
        else if (editor instanceof UIPoseTransformKeyframeFactory poseTransform)
        {
            return poseTransform.transform.getSpace();
        }
        else if (editor instanceof UIPathPointsKeyframeFactory path)
        {
            return path.points.transform.getSpace();
        }

        return TransformSpace.LOCAL;
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);
        KeyframeState state = new KeyframeState();

        state.extra = data.getMap("extra");

        for (BaseType type : data.getList("selection"))
        {
            state.selected.add(DataStorageUtils.intListFromData(type));
        }

        this.view.applyState(state);
    }

    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);

        KeyframeState keyframeState = this.view.cacheState();
        ListType selection = new ListType();

        for (List<Integer> integers : keyframeState.selected)
        {
            selection.add(DataStorageUtils.intListToData(integers));
        }

        data.put("extra", keyframeState.extra);
        data.put("selection", selection);
    }
}
