package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.settings.values.ui.ValueTimelineToolbarDocks;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.film.toolbar.TimelineToolbarHost;
import mchorse.bbs_mod.ui.film.toolbar.sections.ClipSections;
import mchorse.bbs_mod.ui.film.toolbar.sections.TimelineSections;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.factory.IFactory;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class UIClipsPanel extends UIElement implements IUIClipsDelegate
{
    public UIClips clips;
    public UIFilmPanel filmPanel;

    private final TimelineToolbarHost toolbar;
    private boolean toolbarBuilt;
    private UIElement toolbarEmbedded;

    private UIClip panel;
    private boolean hasClips;
    private boolean timelineVisible = true;
    private boolean propertiesVisible = true;
    /** Whether nothing covers the panel of the clip: the one of a keyframe takes its place. */
    private boolean baseVisible = true;
    private boolean activeEditor = true;

    private UIElement target;

    public UIClipsPanel(UIFilmPanel panel, IFactory<Clip, ClipFactoryData> factory)
    {
        this.filmPanel = panel;
        this.clips = new UIClips(this, factory);

        /* The sections depend on the factory and the film, so they are built when the panel is first drawn */
        this.toolbar = new TimelineToolbarHost(this, ValueTimelineToolbarDocks.CAMERA, List.of());
        this.toolbar.setTimelineVisible(false);
        this.toolbar.getContent().add(this.clips.full(this.toolbar.getContent()));
    }

    private UIKeyframes getEmbeddedKeyframes()
    {
        return this.clips.getEmbeddedView() instanceof UIKeyframeEditor editor ? editor.view : null;
    }

    @Override
    public void render(UIContext context)
    {
        this.updateToolbar();
        this.toolbar.render(context, () -> UIClipsPanel.super.render(context));
    }

    /** The bar shows the sections of what the timeline shows: its clips or an embedded keyframe editor. */
    private void updateToolbar()
    {
        UIElement embedded = this.clips.getEmbeddedView();
        boolean loaded = this.filmPanel.getData() != null;

        if (loaded && (!this.toolbarBuilt || embedded != this.toolbarEmbedded))
        {
            if (this.toolbarEmbedded instanceof UIKeyframeEditor previous)
            {
                previous.view.getInteractions().cancel();
            }

            this.toolbarBuilt = true;
            this.toolbarEmbedded = embedded;

            if (embedded instanceof UIKeyframeEditor)
            {
                this.toolbar.setPanel(ValueTimelineToolbarDocks.REPLAY, TimelineSections.embedded(this.filmPanel, this::getEmbeddedKeyframes));
            }
            else
            {
                String dock = this.clips.getFactory() == BBSMod.getFactoryCameraClips() ? ValueTimelineToolbarDocks.CAMERA : ValueTimelineToolbarDocks.ACTION;

                this.toolbar.setPanel(dock, ClipSections.build(this));
            }
        }

        boolean supported = embedded == null || embedded instanceof UIKeyframeEditor;

        this.toolbar.setTimelineVisible(loaded && supported && this.timelineVisible && this.clips.isVisible());
    }

    public UIClipsPanel target(UIElement target)
    {
        this.target = target;

        return this;
    }

    public UIClip getPanel()
    {
        return this.panel;
    }

    public void setClips(Clips clips)
    {
        if (this.clips.getClips() != clips && this.panel != null)
        {
            this.pickClip(null);
        }
        this.hasClips = clips != null;
        this.clips.setClips(clips);
        this.clips.setVisible(this.hasClips && this.timelineVisible);
    }

    public void setTimelineVisible(boolean visible)
    {
        this.timelineVisible = visible;
        this.clips.setVisible(this.hasClips && visible);
    }

    /** @return whether this is the editor that was used last, the one that owns the inspector (see FilmEditorModeController) */
    public boolean isActiveEditor()
    {
        return this.activeEditor;
    }

    public void setActiveEditor(boolean activeEditor)
    {
        this.activeEditor = activeEditor;
    }

    public void setPropertiesVisible(boolean visible)
    {
        this.propertiesVisible = visible;

        this.updatePanelVisibility();
        this.updateEmbeddedVisibility();
    }

    private void updatePanelVisibility()
    {
        if (this.panel != null)
        {
            this.panel.setVisible(this.propertiesVisible && this.baseVisible && (this.target == null || this.isVisible()));
        }
    }

    /** The panel of an embedded keyframe is in the inspector too, so it is seen only while this editor owns it. */
    private void updateEmbeddedVisibility()
    {
        if (this.clips.getEmbeddedView() instanceof UIKeyframeEditor editor && editor.hasTarget())
        {
            editor.setPropertiesVisible(this.propertiesVisible && this.isVisible());
        }
    }

    public void editClip(Position position)
    {
        if (this.panel != null)
        {
            Map<Clip, Position> snapshots = this.filmPanel.getRunner().getContext().getSnapshots();
            Position newPosition = new Position();
            Position snapshot = snapshots.get(this.panel.clip);

            newPosition.copy(position);

            if (snapshot != null)
            {
                Clip top = this.panel.clip;

                for (Clip clip : snapshots.keySet())
                {
                    if (clip.layer.get() > top.layer.get())
                    {
                        top = clip;
                    }
                }

                Position topPosition = snapshots.get(top);

                if (topPosition != null)
                {
                    newPosition.point.x -= topPosition.point.x - snapshot.point.x;
                    newPosition.point.y -= topPosition.point.y - snapshot.point.y;
                    newPosition.point.z -= topPosition.point.z - snapshot.point.z;

                    newPosition.angle.yaw -= topPosition.angle.yaw - snapshot.angle.yaw;
                    newPosition.angle.pitch-= topPosition.angle.pitch - snapshot.angle.pitch;
                    newPosition.angle.roll -= topPosition.angle.roll - snapshot.angle.roll;
                    newPosition.angle.fov -= topPosition.angle.fov - snapshot.angle.fov;
                }
            }

            this.panel.editClip(newPosition);
        }
    }

    @Override
    public Film getFilm()
    {
        return this.filmPanel.getData();
    }

    @Override
    public Camera getCamera()
    {
        return this.filmPanel.getCamera();
    }

    @Override
    public Clip getClip()
    {
        return this.panel == null ? null : this.panel.clip;
    }

    @Override
    public String getClipDisplayName(Clip clip)
    {
        return clip != null ? this.clips.getClipDisplayName(clip) : "";
    }

    @Override
    public void setVisible(boolean visible)
    {
        super.setVisible(visible);

        if (this.target != null)
        {
            this.updatePanelVisibility();
            this.updateEmbeddedVisibility();
        }
    }

    @Override
    public void removeFromParent()
    {
        if (this.panel != null && this.target != null)
        {
            this.panel.removeFromParent();
        }

        super.removeFromParent();
    }

    @Override
    public void pickClip(Clip clip)
    {
        UIClip.saveScroll(this.panel);

        if (clip != null && this.clips != null && this.clips.getClips() != null)
        {
            int clipIndex = this.clips.getClips().getIndex(clip);

            if (clipIndex >= 0 && !this.clips.hasSelected(clipIndex))
            {
                this.clips.setSelected(clip);
            }
        }

        if (this.panel != null)
        {
            if (this.panel.clip == clip)
            {
                this.panel.fillData();

                return;
            }
            else
            {
                this.panel.removeFromParent();
                this.panel = null;
            }
        }

        if (clip == null)
        {
            this.panel = null;

            this.clips.w(1F, 0);
            this.clips.clearSelection();
            this.resize();

            return;
        }

        try
        {
            this.clips.embedView(null);

            this.panel = UIClip.createPanel(clip, this);
            this.panel.setUndoId("clip_panel");

            if (this.target == null)
            {
                this.panel.relative(this).x(1F, -160).w(160).h(1F);
                this.add(this.panel);
            }
            else
            {
                int top = this.filmPanel.getEditPanelTopOffsetPx();
                this.panel.relative(this.target).x(0).y(0, top).w(1F).h(1F, -top);
                this.target.add(this.panel);
                this.target.resize();
            }

            this.resize();
            this.panel.fillData();
            this.updatePanelVisibility();

            if (this.filmPanel.isFlying())
            {
                this.setCursor(clip.tick.get());
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        this.clips.w(1F, this.target == null ? -160 : 0);
        this.resize();

        this.filmPanel.pickClip(clip, this);
    }

    /** Re-applies edit panel position (e.g. after layout lock toggle). */
    public void refreshEditPanelOffset()
    {
        if (this.panel == null || this.target == null)
        {
            return;
        }
        int top = this.filmPanel.getEditPanelTopOffsetPx();
        this.panel.relative(this.target).x(0).y(0, top).w(1F).h(1F, -top);
        this.target.resize();
        this.resize();
    }

    @Override
    public void setFlight(boolean flight)
    {
        this.filmPanel.setFlight(flight);
    }

    @Override
    public boolean isFlying()
    {
        return this.filmPanel.isFlying();
    }

    @Override
    public int getCursor()
    {
        return this.filmPanel.getCursor();
    }

    @Override
    public void setCursor(int tick)
    {
        this.filmPanel.setCursor(tick);
    }

    @Override
    public boolean isRunning()
    {
        return this.filmPanel.isRunning();
    }

    @Override
    public void togglePlayback()
    {
        this.filmPanel.togglePlayback();
    }

    @Override
    public boolean canUseKeybinds()
    {
        return this.filmPanel.canUseKeybinds()
            && this.filmPanel.getPanelIndex() == (this == this.filmPanel.cameraEditor ? 0 : 2);
    }

    @Override
    public void fillData()
    {
        if (this.panel != null)
        {
            this.panel.fillData();
        }
    }

    @Override
    public void embedView(UIElement element)
    {
        UIContext context = this.getContext();

        if (context != null)
        {
            context.closeContextMenu();
        }

        this.clips.embedView(element);
        this.updateEmbeddedVisibility();
    }

    @Override
    public UIElement getInspectorTarget()
    {
        return this.target;
    }

    @Override
    public int getInspectorTopOffset()
    {
        return this.filmPanel.getEditPanelTopOffsetPx();
    }

    @Override
    public void setInspectorBaseVisible(boolean visible)
    {
        this.baseVisible = visible;

        this.updatePanelVisibility();
    }

    @Override
    public void focusInspector()
    {
        this.filmPanel.focusInspectorTab();
    }

    @Override
    public void markLastUndoNoMerging()
    {
        this.filmPanel.getUndoHandler().getUndoManager().markLastUndoNoMerging();
    }

    @Override
    public <T extends BaseValue> void editMultiple(T property, Consumer<T> consumer)
    {
        DataPath path = property.getRelativePath(this.getClip());

        if (path == null)
        {
            consumer.accept(property);

            return;
        }

        /* The first segment is the id (index) of the picked clip; other selected clips have their own id. */
        DataPath local = path.getFrom(1);

        for (Clip clip : this.clips.getClipsFromSelection())
        {
            BaseValue value = clip.getRecursively(local);

            if (value != null && value.getClass() == property.getClass())
            {
                consumer.accept((T) value);
            }
        }
    }

    @Override
    public void editMultiple(ValueInt property, int value)
    {
        int difference = value - property.get();
        List<Clip> clips = this.clips.getClipsFromSelection();

        for (Clip clip : clips)
        {
            ValueInt clipValue = (ValueInt) clip.get(property.getId());
            int newValue = clipValue.get() + difference;

            if (newValue < clipValue.getMin() || newValue > clipValue.getMax())
            {
                return;
            }
        }

        for (Clip clip : clips)
        {
            ValueInt clipValue = (ValueInt) clip.get(property.getId());

            clipValue.set(clipValue.get() + difference);
        }
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);

        List<Integer> selection = DataStorageUtils.intListFromData(data.getList("selection"));

        this.clips.setSelection(selection);

        Clip last = selection.isEmpty() ? null : this.clips.getClips().get(selection.get(selection.size() - 1));

        this.pickClip(last);

        /* The view stays where it is: it only moves when the selected clip is out of it */
        this.clips.revealClip(last);
    }

    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);

        data.put("selection", DataStorageUtils.intListToData(this.clips.getSelection()));
        data.putDouble("x_min", this.clips.scale.getMinValue());
        data.putDouble("x_max", this.clips.scale.getMaxValue());
        data.putDouble("scroll", this.clips.vertical.getScroll());
    }
}
