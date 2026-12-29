package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.math.Operation;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickVisuals;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.toolbar.modes.TimelineInteractionController;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.IUIKeyframeGraph;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.TransformGraphChannels;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeGraph;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UITransformGraphBar;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UITransformKeyframeGraph;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIVector3KeyframeGraph;
import mchorse.bbs_mod.ui.framework.elements.utils.TimelineChrome;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scale;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.pose.UIPoseEditor;
import mchorse.bbs_mod.ui.utils.presets.UICopyPasteController;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.curves.TransformKeys;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.factories.Vector3fKeyframeFactory;
import mchorse.bbs_mod.utils.presets.PresetManager;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

public class UIKeyframes extends UIElement
{
    /** Default width of the names column when no layout setting is available. */
    public static final int LABEL_WIDTH_DEFAULT = 120;
    /** Pixels a tick has, about, when the view is opened with no range of keyframes to fit. */
    private static final double OPEN_ZOOM = 3D;

    /* Editing states */

    public final UIPosePendingKeyframe posePending = new UIPosePendingKeyframe(this);

    private boolean revealPending;
    private DataPath pendingChannel;
    private float pendingTick;
    public boolean anchorKeepWorld = true;

    /** The value of a key of an image track that takes the image off, or {@code null} when the track has no such value (it shows an X in the editor of the key). */
    public Link defaultLink;

    private boolean single;

    private Runnable changeCallback;
    private PasteTickListener pasteTickListener;
    private PasteTickListener keyframeInsertedListener;
    private PasteTickListener keyframeMovedListener;
    private MovedCommittedListener keyframeMovedCommittedListener;
    private Runnable preSubmitKeyframes;
    private Runnable afterBulkTickMutation;
    private PasteTickListener keyframeRemovedListener;
    private Consumer<UIKeyframeGroup> groupCollapseListener;
    private CacheSheetExpander cacheSheetExpander;

    /* Fields */

    public final Area graphArea = new Area();
    public final Area contentArea = new Area();

    private final UIKeyframeDopeSheet dopeSheet = new UIKeyframeDopeSheet(this);
    private final UIKeyframeTrackLayout trackLayout = new UIKeyframeTrackLayout();
    private IUIKeyframeGraph currentGraph = this.dopeSheet;
    /** What the graph of a track of transforms shows. */
    public final TransformGraphChannels transformChannels = new TransformGraphChannels(this);
    private final UITransformGraphBar transformBar = new UITransformGraphBar(this, this.transformChannels);

    /** Whether the view was opened before it had a size: it is set up once it has one. */
    private boolean openPending;
    private final Scale xAxis = new Scale(this.graphArea, ScrollDirection.HORIZONTAL);

    private final Consumer<Keyframe> callback;
    private Consumer<UIContext> backgroundRender;
    private Supplier<Integer> duration;

    private final KeyframesUndoCache undoCache;
    private final KeyframesClipboard clipboard;
    private final KeyframesOperations operations;
    private final KeyframesInputController inputController;

    private IKeyframeTrackHeaderChrome trackHeaderChrome;
    private Predicate<UIKeyframeSheet> trackPickHandler;
    private Predicate<UIKeyframeSheet> trackPickHighlight;
    private BooleanSupplier trackPickActive;
    private Runnable trackPickCancel;

    private UICopyPasteController copyPasteController;
    private final KeyframeActions actions;
    private final TimelineInteractionController interactions = new TimelineInteractionController();
    private UIDraggable labelResizer;
    /** What the button of presets of the context menu says it opens. */
    private IKey presetsLabel = UIKeys.GENERAL_PRESETS;

    public static Map<String, PastedKeyframes> parseKeyframes(MapType data)
    {
        return KeyframesClipboard.parseKeyframes(data);
    }

    public UIKeyframes(Consumer<Keyframe> callback)
    {
        this.callback = callback;
        this.undoCache = new KeyframesUndoCache(this);
        this.clipboard = new KeyframesClipboard(this);
        this.operations = new KeyframesOperations(this);
        this.inputController = new KeyframesInputController(this, this.operations, this.clipboard);

        this.labelResizer = new UIDraggable((context) ->
        {
            int w = context.mouseX - this.area.x;

            this.setLabelWidth(w);
            this.resize();

            for (UIElement p = this.getParent(); p != null; p = p.getParent())
            {
                p.resize();
            }
        });
        this.labelResizer.hoverOnly();
        this.add(this.labelResizer);
        this.add(this.transformBar);

        this.copyPasteController = new UICopyPasteController(PresetManager.KEYFRAMES, "_CopyKeyframes")
            .supplier(this.clipboard::serializeKeyframes)
            .consumer((data, mouseX, mouseY) ->
            {
                double offset = Math.round(this.fromGraphX(mouseX));

                this.pasteKeyframes(parseKeyframes(data), (float) offset, mouseY);
            })
            .previewForm(this::findContextForm)
            .canCopy(() -> this.currentGraph.getSelected() != null);

        this.actions = new KeyframeActions(this, this.operations, this.copyPasteController);
        new KeyframesContextAndKeys(this, this.operations, this.copyPasteController, this.actions).register();
    }

    public IKey getPresetsLabel()
    {
        return this.presetsLabel;
    }

    /** A timeline whose menu has presets of its own names the ones of keyframes so that they are not taken for those. */
    public UIKeyframes presetsLabel(IKey label)
    {
        this.presetsLabel = label;

        return this;
    }

    /** The mode the timeline is in, if any. */
    public TimelineInteractionController getInteractions()
    {
        return this.interactions;
    }

    private Form findContextForm()
    {
        if (this.currentGraph == null)
        {
            return null;
        }

        for (UIKeyframeSheet sheet : this.currentGraph.getSheets())
        {
            if (sheet.property != null)
            {
                Form form = FormUtils.getForm(sheet.property);

                if (form != null)
                {
                    return form;
                }
            }
        }

        return null;
    }

    public KeyframeActions getActions()
    {
        return this.actions;
    }

    public int getLabelWidth()
    {
        return BBSSettings.editorLayoutSettings.getKeyframeLabelWidth();
    }

    protected void setLabelWidth(int width)
    {
        BBSSettings.editorLayoutSettings.setKeyframeLabelWidth(width);
    }

    public UIKeyframes single()
    {
        this.single = true;

        return this;
    }

    boolean isSingle()
    {
        return this.single;
    }

    public UIKeyframes changed(Runnable runnable)
    {
        this.changeCallback = runnable;

        return this;
    }

    public void triggerChange()
    {
        if (this.changeCallback != null)
        {
            this.changeCallback.run();
        }
    }

    public UIKeyframeDopeSheet getDopeSheet()
    {
        return this.dopeSheet;
    }

    protected void selectNextKeyframe(int direction)
    {
        this.operations.selectNextKeyframe(direction);
    }

    public boolean isStacking()
    {
        return this.operations.isStacking();
    }

    public float getStackOffset()
    {
        return this.operations.getStackOffset();
    }

    void setDragOrigin(int x, int y)
    {
        this.inputController.setOrigin(x, y);
    }

    void discardKeyframeCache()
    {
        this.undoCache.discard();
    }

    /* Sheet editing */

    public boolean isEditing()
    {
        return this.currentGraph != this.dopeSheet;
    }

    public void editSheet(UIKeyframeSheet sheet)
    {
        if (sheet != null && sheet.channel.getFactory() == KeyframeFactories.POSE)
        {
            this.transformChannels.preferBone(sheet, UIPoseEditor.getLastBone());
        }

        this.openSheet(sheet);
    }

    private void openSheet(UIKeyframeSheet sheet)
    {
        this.interactions.cancel();

        if (sheet == null)
        {
            this.currentGraph = this.dopeSheet;
        }
        else
        {
            this.dopeSheet.clearSelection();
            this.dopeSheet.pickSelected();

            if (UITransformKeyframeGraph.supports(sheet))
            {
                this.currentGraph = this.transformChannels.createGraph(sheet);
            }
            else if (sheet.channel.getFactory() instanceof Vector3fKeyframeFactory)
            {
                this.currentGraph = new UIVector3KeyframeGraph(this, sheet);
            }
            else
            {
                this.currentGraph = new UIKeyframeGraph(this, sheet);
            }
        }

        this.resize();

        if (sheet != null)
        {
            this.resetView();
        }
    }

    /** Swaps the graph of the track that is being edited for another one of the same track; the ticks in view stay. */
    public void showGraph(IUIKeyframeGraph graph)
    {
        this.interactions.cancel();
        this.currentGraph = graph;
        this.resize();

        if (graph instanceof UIKeyframeGraph single)
        {
            single.resetViewY(graph.getLastSheet());
        }

        graph.pickSelected();
    }

    /* Caching keyframes */

    public void cacheKeyframes()
    {
        this.undoCache.cacheKeyframes(this.cacheSheetExpander);
    }

    public void submitKeyframes()
    {
        for (UIKeyframeSheet sheet : this.currentGraph.getSheets())
        {
            TransformKeys.refresh(sheet.channel);
        }

        this.undoCache.submitKeyframes(this.cacheSheetExpander, this.preSubmitKeyframes);
    }

    /* Copy-pasting */

    protected void pasteKeyframes(Map<String, PastedKeyframes> keyframes, float offset, int mouseY)
    {
        this.clipboard.pasteKeyframes(keyframes, offset, mouseY, this.pasteTickListener);
    }

    public void ensureCachedSheet(UIKeyframeSheet sheet)
    {
        this.undoCache.ensureCachedSheet(sheet);
    }

    public void expandCacheAroundSheet(UIKeyframeSheet focus)
    {
        this.undoCache.expandCacheAroundSheet(focus, this.cacheSheetExpander);
    }

    public void ensureCachedChannels(Collection<KeyframeChannel<?>> channels)
    {
        this.undoCache.ensureCachedChannels(channels);
    }

    public UIKeyframes pasteTickListener(PasteTickListener listener)
    {
        this.pasteTickListener = listener;

        return this;
    }

    public UIKeyframes keyframeInsertedListener(PasteTickListener listener)
    {
        this.keyframeInsertedListener = listener;

        return this;
    }

    public UIKeyframes keyframeMovedListener(PasteTickListener listener)
    {
        this.keyframeMovedListener = listener;

        return this;
    }

    public UIKeyframes keyframeMovedCommittedListener(MovedCommittedListener listener)
    {
        this.keyframeMovedCommittedListener = listener;

        return this;
    }

    public UIKeyframes groupCollapseListener(Consumer<UIKeyframeGroup> listener)
    {
        this.groupCollapseListener = listener;

        return this;
    }

    public void notifyGroupCollapsed(UIKeyframeGroup group)
    {
        if (this.groupCollapseListener != null && group != null)
        {
            this.groupCollapseListener.accept(group);
        }
    }

    public UIKeyframes preSubmitKeyframes(Runnable runnable)
    {
        this.preSubmitKeyframes = runnable;

        return this;
    }

    public UIKeyframes afterBulkTickMutation(Runnable runnable)
    {
        this.afterBulkTickMutation = runnable;

        return this;
    }

    public UIKeyframes keyframeRemovedListener(PasteTickListener listener)
    {
        this.keyframeRemovedListener = listener;

        return this;
    }

    void notifyAfterBulkTickMutation()
    {
        if (this.afterBulkTickMutation != null)
        {
            this.afterBulkTickMutation.run();
        }
    }

    public UIKeyframes cacheSheetExpander(CacheSheetExpander expander)
    {
        this.cacheSheetExpander = expander;

        return this;
    }

    public void notifyKeyframeInserted(UIKeyframeSheet sheet, float tick)
    {
        if (this.keyframeInsertedListener != null && sheet != null)
        {
            this.keyframeInsertedListener.onPasted(sheet, tick, tick);
        }
    }

    public void notifyKeyframeMoved(UIKeyframeSheet sheet, float fromTick, float toTick)
    {
        if (this.keyframeMovedListener != null && sheet != null)
        {
            this.keyframeMovedListener.onPasted(sheet, fromTick, toTick);
        }
    }

    public void notifyKeyframeMovedCommitted(UIKeyframeSheet sheet, float fromTick, float toTick, boolean dirty)
    {
        if (this.keyframeMovedCommittedListener != null && sheet != null)
        {
            this.keyframeMovedCommittedListener.onMoved(sheet, fromTick, toTick, dirty);
        }
    }

    public void notifyKeyframeRemoved(UIKeyframeSheet sheet, float tick)
    {
        if (this.keyframeRemovedListener != null && sheet != null)
        {
            this.keyframeRemovedListener.onPasted(sheet, tick, tick);
        }
    }

    /* Getters & setters */

    public UIKeyframes backgroundRenderer(Consumer<UIContext> backgroundRender)
    {
        this.backgroundRender = backgroundRender;

        return this;
    }

    public UIKeyframes duration(Supplier<Integer> duration)
    {
        this.duration = duration;

        return this;
    }

    public IUIKeyframeGraph getGraph()
    {
        return this.currentGraph;
    }

    public Scale getXAxis()
    {
        return this.xAxis;
    }

    public int getDuration()
    {
        return this.duration == null ? 0 : this.duration.get();
    }

    public float getTick()
    {
        return (float) this.fromGraphX(this.getContext().mouseX);
    }

    public boolean isSelecting()
    {
        return this.inputController.isSelecting();
    }

    public boolean isNavigating()
    {
        return this.inputController.isNavigating();
    }

    /* Sheet management */

    public void removeAllSheets()
    {
        this.posePending.clear();
        this.trackLayout.clear();
        this.dopeSheet.removeAllSheets();
    }

    public void organizeTracks()
    {
        this.dopeSheet.replaceElements(this.trackLayout.organize(new ArrayList<>(this.dopeSheet.getSheets())));
    }

    public void addSheet(UIKeyframeSheet sheet)
    {
        this.dopeSheet.addSheet(sheet);
    }

    public void addElement(UIKeyframeElement element)
    {
        this.dopeSheet.addElement(element);
    }

    public UIKeyframes trackHeaderChrome(IKeyframeTrackHeaderChrome chrome)
    {
        this.trackHeaderChrome = chrome;

        return this;
    }

    public IKeyframeTrackHeaderChrome getTrackHeaderChrome()
    {
        return this.trackHeaderChrome;
    }

    public UIKeyframes trackPickHandler(Predicate<UIKeyframeSheet> handler)
    {
        this.trackPickHandler = handler;

        return this;
    }

    public UIKeyframes trackPickHighlight(Predicate<UIKeyframeSheet> highlight)
    {
        this.trackPickHighlight = highlight;

        return this;
    }

    public UIKeyframes trackPickActive(BooleanSupplier active)
    {
        this.trackPickActive = active;

        return this;
    }

    public UIKeyframes trackPickCancel(Runnable cancel)
    {
        this.trackPickCancel = cancel;

        return this;
    }

    public Predicate<UIKeyframeSheet> getTrackPickHandler()
    {
        return this.trackPickHandler;
    }

    public boolean isTrackPickActive()
    {
        return this.trackPickActive != null && this.trackPickActive.getAsBoolean();
    }

    void cancelTrackPick()
    {
        if (this.trackPickCancel != null)
        {
            this.trackPickCancel.run();
        }
    }

    public boolean shouldHighlightTrackPick(UIKeyframeSheet sheet)
    {
        return this.interactions.highlights(sheet) || this.trackPickHighlight != null && sheet != null && this.trackPickHighlight.test(sheet);
    }

    public boolean tryTrackPick(UIKeyframeSheet sheet)
    {
        return this.trackPickHandler != null && sheet != null && this.trackPickHandler.test(sheet);
    }

    public void pickKeyframe(Keyframe keyframe)
    {
        if (keyframe != null && keyframe.getParent() instanceof KeyframeChannel<?> channel)
        {
            TransformKeys.refresh(channel);
        }

        this.posePending.picked(keyframe);
        this.getGraph().onCallback(keyframe);

        if (this.callback != null)
        {
            this.callback.accept(keyframe);
        }
    }

    /* Graphing */

    public int toGraphX(double tick)
    {
        return (int) this.xAxis.to(tick);
    }

    public double fromGraphX(int mouseX)
    {
        return this.xAxis.from(mouseX);
    }

    public void resetView()
    {
        this.openPending = false;
        this.currentGraph.resetView();
    }

    /**
     * Sets up the view when the editor is opened: it fits the keyframes, as {@link #resetView} does. When there is no range of them to fit, it starts at the beginning, or around
     * the first keyframe when that is further than what is seen, with ticks that can be told apart, and does not go out to the whole duration. It can be called before the editor is laid out.
     */
    public void openView()
    {
        if (this.area.w <= 0)
        {
            this.openPending = true;

            return;
        }

        this.resetView();

        double shown = this.area.w / OPEN_ZOOM;

        if (this.getKeyframeRange() == null && this.getDuration() > shown)
        {
            double first = this.getFirstTick();
            double start = first > shown ? first - shown / 2D : 0D;

            this.xAxis.viewOffset(start, start + shown, this.area.w, 30);
        }
    }

    /** @return the tick of the first keyframe of any track, or 0 without keyframes */
    private double getFirstTick()
    {
        double first = Double.POSITIVE_INFINITY;

        for (UIKeyframeSheet sheet : this.currentGraph.getSheets())
        {
            if (!sheet.channel.isEmpty())
            {
                first = Math.min(first, sheet.channel.get(0).getTick());
            }
        }

        return Double.isInfinite(first) ? 0D : first;
    }

    /** @return the first and the last tick of the keyframes, or {@code null} when no track has more than one */
    @SuppressWarnings("rawtypes")
    private int[] getKeyframeRange()
    {
        int c = 0;
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;

        for (UIKeyframeSheet property : this.currentGraph.getSheets())
        {
            List keyframes = property.channel.getKeyframes();

            for (Object object : keyframes)
            {
                Keyframe frame = (Keyframe) object;

                min = Integer.min((int) frame.getTick(), min);
                max = Integer.max((int) frame.getTick(), max);
            }

            c = Math.max(c, keyframes.size());
        }

        return c <= 1 ? null : new int[] {min, max};
    }

    public void resetViewX()
    {
        int[] range = this.getKeyframeRange();
        int min = range == null ? 0 : range[0];
        int max = range == null ? this.getDuration() : range[1];

        if (Math.abs(max - min) > 0.01F)
        {
            this.xAxis.viewOffset(min, max, this.area.w, 30);
        }
        else
        {
            this.xAxis.set(0, 2);
        }
    }

    public Area getGrabbingArea(UIContext context)
    {
        return this.inputController.getGrabbingArea(context, this.hasTimelineChrome());
    }

    /* User input */

    @Override
    public void resize()
    {
        double minValue = this.xAxis.getMinValue();
        double maxValue = this.xAxis.getMaxValue();

        int labelWidth = this.getLabelWidth();
        boolean showLabelResizer = this.currentGraph == this.dopeSheet;

        this.labelResizer.setVisible(showLabelResizer);

        if (showLabelResizer)
        {
            this.labelResizer.relative(this).x(labelWidth - 3).y(0.35F).w(6).h(0.3F);
        }

        boolean showTransformBar = this.isEditing() && UITransformKeyframeGraph.supports(this.currentGraph.getLastSheet());
        int footer = this.hasTimelineChrome() ? TimelineChrome.FOOTER_HEIGHT : 0;

        this.transformBar.setVisible(showTransformBar);
        this.transformBar.relative(this).x(0).y(1F, -footer - UITransformGraphBar.HEIGHT).w(1F).h(UITransformGraphBar.HEIGHT);

        super.resize();

        if (showLabelResizer)
        {
            this.graphArea.copy(this.area);
            this.graphArea.x += labelWidth;
            this.graphArea.w -= labelWidth;
        }
        else
        {
            this.graphArea.copy(this.area);
        }

        this.contentArea.copy(this.area);

        if (this.hasTimelineChrome())
        {
            TimelineChrome.content(this.area, this.contentArea);
        }

        if (showTransformBar)
        {
            this.contentArea.h = Math.max(0, this.contentArea.h - UITransformGraphBar.HEIGHT);

            /* Without a footer, what is written at the bottom of the graph goes over the bar */
            if (footer == 0)
            {
                this.graphArea.h = this.contentArea.h;
            }
        }

        this.currentGraph.resize();

        if (!Operation.equals(minValue, maxValue))
        {
            this.xAxis.view(minValue, maxValue);
        }

        if (this.openPending)
        {
            this.openView();
        }
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        Boolean handled = this.inputController.handleMouseClicked(context);

        return handled != null ? handled : super.subMouseClicked(context);
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        this.inputController.handleMouseReleased(context);

        return super.subMouseReleased(context);
    }

    @Override
    protected boolean subMouseScrolled(UIContext context)
    {
        if (this.inputController.handleMouseScrolled(context))
        {
            return true;
        }

        return super.subMouseScrolled(context);
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (this.inputController.handleKeyPressed(context))
        {
            return true;
        }

        return super.subKeyPressed(context);
    }

    /* Rendering */

    @Override
    public void render(UIContext context)
    {
        this.posePending.validate();
        super.render(context);

        if (this.pendingChannel != null)
        {
            DataPath channel = this.pendingChannel;

            this.pendingChannel = null;

            for (UIKeyframeSheet sheet : this.currentGraph.getSheets())
            {
                if (channel.equals(sheet.channel.getPath()))
                {
                    this.currentGraph.revealAt(sheet, this.pendingTick);

                    break;
                }
            }
        }

        if (this.revealPending)
        {
            this.revealPending = false;
            this.currentGraph.revealSelection();
        }

        this.handleMouse(context);

        context.batcher.clip(this.area, context);

        context.batcher.clip(this.contentArea, context);
        this.renderBackground(context);
        this.currentGraph.render(context);

        if (this.inputController.isSelecting())
        {
            context.batcher.normalizedBox(this.inputController.getOriginalX(), this.inputController.getOriginalY(), context.mouseX, context.mouseY, Colors.setA(Colors.ACTIVE, 0.25F));
        }

        this.currentGraph.postRender(context);

        if (this.interactions.isActive() && this.graphArea.isInside(context))
        {
            context.batcher.clip(this.graphArea, context);
            this.interactions.renderPreview(context);
            context.batcher.unclip(context);
        }

        context.batcher.unclip(context);

        if (this.hasTimelineChrome())
        {
            TimelineChrome.render(context, this.area, this.graphArea, this.xAxis, this.xAxis.getMult());
        }

        this.renderForeground(context);
        this.transformBar.renderBar(context);
        context.batcher.unclip(context);

        this.interactions.renderHint(context, this.graphArea);

        if (this.operations.getHint() != null)
        {
            ModifierTrackPickVisuals.renderHint(context, this.graphArea, this.operations.getHint());
        }

        if (this.labelResizer.isVisible() && (this.labelResizer.area.isInside(context) || this.labelResizer.isDragging()))
        {
            Area a = this.labelResizer.area;

            Scroll.bar(context.batcher, a.x, a.y, a.ex(), a.ey(), Colors.A100);
        }
    }

    protected void handleMouse(UIContext context)
    {
        this.inputController.handleMouse(context);
    }

    protected void moveNoKeyframes(UIContext context)
    {}

    protected void renderBackground(UIContext context)
    {
        this.area.render(context.batcher, Colors.A50);

        int duration = this.getDuration();

        if (duration > 0)
        {
            int leftBorder = this.toGraphX(0);
            int rightBorder = this.toGraphX(duration);

            if (leftBorder > this.graphArea.x)
            {
                context.batcher.box(this.graphArea.x, this.graphArea.y, Math.min(this.graphArea.ex(), leftBorder), this.graphArea.y + this.graphArea.h, Colors.A50);
            }

            if (rightBorder < this.graphArea.ex())
            {
                context.batcher.box(Math.max(this.graphArea.x, rightBorder), this.graphArea.y, this.graphArea.ex(), this.graphArea.y + this.graphArea.h, Colors.A50);
            }
        }

        if (this.backgroundRender != null)
        {
            if (this.currentGraph == this.dopeSheet)
            {
                context.batcher.clip(this.graphArea, context);
                this.backgroundRender.accept(context);
                context.batcher.unclip(context);
            }
            else
            {
                this.backgroundRender.accept(context);
            }
        }
    }

    protected boolean hasTimelineChrome()
    {
        return false;
    }

    protected void renderForeground(UIContext context)
    {}

    /* Caching state */

    public KeyframeState cacheState()
    {
        KeyframeState state = new KeyframeState();

        state.extra.putString("editing_track", this.isEditing() ? this.currentGraph.getLastSheet().id : "");
        state.extra.putDouble("x_min", this.xAxis.getMinValue());
        state.extra.putDouble("x_max", this.xAxis.getMaxValue());
        this.currentGraph.saveState(state.extra);
        this.transformChannels.save(state.extra);

        for (UIKeyframeSheet property : this.currentGraph.getSheets())
        {
            state.selected.add(new ArrayList<>(property.selection.getIndices()));
        }

        return state;
    }

    public void applyState(KeyframeState state)
    {
        if (state.extra.has("editing_track"))
        {
            String id = state.extra.getString("editing_track");

            this.transformChannels.restore(state.extra);
            this.openSheet(id.isEmpty() ? null : this.dopeSheet.getSheet(id));
        }

        /* The view stays where it is: the zoom and the scroll of the moment of the edit are not restored, the selection is only brought into view */
        List<UIKeyframeSheet> properties = this.currentGraph.getSheets();

        for (int i = 0; i < properties.size(); i++)
        {
            if (CollectionUtils.inRange(state.selected, i))
            {
                properties.get(i).selection.clear();
                properties.get(i).selection.addAll(state.selected.get(i));
            }
        }

        this.currentGraph.pickSelected();

        /* It waits for the next frame: the editor is laid out by then, whatever the undo rebuilt */
        this.revealPending = true;
    }

    /** The keyframe of the channel at the tick changed (an undo, a redo): the view moves to it, in the next frame, when it is out of view */
    public void revealChange(DataPath channel, float tick)
    {
        this.pendingChannel = channel;
        this.pendingTick = tick;
    }

    public void copyViewport(UIKeyframes lastEditor)
    {
        this.trackLayout.copyState(lastEditor.trackLayout);
        this.getDopeSheet().setTrackHeight(lastEditor.getDopeSheet().getTrackHeight());
        this.getXAxis().copy(lastEditor.getXAxis());
        this.getDopeSheet().getYAxis().copy(lastEditor.getDopeSheet().getYAxis());
    }

    @FunctionalInterface
    public interface PasteTickListener
    {
        public void onPasted(UIKeyframeSheet sheet, float sourceTick, float destTick);
    }

    @FunctionalInterface
    public interface MovedCommittedListener
    {
        public void onMoved(UIKeyframeSheet sheet, float sourceTick, float destTick, boolean dirty);
    }

    public interface CacheSheetExpander
    {
        public void contributeSheets(List<UIKeyframeSheet> allSheets, List<UIKeyframeSheet> into);

        public default List<KeyframeChannel<?>> extraChannels(List<UIKeyframeSheet> allSheets)
        {
            return List.of();
        }

        public default void contributeFocusedSheet(
            UIKeyframeSheet focus,
            List<UIKeyframeSheet> allSheets,
            List<UIKeyframeSheet> into
        )
        {}

        public default List<KeyframeChannel<?>> extraChannelsFocused(
            UIKeyframeSheet focus,
            List<UIKeyframeSheet> allSheets
        )
        {
            return List.of();
        }
    }

    public static class PastedKeyframes
    {
        public IKeyframeFactory factory;
        public List<Keyframe> keyframes = new ArrayList<>();

        public PastedKeyframes(IKeyframeFactory factory)
        {
            this.factory = factory;
        }
    }
}
