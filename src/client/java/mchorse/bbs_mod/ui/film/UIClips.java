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
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.clips.renderer.UIClipRenderers;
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
import mchorse.bbs_mod.ui.utils.presets.UICopyPasteController;
import mchorse.bbs_mod.ui.utils.presets.UIPresetContextMenu;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.factory.IFactory;
import mchorse.bbs_mod.utils.presets.PresetManager;

import org.joml.Vector3i;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

public class UIClips extends UIElement
{
    /* Constants */
    public static final IKey KEYS_CATEGORY = UIKeys.CAMERA_EDITOR_KEYS_CLIPS_TITLE;

    private static final int MARGIN = TimelineChrome.FOOTER_HEIGHT;
    private static final int LAYER_HEIGHT_MIN = 12;
    private static final int LAYER_HEIGHT_MAX = 48;

    private static final Area CLIP_AREA = new Area();

    /* Main objects */
    private IUIClipsDelegate delegate;
    private Clips clips;
    private IFactory<Clip, ClipFactoryData> factory;

    /* Navigation */
    public Scale scale = new Scale(this.area, ScrollDirection.HORIZONTAL);
    public Scroll vertical = new Scroll(new Area());

    private boolean scrubbing;
    private boolean scrolling;
    private int lastX;
    private int lastY;
    private int initialX;
    private int initialY;

    /* Looping */
    public int loopMin = 0;
    public int loopMax = 0;
    private int selectingLoop = -1;

    /* Selection */
    private boolean selecting;
    private List<Integer> selection = new ArrayList<>();

    /* Embedded view */
    private UIIcon embeddedClose;
    private UIElement embedded;

    private Vector3i addPreview;
    private int layers;

    private UIClipRenderers renderers = new UIClipRenderers();

    private UICopyPasteController copyPasteController;
    private final ClipTimelineActions actions;
    private final ClipTimelineDragController drag;
    private final ClipTimelineRenderer timelineRenderer;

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
        this.actions = new ClipTimelineActions(this.createTimelineHost());
        this.drag = new ClipTimelineDragController(this.createDragHost());
        this.timelineRenderer = new ClipTimelineRenderer(this.createRenderHost());

        this.copyPasteController = new UICopyPasteController(PresetManager.CLIPS, "_CopyClips")
            .supplier(this.actions::copyClips)
            .consumer(this.actions::pasteClips)
            .canCopy(() -> this.delegate.getClip() != null);

        this.embeddedClose = new UIIcon(Icons.CLOSE, (b) -> this.embedView(null));
        this.embeddedClose.relative(this);

        this.context((menu) ->
        {
            if (!this.canEditTimeline())
            {
                return;
            }

            UIContext context = this.getContext();
            int mouseX = context.mouseX;
            int mouseY = context.mouseY;
            boolean hasSelected = this.delegate.getClip() != null;

            menu.custom(new UIPresetContextMenu(this.copyPasteController, mouseX, mouseY)
                .labels(UIKeys.CAMERA_TIMELINE_CONTEXT_COPY, UIKeys.CAMERA_TIMELINE_CONTEXT_PASTE));

            if (this.fromLayerY(mouseY) < 0)
            {
                return;
            }

            menu.action(Icons.ADD, UIKeys.CAMERA_TIMELINE_CONTEXT_ADD, () -> this.actions.showAdds(mouseX, mouseY));

            if (hasSelected)
            {
                Clip current = this.delegate.getClip();
                boolean locked = current != null && current.locked.get();

                this.actions.addConverters(menu, context);
                menu.action(locked ? Icons.UNLOCKED : Icons.LOCKED, locked ? UIKeys.CAMERA_TIMELINE_CONTEXT_UNLOCK : UIKeys.CAMERA_TIMELINE_CONTEXT_LOCK, this.actions::toggleLocked);
                menu.action(Icons.CUT, UIKeys.CAMERA_TIMELINE_CONTEXT_CUT, this.actions::cut);
                menu.action(Icons.MOVE_TO, UIKeys.CAMERA_TIMELINE_CONTEXT_SHIFT, this.actions::shiftToCursor);
                menu.action(Icons.SHIFT_TO, UIKeys.CAMERA_TIMELINE_CONTEXT_SHIFT_DURATION, this.actions::shiftDurationToCursor);
            }

            menu.action(Icons.EXCHANGE, UIKeys.CAMERA_TIMELINE_CONTEXT_REORGANIZE, () -> this.clips.sortLayers());

            if (hasSelected)
            {
                menu.action(Icons.REMOVE, UIKeys.CAMERA_TIMELINE_CONTEXT_REMOVE_CLIPS, Colors.NEGATIVE, this.actions::removeSelected);
            }
        });

        Supplier<Boolean> canUseKeybinds = () -> this.delegate.canUseKeybinds() && !this.hasEmbeddedView();
        Supplier<Boolean> canUseKeybindsSelected = () -> this.delegate.getClip() != null && canUseKeybinds.get();
        Supplier<Boolean> canEditKeybinds = () -> canUseKeybinds.get() && this.canEditTimeline();
        Supplier<Boolean> canEditKeybindsSelected = () -> canUseKeybindsSelected.get() && this.canEditTimeline();

        this.keys().register(Keys.KEYFRAMES_MAXIMIZE, this::resetView).category(KEYS_CATEGORY);
        this.keys().register(Keys.DESELECT, () -> this.pickClip(null)).category(KEYS_CATEGORY).active(canUseKeybindsSelected);
        this.keys().register(Keys.ADD_ON_TOP, this.actions::showAddsOnTop).category(KEYS_CATEGORY).active(canEditKeybindsSelected);
        this.keys().register(Keys.ADD_AT_CURSOR, this.actions::showAddsAtCursor).category(KEYS_CATEGORY).active(canEditKeybinds);
        this.keys().register(Keys.ADD_AT_TICK, this.actions::showAddsAtTick).category(KEYS_CATEGORY).active(canEditKeybinds);
        this.keys().register(Keys.COPY, () ->
        {
            if (this.copyPasteController.copy()) UIUtils.playClick();
        }).category(KEYS_CATEGORY).active(canUseKeybindsSelected);
        this.keys().register(Keys.CUT, () ->
        {
            if (this.copyPasteController.cut(this.actions::removeSelected))
            {
                UIUtils.playClick();
            }
        }).category(KEYS_CATEGORY).active(canEditKeybindsSelected);
        this.keys().register(Keys.PASTE, () ->
        {
            UIContext context = this.getContext();

            if (this.copyPasteController.paste(context.mouseX, context.mouseY)) UIUtils.playClick();
        }).category(KEYS_CATEGORY).active(canEditKeybinds);
        this.keys().register(Keys.PRESETS, () ->
        {
            UIContext context = this.getContext();

            if (this.copyPasteController.canPreviewPresets())
            {
                this.copyPasteController.openPresets(context, context.mouseX, context.mouseY);
                UIUtils.playClick();
            }
        }).category(KEYS_CATEGORY).active(canUseKeybinds);
        this.keys().register(Keys.CLIP_CUT, this.actions::cut).category(KEYS_CATEGORY).active(canEditKeybinds);
        this.keys().register(Keys.CLIP_SHIFT, this.actions::shiftToCursor).category(KEYS_CATEGORY).active(canEditKeybinds);
        this.keys().register(Keys.CLIP_DURATION, this.actions::shiftDurationToCursor).category(KEYS_CATEGORY).active(canEditKeybinds);
        this.keys().register(Keys.DELETE, this.actions::removeSelected).label(UIKeys.CAMERA_TIMELINE_CONTEXT_REMOVE_CLIPS).category(KEYS_CATEGORY).active(canEditKeybinds);
        this.keys().register(Keys.CLIP_ENABLE, this.actions::toggleEnabled).category(KEYS_CATEGORY).active(canEditKeybinds);
        this.keys().register(Keys.CLIP_SELECT_ALL, this.actions::selectAll).category(KEYS_CATEGORY).active(canUseKeybinds);
        this.keys().register(Keys.CLIP_SELECT_TRACK, this.actions::selectTrack).category(KEYS_CATEGORY).active(canUseKeybinds);
        this.keys().register(Keys.CLIP_SELECT_TRACK_BEFORE, this.actions::selectTrackBefore).category(KEYS_CATEGORY).active(canUseKeybinds);
        this.keys().register(Keys.CLIP_SELECT_TRACK_AFTER, this.actions::selectTrackAfter).category(KEYS_CATEGORY).active(canUseKeybinds);
        this.keys().register(Keys.CLIP_SELECT_AFTER, this.actions::selectAfter).category(KEYS_CATEGORY).active(canUseKeybinds);
        this.keys().register(Keys.CLIP_SELECT_BEFORE, this.actions::selectBefore).category(KEYS_CATEGORY).active(canUseKeybinds);
        this.keys().register(Keys.FADE_IN, () ->
        {
            Clip clip = this.delegate.getClip();
            int tick = Math.max(0, this.delegate.getCursor() - clip.tick.get());

            clip.envelope.fadeIn.set((float) tick);
            this.delegate.fillData();
        }).category(KEYS_CATEGORY).active(canUseKeybindsSelected);
        this.keys().register(Keys.FADE_OUT, () ->
        {
            Clip clip = this.delegate.getClip();
            int tick = Math.max(0, clip.tick.get() + clip.duration.get() - this.delegate.getCursor());

            clip.envelope.fadeOut.set((float) tick);
            this.delegate.fillData();
        }).category(KEYS_CATEGORY).active(canUseKeybindsSelected);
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
        if (!clip.title.get().isEmpty()) return clip.title.get();
        if (!BBSSettings.editorClipAutoName.get()) return "";
        return this.renderers.get(clip).getDefaultLabel(this, clip);
    }

    private ClipTimelineHost createTimelineHost()
    {
        return new ClipTimelineHost()
        {
            @Override
            public UIContext getContext()
            {
                return UIClips.this.getContext();
            }

            @Override
            public IUIClipsDelegate getDelegate()
            {
                return UIClips.this.delegate;
            }

            @Override
            public Clips getClips()
            {
                return UIClips.this.clips;
            }

            @Override
            public IFactory<Clip, ClipFactoryData> getFactory()
            {
                return UIClips.this.factory;
            }

            @Override
            public int fromGraphX(int mouseX)
            {
                return UIClips.this.fromGraphX(mouseX);
            }

            @Override
            public int fromLayerY(int mouseY)
            {
                return UIClips.this.fromLayerY(mouseY);
            }

            @Override
            public List<Clip> getClipsFromSelection()
            {
                return UIClips.this.getClipsFromSelection();
            }

            @Override
            public boolean isSelecting()
            {
                return UIClips.this.isSelecting();
            }

            @Override
            public void clearSelection()
            {
                UIClips.this.clearSelection();
            }

            @Override
            public void addSelected(Clip clip)
            {
                UIClips.this.addSelected(clip);
            }

            @Override
            public void addSelectionIndex(int index)
            {
                UIClips.this.selection.add(index);
            }

            @Override
            public void pickClip(Clip clip)
            {
                UIClips.this.pickClip(clip);
            }

            @Override
            public void pickLastSelectedClip()
            {
                UIClips.this.pickLastSelectedClip();
            }

            @Override
            public void setAddPreview(Vector3i preview)
            {
                UIClips.this.addPreview = preview;
            }
        };
    }

    private ClipTimelineDragHost createDragHost()
    {
        return new ClipTimelineDragHost()
        {
            @Override
            public IUIClipsDelegate getDelegate()
            {
                return UIClips.this.delegate;
            }

            @Override
            public Clips getClips()
            {
                return UIClips.this.clips;
            }

            @Override
            public Scale getScale()
            {
                return UIClips.this.scale;
            }

            @Override
            public int fromGraphX(int mouseX)
            {
                return UIClips.this.fromGraphX(mouseX);
            }

            @Override
            public int toGraphX(int value)
            {
                return UIClips.this.toGraphX(value);
            }

            @Override
            public int fromLayerY(int mouseY)
            {
                return UIClips.this.fromLayerY(mouseY);
            }

            @Override
            public int getLayerHeight()
            {
                return UIClips.this.getLayerHeight();
            }

            @Override
            public List<Clip> getClipsFromSelection()
            {
                return UIClips.this.getClipsFromSelection();
            }

            @Override
            public void notifyFillData()
            {
                UIClips.this.delegate.fillData();
            }

            @Override
            public int getClipHandle(Clip clip, UIContext context, int h)
            {
                return UIClips.this.getClipHandle(clip, context, h);
            }
        };
    }

    private ClipTimelineRenderHost createRenderHost()
    {
        return new ClipTimelineRenderHost()
        {
            @Override
            public Area getTimelineArea()
            {
                return UIClips.this.area;
            }

            @Override
            public Scroll getVerticalScroll()
            {
                return UIClips.this.vertical;
            }

            @Override
            public Scale getScale()
            {
                return UIClips.this.scale;
            }

            @Override
            public Clips getClips()
            {
                return UIClips.this.clips;
            }

            @Override
            public UIClipRenderers getClipRenderers()
            {
                return UIClips.this.renderers;
            }

            @Override
            public IUIClipsDelegate getDelegate()
            {
                return UIClips.this.delegate;
            }

            @Override
            public UIClips getClipsElement()
            {
                return UIClips.this;
            }

            @Override
            public int getLayerCount()
            {
                return UIClips.this.layers;
            }

            @Override
            public int getLayerHeight()
            {
                return UIClips.this.getLayerHeight();
            }

            @Override
            public int toGraphX(int value)
            {
                return UIClips.this.toGraphX(value);
            }

            @Override
            public int toLayerY(int layer)
            {
                return UIClips.this.toLayerY(layer);
            }

            @Override
            public boolean hasEmbeddedView()
            {
                return UIClips.this.hasEmbeddedView();
            }

            @Override
            public boolean hasSelected(int clipIndex)
            {
                return UIClips.this.hasSelected(clipIndex);
            }

            @Override
            public int getClipHandle(Clip clip, UIContext context, int h)
            {
                return UIClips.this.getClipHandle(clip, context, h);
            }

            @Override
            public int getGrabMode()
            {
                return UIClips.this.drag.getGrabMode();
            }

            @Override
            public Vector3i getAddPreview()
            {
                return UIClips.this.addPreview;
            }

            @Override
            public boolean isBoxSelecting()
            {
                return UIClips.this.selecting;
            }

            @Override
            public int getBoxSelectLastX()
            {
                return UIClips.this.lastX;
            }

            @Override
            public int getBoxSelectLastY()
            {
                return UIClips.this.lastY;
            }

            @Override
            public int getLoopMin()
            {
                return UIClips.this.loopMin;
            }

            @Override
            public int getLoopMax()
            {
                return UIClips.this.loopMax;
            }

            @Override
            public Area fillClipArea(Clip clip, Area area, int h)
            {
                return UIClips.this.getClipArea(clip, area, h);
            }
        };
    }

    /* Selection */

    private boolean isSelecting()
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

    private void pickLastSelectedClip()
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

    public Clips getClips()
    {
        return this.clips;
    }

    public void setClips(Clips clips)
    {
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

    private void resetView()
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

    private boolean canEditTimeline()
    {
        return !(this.getParent() instanceof UIClipsPanel clipsPanel) || BbsOpClientState.canEditPanel(clipsPanel.filmPanel);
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

    public void setLoopMin()
    {
        this.loopMin = this.delegate.getCursor();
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

    public UIElement getEmbeddedView()
    {
        return this.embedded;
    }

    public void embedView(UIElement element)
    {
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

        if (this.area.isInside(context) && !this.hasEmbeddedView())
        {
            int mouseX = context.mouseX;
            int mouseY = context.mouseY;
            boolean ctrl = Window.isCtrlPressed();
            boolean shift = Window.isShiftPressed();
            boolean alt = Window.isAltPressed();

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
        this.selecting = false;
        this.scrubbing = false;
        this.scrolling = false;
        this.selectingLoop = -1;

        return super.subMouseReleased(context);
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (this.embedded != null && context.isPressed(GLFW.GLFW_KEY_ESCAPE))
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

        if (this.clips != null && !this.hasEmbeddedView())
        {
            this.vertical.drag(context);
            this.handleInput(context.mouseX, context.mouseY);
            this.handleScrolling(context.mouseX, context.mouseY);
            this.timelineRenderer.paint(context);

            if (this.getParent() instanceof UIClipsPanel clipsPanel)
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

    private Area getClipArea(Clip clip, Area area, int h)
    {
        int tick = clip.tick.get();
        int x = this.toGraphX(tick);
        int y = this.toLayerY(clip.layer.get());
        int w = this.toGraphX(tick + clip.duration.get()) - x;

        area.set(x, y, w, h);

        return area;
    }

    private int getClipHandle(Clip clip, UIContext context, int h)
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
