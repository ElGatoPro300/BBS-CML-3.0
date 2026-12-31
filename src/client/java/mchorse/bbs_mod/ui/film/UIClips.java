package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.presence.CollabPresenceClient;
import mchorse.bbs_mod.collab.presence.CollabTimelineCursorRenderer;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickVisuals;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.clips.renderer.UIClipRenderers;
import mchorse.bbs_mod.ui.film.markers.FilmMarkerStrip;
import mchorse.bbs_mod.ui.film.toolbar.modes.TimelineInteractionController;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.utils.TimelineChrome;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scale;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.ui.utils.presets.UICopyPasteController;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.factory.IFactory;
import mchorse.bbs_mod.utils.presets.PresetManager;

import org.joml.Vector3i;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class UIClips extends UIElement
{
    /* Constants */
    public static final IKey KEYS_CATEGORY = UIKeys.CAMERA_EDITOR_KEYS_CLIPS_TITLE;

    private static final int MARGIN = TimelineChrome.FOOTER_HEIGHT;
    private static final int LAYER_HEIGHT_MIN = 12;
    private static final int LAYER_HEIGHT_MAX = 48;

    private static final Area CLIP_AREA = new Area();

    /* Main objects */
    IUIClipsDelegate delegate;
    Clips clips;
    IFactory<Clip, ClipFactoryData> factory;

    /* Navigation */
    public Scale scale = new Scale(this.area, ScrollDirection.HORIZONTAL);
    public Scroll vertical = new Scroll(new Area());

    private boolean scrubbing;
    private boolean scrolling;
    int lastX;
    int lastY;
    private int initialX;
    private int initialY;

    /* Looping */
    public int loopMin = 0;
    public int loopMax = 0;
    private int selectingLoop = -1;

    /* Selection */
    boolean selecting;
    List<Integer> selection = new ArrayList<>();

    /* Embedded view */
    private UIIcon embeddedClose;
    private UIElement embedded;

    Vector3i addPreview;
    private Clip pendingReveal;

    int layers;

    UIClipRenderers renderers = new UIClipRenderers();

    UICopyPasteController copyPasteController;
    final ClipTimelineActions actions;
    private final TimelineInteractionController interactions = new TimelineInteractionController();
    final ClipTimelineDragController drag;
    private final ClipTimelineRenderer timelineRenderer;
    final FilmMarkerStrip markers;

    private int layerHeight = 20;

    /**
     * Render cursor that displays the full duration of the camera work,
     * and also current tick within the camera work.
     */
    public static void renderCursor(UIContext context, String label, Area area, int x)
    {
        ClipTimelineRenderer.renderCursor(context, label, area, x);
    }

    public UIClips(IUIClipsDelegate delegate, IFactory<Clip, ClipFactoryData> factory)
    {
        super();

        this.delegate = delegate;
        this.factory = factory;

        ClipTimelineHostBridge hostBridge = new ClipTimelineHostBridge(this);

        this.actions = new ClipTimelineActions(hostBridge);
        this.drag = new ClipTimelineDragController(hostBridge);
        this.timelineRenderer = new ClipTimelineRenderer(hostBridge);
        this.markers = new FilmMarkerStrip(() -> this.delegate instanceof UIClipsPanel panel ? panel.filmPanel : null, this.area, this::toGraphX, this.scale::from);

        this.copyPasteController = new UICopyPasteController(PresetManager.CLIPS, "_CopyClips")
            .supplier(this.actions::copyClips)
            .consumer(this.actions::pasteClips)
            .canCopy(() -> this.delegate.getClip() != null);

        this.embeddedClose = new UIIcon(Icons.CLOSE, (b) -> this.embedView(null));
        this.embeddedClose.relative(this);

        this.context((menu) -> ClipTimelineKeys.fillContextMenu(this, menu));
        ClipTimelineKeys.register(this);
    }

    public UIClipRenderers getRenderers()
    {
        return this.renderers;
    }

    public IFactory<Clip, ClipFactoryData> getFactory()
    {
        return this.factory;
    }

    public String getClipDisplayName(Clip clip)
    {
        String title = clip.title.get();

        if (!title.isEmpty())
        {
            /* The type goes before the title only when asked for */
            return BBSSettings.editorClipTypeLabels.get() ? UIKeys.C_CLIP.get(this.factory.getType(clip)).get() + " - " + title : title;
        }

        if (!BBSSettings.editorClipAutoName.get())
        {
            return "";
        }

        return this.renderers.get(clip).getDefaultLabel(this, clip);
    }

    /* Selection */

    boolean isSelecting()
    {
        return !this.selection.isEmpty();
    }

    public List<Integer> getSelection()
    {
        return Collections.unmodifiableList(this.selection);
    }

    public List<Clip> getClipsFromSelection()
    {
        List<Clip> clips = new ArrayList<>();

        for (int index : this.selection)
        {
            Clip clip = this.clips.get(index);

            if (clip != null)
            {
                clips.add(clip);
            }
        }

        return clips;
    }

    public Clip getLastSelectedClip()
    {
        if (!this.isSelecting())
        {
            return null;
        }

        return this.clips.get(this.selection.get(this.selection.size() - 1));
    }

    /**
     * Whether the selection is shown fainter: the editor of this timeline does not own the inspector now (the one of another timeline was used last),
     * so the clips that are selected are not the ones being edited until it is used again.
     */
    public boolean isSelectionDimmed()
    {
        return this.delegate instanceof UIClipsPanel panel && !panel.isActiveEditor();
    }

    /** Moves the view (not the zoom) so the clip is in view, when it is not already */
    public void revealClip(Clip clip)
    {
        /* It waits for the next frame: the timeline is laid out by then, whatever the undo rebuilt */
        this.pendingReveal = clip;
    }

    private void applyPendingReveal()
    {
        Clip clip = this.pendingReveal;

        this.pendingReveal = null;

        if (clip == null || this.clips == null || this.clips.getIndex(clip) < 0)
        {
            return;
        }

        int start = clip.tick.get();
        int end = start + clip.duration.get();

        this.scale.revealRange(start, end);

        int h = this.getLayerHeight();
        int y = this.toLayerY(clip.layer.get());
        double scroll = this.vertical.getScroll();

        if (y < this.vertical.area.y)
        {
            this.vertical.setScroll(scroll - (this.vertical.area.y - y));
        }
        else if (y + h > this.vertical.area.ey())
        {
            this.vertical.setScroll(scroll + (y + h - this.vertical.area.ey()));
        }
    }

    public void setSelection(List<Integer> selection)
    {
        this.clearSelection();
        this.selection.addAll(selection);
    }

    public void clearSelection()
    {
        this.selection.clear();
    }

    public void pickClip(Clip clip)
    {
        this.setSelected(clip);
        this.delegate.pickClip(clip);
    }

    void pickLastSelectedClip()
    {
        this.delegate.pickClip(this.getLastSelectedClip());
    }

    public void setSelected(Clip clip)
    {
        this.clearSelection();
        this.addSelected(clip);
    }

    public void addSelected(Clip clip)
    {
        int index = this.clips.getIndex(clip);

        if (index >= 0)
        {
            this.selection.remove((Integer) index);
            this.selection.add(index);
        }
    }

    public boolean hasSelected(int clip)
    {
        return this.selection.contains(clip);
    }

    /* Getters and setters */

    public IUIClipsDelegate getDelegate()
    {
        return this.delegate;
    }

    public Clips getClips()
    {
        return this.clips;
    }

    public void setClips(Clips clips)
    {
        if (clips != this.clips)
        {
            this.interactions.cancel();
        }

        this.clips = clips;
        if (clips != null)
        {
            this.factory = clips.getFactory();
        }
        this.addPreview = null;

        this.vertical.scrollToEnd();
        this.vertical.updateTarget();
        this.clearSelection();
        this.embedView(null);

        this.resetView();
    }

    void resetView()
    {
        this.scale.anchor(0F);

        if (clips != null)
        {
            int duration = clips.calculateDuration();

            if (duration > 0)
            {
                this.scale.view(0, duration);
            }
            else
            {
                this.scale.set(0, 1);
            }
        }
    }

    public int fromLayerY(int mouseY)
    {
        int bottom = this.area.ey() - MARGIN;

        if (mouseY < this.vertical.area.y || mouseY >= bottom)
        {
            return -1;
        }

        mouseY -= this.getScroll();

        return (bottom - mouseY) / this.getLayerHeight();
    }

    public int toLayerY(int layer)
    {
        int h = this.getLayerHeight();

        return this.area.ey() - MARGIN - (layer + 1) * h + this.getScroll();
    }

    private int getScroll()
    {
        if (this.vertical.scrollSize < this.vertical.area.h)
        {
            return 0;
        }

        return this.vertical.scrollSize - this.vertical.area.h - (int) this.vertical.getScroll();
    }

    boolean canEditTimeline()
    {
        return !(this.delegate instanceof UIClipsPanel clipsPanel) || BbsOpClientState.canEditPanel(clipsPanel.filmPanel);
    }

    public int getLayerHeight()
    {
        return this.layerHeight;
    }

    public void updateLayers()
    {
        this.layers = 20;

        for (Clip clip : this.clips.get())
        {
            this.layers = Math.max(this.layers, clip.layer.get() + 1);
        }
    }

    public int fromGraphX(int mouseX)
    {
        return (int) Math.round(this.scale.from(mouseX));
    }

    public int toGraphX(int value)
    {
        return (int) (this.scale.to(value));
    }

    /* What the timeline toolbar does, shared with the keys */

    public ClipTimelineActions getActions()
    {
        return this.actions;
    }

    /** Whether the timeline itself, rather than an embedded editor, takes actions. */
    public boolean canUseTimeline()
    {
        return this.delegate.canUseKeybinds() && !this.hasEmbeddedView();
    }

    public boolean canEdit()
    {
        return this.canEditTimeline();
    }

    public Clip getEditedClip()
    {
        return this.delegate.getClip();
    }

    public void deselect()
    {
        this.pickClip(null);
    }

    public void viewAll()
    {
        this.resetView();
    }

    public void copySelection()
    {
        if (this.copyPasteController.copy())
        {
            UIUtils.playClick();
        }
    }

    public void cutSelection()
    {
        if (this.copyPasteController.cut(this.actions::removeSelected))
        {
            UIUtils.playClick();
        }
    }

    public void pasteAtPlayhead()
    {
        if (this.copyPasteController.paste(this.toGraphX(this.delegate.getCursor()), this.area.my()))
        {
            UIUtils.playClick();
        }
    }

    public void openPresetsAtPlayhead()
    {
        if (this.copyPasteController.canPreviewPresets())
        {
            this.copyPasteController.openPresets(this.getContext(), this.toGraphX(this.delegate.getCursor()), this.area.my());
            UIUtils.playClick();
        }
    }

    public void setLoopMin()
    {
        this.loopMin = this.delegate.getCursor();
    }

    public void setLoopMin(int tick)
    {
        this.loopMin = tick;
        this.loopMax = Math.max(this.loopMax, tick);
    }

    public void setLoopMax(int tick)
    {
        this.loopMax = tick;
        this.loopMin = Math.min(this.loopMin, tick);
    }

    /** The mode the timeline is in, if any. */
    public TimelineInteractionController getInteractions()
    {
        return this.interactions;
    }

    public void setLoopMax()
    {
        this.loopMax = this.delegate.getCursor();
    }

    private void verifyLoopMinMax()
    {
        int min = this.loopMin;
        int max = this.loopMax;

        this.loopMin = Math.min(min, max);
        this.loopMax = Math.max(min, max);
    }

    /* Embedded view */

    public boolean hasEmbeddedView()
    {
        return this.embedded != null;
    }

    /** The button that closes the embedded view; its placement is kept from one view to the next */
    public UIIcon getEmbeddedCloseButton()
    {
        return this.embeddedClose;
    }

    public UIElement getEmbeddedView()
    {
        return this.embedded;
    }

    public void embedView(UIElement element)
    {
        this.interactions.cancel();
        this.embeddedClose.removeFromParent();

        if (this.embedded != null)
        {
            this.embedded.removeFromParent();
        }

        this.embedded = element;

        if (this.embedded != null)
        {
            this.embedded.resetFlex().full(this);

            this.prepend(this.embedded);
            this.add(this.embeddedClose);
            this.embedded.resize();
            this.embeddedClose.resize();
        }
    }

    /* Handling user input */

    @Override
    protected void afterResizeApplied()
    {
        super.afterResizeApplied();

        TimelineChrome.content(this.area, this.vertical.area);
    }

    public void updateScrollSize()
    {
        this.updateLayers();

        this.vertical.scrollSize = this.clips == null ? 0 : this.layers * this.getLayerHeight();
        this.vertical.clamp();
    }

    private void setMouse(int x, int y)
    {
        this.lastX = this.initialX = x;
        this.lastY = this.initialY = y;
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (this.vertical.mouseClicked(context))
        {
            return true;
        }

        /* The ruler stays out of the modes, so the playhead can still be moved during one */
        if (!this.hasEmbeddedView() && this.vertical.area.isInside(context) && this.interactions.click(context))
        {
            return true;
        }

        if (this.area.isInside(context) && !this.hasEmbeddedView())
        {
            int mouseX = context.mouseX;
            int mouseY = context.mouseY;
            boolean ctrl = Window.isCtrlPressed();
            boolean shift = Window.isShiftPressed();
            boolean alt = Window.isAltPressed();

            if (this.markers.mouseClicked(context))
            {
                return true;
            }

            if (context.mouseButton == 0 && this.handleLeftClick(context, mouseX, mouseY, ctrl, shift, alt))
            {
                return true;
            }
            else if (context.mouseButton == 1 && this.handleRightClick(mouseX, mouseY, ctrl, shift, alt))
            {
                return true;
            }
            else if (context.mouseButton == 2 && this.handleMiddleClick(mouseX, mouseY, ctrl, shift, alt))
            {
                return true;
            }
        }

        return super.subMouseClicked(context);
    }

    private boolean handleLeftClick(UIContext context, int mouseX, int mouseY, boolean ctrl, boolean shift, boolean alt)
    {
        if (!this.hasEmbeddedView())
        {
            int tick = (int) Math.floor(this.scale.from(mouseX));
            int layerIndex = this.fromLayerY(mouseY);
            Clip original = this.delegate.getClip();
            Clip clip = this.clips.getClipAt(tick, layerIndex);

            if (clip != null)
            {
                /* Clip-modifier Add binding (C3): consume click for eligible pick. */
                if (this.delegate instanceof UIClipsPanel clipsPanel
                    && clipsPanel.filmPanel.modifierClipBindingPick != null
                    && clipsPanel.filmPanel.modifierClipBindingPick.isSelectingClip())
                {
                    this.setSelected(clip);

                    return clipsPanel.filmPanel.modifierClipBindingPick.trySelectClip(clip);
                }

                if (clip != original)
                {
                    if (shift || this.selection.contains(this.clips.getIndex(clip)))
                    {
                        this.addSelected(clip);

                        Clip last = this.getLastSelectedClip();

                        if (last != original)
                        {
                            this.delegate.pickClip(last);
                        }
                    }
                    else
                    {
                        this.delegate.pickClip(clip);
                        this.setSelected(clip);
                    }
                }

                if (this.canEditTimeline())
                {
                    this.drag.beginGrab(clip, context, mouseX, mouseY);
                }

                this.setMouse(mouseX, mouseY);

                return true;
            }
        }

        if (shift && this.vertical.area.isInside(context) && !this.hasEmbeddedView())
        {
            this.selecting = true;

            this.setMouse(mouseX, mouseY);

            return true;
        }
        else if (alt)
        {
            this.selectingLoop = 0;
            this.loopMin = this.fromGraphX(mouseX);
            this.verifyLoopMinMax();
        }
        else
        {
            this.scrubbing = true;
            this.delegate.setCursor(this.fromGraphX(mouseX));

            return true;
        }

        return false;
    }

    private boolean handleRightClick(int mouseX, int mouseY, boolean ctrl, boolean shift, boolean alt)
    {
        if (alt)
        {
            boolean same = this.loopMin == this.loopMax;

            this.selectingLoop = 1;
            this.loopMax = this.fromGraphX(mouseX);

            if (same)
            {
                this.loopMin = this.loopMax;
            }
            else
            {
                this.verifyLoopMinMax();
            }

            return true;
        }

        return false;
    }

    private boolean handleMiddleClick(int mouseX, int mouseY, boolean ctrl, boolean shift, boolean alt)
    {
        if (alt)
        {
            this.loopMin = this.loopMax = 0;
        }
        else
        {
            this.scrolling = true;
            this.setMouse(mouseX, mouseY);

            return true;
        }

        return false;
    }

    @Override
    public boolean subMouseScrolled(UIContext context)
    {
        if (this.area.isInside(context) && !this.scrolling && !this.hasEmbeddedView())
        {
            if (context.mouseWheelHorizontal != 0D)
            {
                this.scale.setShift(this.scale.getShift() - (25F * BBSSettings.scrollingSensitivityHorizontal.get() * context.mouseWheelHorizontal) / this.scale.getZoom());
            }
            else if (Window.isAltPressed() && context.mouseWheel != 0D)
            {
                if (this.isSelecting())
                {
                    this.moveSelectedBy((int) Math.copySign(1, context.mouseWheel));
                }
                else
                {
                    int step = (int) Math.copySign(2, context.mouseWheel);
                    this.layerHeight = MathUtils.clamp(this.layerHeight + step, LAYER_HEIGHT_MIN, LAYER_HEIGHT_MAX);
                }
            }
            else if (Window.isShiftPressed())
            {
                this.vertical.mouseScroll(context);
            }
            else if (context.mouseWheel != 0D)
            {
                this.scale.zoomAnchor(Scale.getAnchorX(context, this.area), Math.copySign(this.scale.getZoomFactor(), context.mouseWheel));
            }

            return true;
        }

        return super.subMouseScrolled(context);
    }

    private void moveSelectedBy(int dx)
    {
        this.drag.moveSelectedBy(dx);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        if (this.hasEmbeddedView())
        {
            return super.subMouseReleased(context);
        }

        this.vertical.mouseReleased(context);

        if (this.selecting)
        {
            this.pickLastSelectedClip();
        }

        this.drag.endGrab();
        this.markers.mouseReleased();
        this.selecting = false;
        this.scrubbing = false;
        this.scrolling = false;
        this.selectingLoop = -1;

        return super.subMouseReleased(context);
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (this.embedded == null && this.interactions.keyPressed(context))
        {
            return true;
        }

        if (this.embedded != null && context.isPressed(InputCodes.KEY_ESCAPE))
        {
            this.embedView(null);
            UIUtils.playClick();

            return true;
        }

        return super.subKeyPressed(context);
    }

    @Override
    public void render(UIContext context)
    {
        this.updateScrollSize();
        this.applyPendingReveal();

        if (this.clips != null && !this.hasEmbeddedView())
        {
            this.vertical.drag(context);
            this.handleInput(context.mouseX, context.mouseY);
            this.handleScrolling(context.mouseX, context.mouseY);
            this.timelineRenderer.paint(context);

            if (this.delegate instanceof UIClipsPanel clipsPanel)
            {
                CollabTimelineCursorRenderer.renderClipTimelinePresence(this, clipsPanel, context);

                if (CollabFilmClientNetwork.isConnected() && this.area.isInside(context) && clipsPanel.filmPanel != null && clipsPanel.filmPanel.getData() != null)
                {
                    int editorType = CollabTimelineCursorRenderer.resolveEditorType(clipsPanel.filmPanel);

                    if (editorType >= 0)
                    {
                        float tick = (float) this.scale.from(context.mouseX);
                        float row = (float) this.fromLayerY(context.mouseY);

                        CollabPresenceClient.sendCursorThrottled(
                            clipsPanel.filmPanel.getData().getId(),
                            editorType,
                            tick,
                            row,
                            Collections.emptyList(),
                            clipsPanel.filmPanel.getCursor()
                        );
                    }
                }
            }
        }

        super.render(context);

        if (this.clips != null && !this.hasEmbeddedView() && this.interactions.isActive())
        {
            if (this.vertical.area.isInside(context))
            {
                context.batcher.clip(this.area, context);
                this.interactions.renderPreview(context);
                context.batcher.unclip(context);
            }

            this.interactions.renderHint(context, this.area);
        }

        if (this.delegate instanceof UIClipsPanel clipsPanel
            && clipsPanel.filmPanel.modifierClipBindingPick != null
            && clipsPanel.filmPanel.modifierClipBindingPick.isActive())
        {
            if (clipsPanel.filmPanel.modifierClipBindingPick.isSelectingClip()
                && !this.hasEmbeddedView())
            {
                ModifierTrackPickVisuals.renderHint(
                    context,
                    this.area,
                    UIKeys.FORMS_EDITORS_MODIFIERS_CLIP_PICK_HINT
                );
            }
            else if (this.hasEmbeddedView() && clipsPanel.filmPanel.modifierTrackPick.isActive())
            {
                ModifierTrackPickVisuals.renderHint(
                    context,
                    this.area,
                    UIKeys.FORMS_EDITORS_MODIFIERS_TRACK_PICK_HINT
                );
            }
        }
    }

    private void handleInput(int mouseX, int mouseY)
    {
        if (this.scrubbing)
        {
            this.delegate.setCursor(this.fromGraphX(mouseX));
        }
        else if (this.selectingLoop == 0)
        {
            this.loopMin = MathUtils.clamp(this.fromGraphX(mouseX), 0, this.loopMax);
        }
        else if (this.selectingLoop == 1)
        {
            this.loopMax = MathUtils.clamp(this.fromGraphX(mouseX), this.loopMin, Integer.MAX_VALUE);
        }
        else if (this.selecting)
        {
            Area selection = new Area();

            selection.setPoints(this.lastX, this.lastY, mouseX, mouseY);
            this.captureSelection(selection);
        }
        else if (this.drag.isGrabbing())
        {
            if (this.drag.canGrab())
            {
                this.drag.updateDrag(mouseX, MathUtils.clamp(mouseY, this.vertical.area.y, this.vertical.area.ey() - 1), this.initialX, this.initialY);
                this.lastX = mouseX;
                this.lastY = mouseY;
            }
            else
            {
                this.drag.tryArmGrab(mouseX, mouseY, this.initialX, this.initialY);
            }
        }
    }

    private void captureSelection(Area area)
    {
        this.vertical.area.clamp(area);
        this.clearSelection();

        for (Clip clip : this.clips.get())
        {
            Area clipArea = new Area();

            int x = this.toGraphX(clip.tick.get());
            int y = this.toLayerY(clip.layer.get());

            clipArea.set(x, y, this.toGraphX(clip.tick.get() + clip.duration.get()) - x, this.getLayerHeight());

            if (area.intersects(clipArea))
            {
                this.addSelected(clip);
            }
        }
    }

    private void handleScrolling(int mouseX, int mouseY)
    {
        if (this.scrolling)
        {
            this.scale.setShift(this.scale.getShift() - (mouseX - this.lastX) / this.scale.getZoom());
            this.vertical.scrollBy(this.lastY - mouseY);
            this.vertical.clamp();

            this.lastX = mouseX;
            this.lastY = mouseY;

            this.scale.setShift(this.scale.getShift());
            this.scale.calculateMultiplier();
        }
    }

    Area getClipArea(Clip clip, Area area, int h)
    {
        int tick = clip.tick.get();
        int x = this.toGraphX(tick);
        int y = this.toLayerY(clip.layer.get());
        int w = this.toGraphX(tick + clip.duration.get()) - x;

        area.set(x, y, w, h);

        return area;
    }

    int getClipHandle(Clip clip, UIContext context, int h)
    {
        Area clipArea = this.getClipArea(clip, CLIP_AREA, h);
        int separation = Math.min(clipArea.w / 2, 5);

        if (this.vertical.area.isInside(context) && clipArea.isInside(context))
        {
            if (Window.isCtrlPressed())
            {
                return 0;
            }

            if (context.mouseX - clipArea.x < separation)
            {
                return 1;
            }
            else if (context.mouseX - clipArea.ex() >= -separation)
            {
                return 2;
            }

            return 0;
        }

        return -1;
    }
}
