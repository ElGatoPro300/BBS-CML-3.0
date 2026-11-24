package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.math.Operation;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.IUIKeyframeGraph;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.KeyframeType;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeGraph;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UITransformKeyframeGraph;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIVector3KeyframeGraph;
import mchorse.bbs_mod.ui.framework.elements.utils.TimelineChrome;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scale;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.presets.UICopyPasteController;
import mchorse.bbs_mod.ui.utils.presets.UIPresetContextMenu;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.factories.Vector3fKeyframeFactory;
import mchorse.bbs_mod.utils.presets.PresetManager;

import org.joml.Vector3f;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

public class UIKeyframes extends UIElement
{
    /* Editing states */

    public final UIPosePendingKeyframe posePending = new UIPosePendingKeyframe(this);
    public boolean anchorKeepWorld = true;

    /** The value of a key of an image track that takes the image off, or {@code null} when the track has no such value (it shows an X in the editor of the key). */
    public Link defaultLink;

    private boolean selecting;
    private boolean navigating;
    private int dragging = -1;
    private Pair<Keyframe, KeyframeType> draggingData;
    private boolean scaling;
    private float scalingAnchor;
    private Map<Keyframe, Float> scaleTicks = new HashMap<>();
    private boolean single;

    private boolean stacking;
    private float stackOffset;

    private int lastX;
    private int lastY;
    private int originalX;
    private int originalY;
    private float originalT;
    private Object originalV;

    private Runnable changeCallback;
    /**
     * Optional hook after a keyframe is pasted/duplicated onto a sheet
     * (clipboard paste and alt+click column duplicate). Args: sheet, source tick
     * before remapping, destination tick after insert.
     */
    private PasteTickListener pasteTickListener;
    /** Fired after a keyframe is inserted on a sheet (ctrl+click create, etc.). */
    private PasteTickListener keyframeInsertedListener;
    /**
     * Fired before selected dope keys shift by a tick delta (drag / nudge).
     * Args: sheet, tick before move, tick after move.
     */
    private PasteTickListener keyframeMovedListener;
    /**
     * Fired after selected keys have been relocated ({@code setTickBy} done).
     * Args: sheet, tick before move, tick after move, dirty (false = live drag).
     */
    private MovedCommittedListener keyframeMovedCommittedListener;
    /** Runs immediately before {@link #submitKeyframes()} (e.g. defer column merge). */
    private Runnable preSubmitKeyframes;
    /**
     * Fired after bulk tick rewrites that bypass per-key move listeners
     * (scale commit, spread, round, stack). Hosts can repair domain invariants.
     */
    private Runnable afterBulkTickMutation;
    /**
     * Fired before selected dope keys are removed. Args: sheet, tick, tick
     * (same) so hosts can drop companion channels at that tick.
     */
    private PasteTickListener keyframeRemovedListener;
    /** Fired after a dope-sheet group fold arrow toggles {@link UIKeyframeGroup#collapsed}. */
    private Consumer<UIKeyframeGroup> groupCollapseListener;
    /**
     * Optional: expand undo cache beyond visually selected sheets (e.g. modifier
     * column siblings) without changing on-screen selection.
     */
    private CacheSheetExpander cacheSheetExpander;

    /* Fields */

    public final Area graphArea = new Area();
    public final Area contentArea = new Area();

    private final UIKeyframeDopeSheet dopeSheet = new UIKeyframeDopeSheet(this);
    private final UIKeyframeTrackLayout trackLayout = new UIKeyframeTrackLayout();
    private IUIKeyframeGraph currentGraph = this.dopeSheet;

    private final Scale xAxis = new Scale(this.graphArea, ScrollDirection.HORIZONTAL);

    private final Consumer<Keyframe> callback;
    private Consumer<UIContext> backgroundRender;
    private Supplier<Integer> duration;

    private SheetCache cache;
    private ChannelCache extraChannelCache;

    private IKeyframeTrackHeaderChrome trackHeaderChrome;
    /**
     * Optional sheet-pick interceptor (e.g. Replay binding interaction mode).
     * When the predicate returns {@code true}, dope-sheet row clicks must not
     * insert keyframes.
     */
    private Predicate<UIKeyframeSheet> trackPickHandler;
    /** Optional pulse wash for eligible sheets while pick mode is active. */
    private Predicate<UIKeyframeSheet> trackPickHighlight;
    /** When true, Esc/right-click cancel path is armed (film track-pick). */
    private BooleanSupplier trackPickActive;
    private Runnable trackPickCancel;

    private UICopyPasteController copyPasteController;

    private UIDraggable labelResizer;

    /** Default width of the names column when no layout setting is available. */
    public static final int LABEL_WIDTH_DEFAULT = 120;

    public UIKeyframes(Consumer<Keyframe> callback)
    {
        this.callback = callback;

        this.labelResizer = new UIDraggable((context) ->
        {
            int w = context.mouseX - this.area.x;
            this.setLabelWidth(w);
            this.resize();
            /* Notify parents so e.g. replay editor can sync its category bar width */
            for (UIElement p = this.getParent(); p != null; p = p.getParent())
            {
                p.resize();
            }
        });
        this.labelResizer.hoverOnly();
        this.add(this.labelResizer);

        this.copyPasteController = new UICopyPasteController(PresetManager.KEYFRAMES, "_CopyKeyframes")
            .supplier(this::serializeKeyframes)
            .consumer((data, mouseX, mouseY) ->
            {
                double offset = Math.round(this.fromGraphX(mouseX));

                this.pasteKeyframes(parseKeyframes(data), (float) offset, mouseY);
            })
            .canCopy(() -> this.currentGraph.getSelected() != null);

        /* Context menu items */
        this.context((menu) ->
        {
            UIContext context = this.getContext();
            int mouseX = context.mouseX;
            int mouseY = context.mouseY;
            boolean hasSelected = this.currentGraph.getSelected() != null;

            menu.custom(new UIPresetContextMenu(this.copyPasteController, mouseX, mouseY)
                .labels(UIKeys.KEYFRAMES_CONTEXT_COPY, UIKeys.KEYFRAMES_CONTEXT_PASTE));

            if (!this.single)
            {
                if (this.isEditing())
                {
                    menu.action(Icons.CLOSE, UIKeys.KEYFRAMES_CONTEXT_EXIT_TRACK, () -> this.editSheet(null));
                }
                else
                {
                    UIKeyframeSheet sheet = this.dopeSheet.getSheet(this.getContext().mouseY);

                    if (sheet != null && (KeyframeFactories.isNumeric(sheet.channel.getFactory()) || UITransformKeyframeGraph.supports(sheet)))
                    {
                        menu.action(Icons.EDIT, UIKeys.KEYFRAMES_CONTEXT_EDIT_TRACK.format(sheet.title.get()), () -> this.editSheet(sheet));
                    }
                }
            }

            menu.action(Icons.SEARCH, UIKeys.KEYFRAMES_CONTEXT_ADJUST_VALUES, () -> this.adjustValues());
            menu.action(Icons.ARROW_LEFT, UIKeys.KEYFRAMES_KEYS_SELECT_LEFT, () -> this.selectAfter(mouseX, mouseY, -1));
            menu.action(Icons.ARROW_RIGHT, UIKeys.KEYFRAMES_KEYS_SELECT_RIGHT, () -> this.selectAfter(mouseX, mouseY, 1));

            menu.action(Icons.MAXIMIZE, UIKeys.KEYFRAMES_CONTEXT_MAXIMIZE, this::resetView);
            menu.action(Icons.FULLSCREEN, UIKeys.KEYFRAMES_CONTEXT_SELECT_ALL, () -> this.currentGraph.selectAll());

            if (hasSelected)
            {
                menu.action(Icons.CONVERT, UIKeys.KEYFRAMES_CONTEXT_SPREAD, this::spreadKeyframes);
                menu.action(Icons.OUTLINE_SPHERE, UIKeys.KEYFRAMES_CONTEXT_ROUND, this::roundKeyframes);
                menu.action(Icons.REMOVE, UIKeys.KEYFRAMES_CONTEXT_REMOVE, () -> this.currentGraph.removeSelected());
            }
        });

        /* Keys */
        IKey category = UIKeys.KEYFRAMES_KEYS_CATEGORY;
        Supplier<Boolean> canModify = () -> !this.scaling;

        this.keys().register(Keys.KEYFRAMES_MAXIMIZE, this::resetView).inside().category(category);
        this.keys().register(Keys.KEYFRAMES_SELECT_ALL, () -> this.currentGraph.selectAll()).inside().category(category).active(canModify);
        this.keys().register(Keys.KEYFRAMES_SELECT_TRACK, this::selectAllOnTrackUnderCursor).inside().category(category).active(canModify);
        this.keys().register(Keys.KEYFRAMES_SELECT_TRACK_LEFT, () -> this.selectTrackSideUnderCursor(-1)).inside().category(category).active(canModify);
        this.keys().register(Keys.KEYFRAMES_SELECT_TRACK_RIGHT, () -> this.selectTrackSideUnderCursor(1)).inside().category(category).active(canModify);
        this.keys().register(Keys.COPY, () ->
        {
            if (this.copyPasteController.copy()) UIUtils.playClick();
        }).inside().category(category);
        this.keys().register(Keys.CUT, () ->
        {
            if (this.copyPasteController.cut(() -> this.currentGraph.removeSelected()))
            {
                UIUtils.playClick();
            }
        }).inside().category(category).active(() -> canModify.get() && this.copyPasteController.canCopy());
        this.keys().register(Keys.PASTE, () ->
        {
            UIContext context = this.getContext();

            if (this.copyPasteController.paste(context.mouseX, context.mouseY)) UIUtils.playClick();
        }).inside().category(category).active(canModify);
        this.keys().register(Keys.PRESETS, () ->
        {
            UIContext context = this.getContext();

            if (this.copyPasteController.canPreviewPresets())
            {
                this.copyPasteController.openPresets(context, context.mouseX, context.mouseY);
                UIUtils.playClick();
            }
        }).category(category).active(canModify);
        this.keys().register(Keys.DELETE, () -> this.currentGraph.removeSelected()).inside().category(category).active(canModify);
        this.keys().register(Keys.KEYFRAMES_SELECT_LEFT, () ->
        {
            UIContext context = this.getContext();

            this.selectAfter(context.mouseX, context.mouseY, -1);
        }).category(category).active(canModify);
        this.keys().register(Keys.KEYFRAMES_SELECT_RIGHT, () ->
        {
            UIContext context = this.getContext();

            this.selectAfter(context.mouseX, context.mouseY, 1);
        }).category(category).active(canModify);
        this.keys().register(Keys.KEYFRAMES_SELECT_SAME, this::selectSame).category(category).active(canModify);
        this.keys().register(Keys.KEYFRAMES_SCALE_TIME, this::scaleTime).inside().category(category);
        this.keys().register(Keys.KEYFRAMES_STACK_KEYFRAMES, () -> this.stackKeyframes(false)).inside().category(category);
        this.keys().register(Keys.KEYFRAMES_SELECT_PREV, () -> this.selectNextKeyframe(-1)).category(category);
        this.keys().register(Keys.KEYFRAMES_SELECT_NEXT, () -> this.selectNextKeyframe(1)).category(category);
        this.keys().register(Keys.KEYFRAMES_SPREAD, this::spreadKeyframes).category(category);
        this.keys().register(Keys.KEYFRAMES_ADJUST_VALUES, this::adjustValues).category(category);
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

    private void adjustValues()
    {
        this.getContext().replaceContextMenu((menu2) ->
        {
            menu2.autoKeys();
            menu2.action(Icons.ARROW_LEFT, UIKeys.KEYFRAMES_CONTEXT_ADJUST_VALUES_LEFT, () -> this.adjustValues(false));
            menu2.action(Icons.ARROW_RIGHT, UIKeys.KEYFRAMES_CONTEXT_ADJUST_VALUES_RIGHT, () -> this.adjustValues(true));
        });
    }

    private void adjustValues(boolean last)
    {
        for (UIKeyframeSheet sheet : this.getGraph().getSheets())
        {
            List<Keyframe> selected = sheet.selection.getSelected();
            IKeyframeFactory factory = sheet.channel.getFactory();

            if (selected.size() < 2 || !KeyframeFactories.isNumeric(factory))
            {
                continue;
            }

            sheet.channel.preNotify();

            int index = last ? selected.size() - 1 : 0;
            int previous = last ? selected.size() - 2 : 1;

            Keyframe kf = selected.get(index);
            Keyframe prevKf = selected.get(previous);

            if (factory instanceof Vector3fKeyframeFactory)
            {
                Vector3f v1 = (Vector3f) kf.getValue();
                Vector3f v2 = (Vector3f) prevKf.getValue();
                Vector3f diff = new Vector3f(v1).sub(v2);

                selected.remove(index);

                for (Keyframe keyframe : selected)
                {
                    keyframe.setValue(new Vector3f((Vector3f) keyframe.getValue()).add(diff));
                }
            }
            else
            {
                double difference = factory.getY(kf.getValue()) - factory.getY(prevKf.getValue());

                selected.remove(index);

                for (Keyframe keyframe : selected)
                {
                    keyframe.setValue(factory.yToValue(factory.getY(keyframe.getValue()) + difference));
                }
            }

            sheet.channel.postNotify();
        }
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

    private void selectAllOnTrackUnderCursor()
    {
        UIContext context = this.getContext();
        UIKeyframeSheet sheet = this.currentGraph.getSheet(context.mouseY);

        if (sheet != null)
        {
            this.currentGraph.clearSelection();
            sheet.selection.all();
            this.currentGraph.pickSelected();
        }
    }

    /**
     * Like {@link #selectAllOnTrackUnderCursor()} but only keyframes on one side of the cursor time
     * (same behavior as Ctrl+, / Ctrl+. but scoped to the track under the mouse).
     */
    private void selectTrackSideUnderCursor(int direction)
    {
        UIContext context = this.getContext();
        UIKeyframeSheet sheet = this.currentGraph.getSheet(context.mouseY);

        if (sheet != null)
        {
            float tick = (float) this.fromGraphX(context.mouseX);

            this.currentGraph.clearSelection();
            sheet.selection.after(tick, direction);
            this.currentGraph.pickSelected();
        }
    }

    protected void selectNextKeyframe(int direction)
    {
        IUIKeyframeGraph graph = this.getGraph();
        Keyframe keyframe = graph.getSelected();

        if (keyframe == null)
        {
            UIContext context = this.getContext();
            UIKeyframeSheet sheet = this.getGraph().getSheet(context.mouseY);
            KeyframeSegment segment = sheet.channel.find((float) this.fromGraphX(context.mouseX));

            if (segment != null)
            {
                keyframe = direction < 0 ? segment.a : segment.b;

                graph.clearSelection();
                graph.selectKeyframe(keyframe);

                return;
            }
        }

        if (keyframe != null)
        {
            KeyframeChannel channel = (KeyframeChannel) keyframe.getParent();
            int existingIndex = channel.getKeyframes().indexOf(keyframe);
            int index = MathUtils.cycler(existingIndex + direction, channel.getAll());
            Keyframe nextKeyframe = channel.get(index);

            graph.clearSelection();
            graph.selectKeyframe(nextKeyframe);
        }
    }

    private void selectAfter(int mouseX, int mouseY, int direction)
    {
        float tick = this.snapToKeyColumn((float) this.fromGraphX(mouseX), (float) Math.abs(this.fromGraphX(mouseX + 4) - this.fromGraphX(mouseX)));

        if (!Window.isShiftPressed())
        {
            this.currentGraph.selectAfter(tick, direction);
        }
        else
        {
            this.currentGraph.getSheet(mouseY).selection.after(tick, direction);
            this.currentGraph.pickSelected();
        }
    }

    /** A cursor a few pixels off a key column is on it, so the keys of that column are included in the selection. */
    private float snapToKeyColumn(float tick, float tolerance)
    {
        float best = tick;
        float distance = tolerance;

        for (UIKeyframeSheet sheet : this.currentGraph.getSheets())
        {
            for (Object object : sheet.channel.getKeyframes())
            {
                float keyTick = ((Keyframe) object).getTick();

                if (Math.abs(keyTick - tick) <= distance)
                {
                    distance = Math.abs(keyTick - tick);
                    best = keyTick;
                }
            }
        }

        return best;
    }

    private void selectSame()
    {
        UIContext context = this.getContext();
        Pair<Keyframe, KeyframeType> keyframe = this.currentGraph.findKeyframe(context.mouseX, context.mouseY);

        if (keyframe != null)
        {
            if (!Window.isShiftPressed())
            {
                this.currentGraph.clearSelection();
            }

            for (UIKeyframeSheet sheet : this.currentGraph.getSheets())
            {
                List<Keyframe> list = sheet.channel.getList();

                for (int i = 0; i < list.size(); i++)
                {
                    Keyframe kf = list.get(i);

                    if (kf.getFactory().compare(keyframe.a.getValue(), kf.getValue()))
                    {
                        sheet.selection.add(i);
                    }
                }
            }

            this.currentGraph.pickSelected();
        }
    }

    private void scaleTime()
    {
        if (this.scaling)
        {
            this.finishScaling(false);

            return;
        }

        UIContext context = this.getContext();

        this.scaling = true;
        this.scaleTicks.clear();
        this.scalingAnchor = Integer.MAX_VALUE;
        this.originalX = context.mouseX;
        this.originalY = context.mouseY;

        for (UIKeyframeSheet sheet : this.currentGraph.getSheets())
        {
            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                this.scaleTicks.put(keyframe, keyframe.getTick());
                this.scalingAnchor = Math.min(this.scalingAnchor, keyframe.getTick());
            }
        }

        /* BEFORE snapshot before live silent tick moves. */
        this.cacheKeyframes();
    }

    /**
     * Commit or cancel an in-progress scale. Cancel restores original ticks
     * and discards the BEFORE cache; commit repairs then submits undo.
     */
    private void finishScaling(boolean cancel)
    {
        if (!this.scaling)
        {
            return;
        }

        this.scaling = false;

        if (cancel)
        {
            for (Map.Entry<Keyframe, Float> entry : this.scaleTicks.entrySet())
            {
                entry.getKey().setTick(entry.getValue(), false);
            }

            this.discardKeyframeCache();

            return;
        }

        this.notifyAfterBulkTickMutation();
        this.submitKeyframes();
    }

    private void stackKeyframes(boolean cancel)
    {
        if (this.stacking)
        {
            this.stacking = false;

            if (!cancel)
            {
                this.runBulkTickMutation(() ->
                {
                    UIContext context = this.getContext();
                    List<UIKeyframeSheet> sheets = new ArrayList<>();
                    float currentTick = (float) this.fromGraphX(context.mouseX);

                    for (UIKeyframeSheet sheet : this.getGraph().getSheets())
                    {
                        if (sheet.selection.hasAny())
                        {
                            sheets.add(sheet);
                        }
                    }

                    for (UIKeyframeSheet current : sheets)
                    {
                        List<Keyframe> selected = current.selection.getSelected();
                        float mMin = Integer.MAX_VALUE;
                        float mMax = Integer.MIN_VALUE;

                        for (Keyframe keyframe : selected)
                        {
                            mMin = Math.min(keyframe.getTick(), mMin);
                            mMax = Math.max(keyframe.getTick(), mMax);
                        }

                        float length = mMax - mMin + this.getStackOffset();
                        int times = (int) Math.max(1, Math.ceil((currentTick - mMax) / length));
                        float x = 0;

                        current.selection.clear();

                        for (int i = 0; i < times; i++)
                        {
                            for (Keyframe keyframe : selected)
                            {
                                float tick = mMax + this.getStackOffset() + (keyframe.getTick() - mMin) + x;
                                int index = current.channel.insert(
                                    tick,
                                    keyframe.getFactory().copy(keyframe.getValue()),
                                    false
                                );
                                Keyframe kf = current.channel.get(index);

                                kf.copy(keyframe);
                                kf.setTick(tick);
                                current.selection.add(index);
                            }

                            x += length;
                        }
                    }
                });
            }

            return;
        }

        this.stacking = true;
        this.stackOffset = 1;
    }

    public boolean isStacking()
    {
        return this.stacking;
    }

    public float getStackOffset()
    {
        return this.stackOffset;
    }

    private void roundKeyframes()
    {
        this.runBulkTickMutation(() ->
        {
            for (UIKeyframeSheet sheet : this.getGraph().getSheets())
            {
                List<Keyframe> selected = sheet.selection.getSelected();

                if (selected.isEmpty())
                {
                    continue;
                }

                for (Keyframe kf : selected)
                {
                    kf.setTick(Math.round(kf.getTick()), false);
                }
            }
        });
    }

    private void spreadKeyframes()
    {
        this.runBulkTickMutation(() ->
        {
            for (UIKeyframeSheet sheet : this.getGraph().getSheets())
            {
                List<Keyframe> selected = sheet.selection.getSelected();

                if (selected.isEmpty())
                {
                    continue;
                }

                int min = Integer.MAX_VALUE;
                int max = Integer.MIN_VALUE;

                for (Keyframe keyframe : selected)
                {
                    int index = sheet.channel.getKeyframes().indexOf(keyframe);

                    min = Math.min(min, index);
                    max = Math.max(max, index);
                }

                Keyframe minKf = sheet.channel.get(min);
                Keyframe maxKf = sheet.channel.get(max);
                int count = max - min;
                float distance = (maxKf.getTick() - minKf.getTick()) / count;

                for (int i = 1; i < count; i++)
                {
                    int index = i + min;
                    Keyframe kf = sheet.channel.get(index);

                    kf.setTick(minKf.getTick() + i * distance, false);
                }

                sheet.selection.clear();

                for (int i = min; i <= max; i++)
                {
                    sheet.selection.add(i);
                }
            }

            this.getGraph().pickSelected();
        });
    }

    /**
     * Bulk tick rewrite (spread / round / stack / future ops): one undo step
     * that includes host {@link #afterBulkTickMutation} repairs (e.g. modifier
     * column invariant).
     */
    private void runBulkTickMutation(Runnable mutation)
    {
        this.cacheKeyframes();

        if (mutation != null)
        {
            mutation.run();
        }

        this.notifyAfterBulkTickMutation();
        this.submitKeyframes();
    }

    private void discardKeyframeCache()
    {
        this.cache = null;
        this.extraChannelCache = null;
    }

    /* Sheet editing */

    public boolean isEditing()
    {
        return this.currentGraph != this.dopeSheet;
    }

    public void editSheet(UIKeyframeSheet sheet)
    {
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
                this.currentGraph = new UITransformKeyframeGraph(this, sheet);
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

        if (sheet != null) this.resetView();
    }

    /* Caching keyframes */

    public void cacheKeyframes()
    {
        List<UIKeyframeSheet> sheets = this.currentGraph.getSheets();

        this.cache = new SheetCache(sheets, this.cacheSheetExpander);
        this.extraChannelCache = ChannelCache.capture(
            this.cacheSheetExpander == null
                ? List.of()
                : this.cacheSheetExpander.extraChannels(sheets)
        );
    }

    public void submitKeyframes()
    {
        if (this.cache == null)
        {
            return;
        }

        if (this.preSubmitKeyframes != null)
        {
            this.preSubmitKeyframes.run();
        }

        /* Cache selection indices */
        Map<UIKeyframeSheet, Pair<List<Integer>, List<Integer>>> selection = new HashMap<>();
        List<UIKeyframeSheet> sheets = this.currentGraph.getSheets();

        for (UIKeyframeSheet sheet : sheets)
        {
            List<Integer> last = sheet.sort();

            selection.put(sheet, new Pair<>(last, new ArrayList<>(sheet.selection.getIndices())));
        }

        /*
         * AFTER must cover every sheet from the BEFORE cache. Same-tick coalesce
         * can briefly clear selection; rebuilding AFTER only from selection would
         * omit the dragged sheet and leave the BEFORE restore as the final state
         * (key snaps back to pre-drag tick).
         */
        SheetCache cache = SheetCache.captureAfter(sheets, this.cacheSheetExpander, this.cache);
        ChannelCache afterExtras = ChannelCache.captureAfter(
            this.cacheSheetExpander == null
                ? List.of()
                : this.cacheSheetExpander.extraChannels(sheets),
            this.extraChannelCache
        );

        if (this.extraChannelCache != null)
        {
            for (Pair<BaseType, KeyframeChannel<?>> pair : this.extraChannelCache.data)
            {
                pair.b.fromData(pair.a);
                pair.b.preNotify(IValueListener.FLAG_UNMERGEABLE);
            }
        }

        for (Pair<BaseType, UIKeyframeSheet> pair : this.cache.data)
        {
            pair.b.channel.fromData(pair.a);
            pair.b.selection.clear();
            List<Integer> beforeSel = selection.get(pair.b) == null
                ? List.of()
                : selection.get(pair.b).a;

            pair.b.selection.addAll(beforeSel);
            pair.b.channel.preNotify(IValueListener.FLAG_UNMERGEABLE);
        }

        for (Pair<BaseType, UIKeyframeSheet> pair : cache.data)
        {
            pair.b.channel.fromData(pair.a);
            pair.b.selection.clear();
            List<Integer> afterSel = selection.get(pair.b) == null
                ? List.of()
                : selection.get(pair.b).b;

            pair.b.selection.addAll(afterSel);
            pair.b.channel.postNotify(IValueListener.FLAG_UNMERGEABLE);
        }

        for (Pair<BaseType, KeyframeChannel<?>> pair : afterExtras.data)
        {
            pair.b.fromData(pair.a);
            pair.b.postNotify(IValueListener.FLAG_UNMERGEABLE);
        }

        this.cache = null;
        this.extraChannelCache = null;
    }

    /* Copy-pasting */

    /**
     * Parses keyframe data from the given map structure into a map of keyframes corresponding to their keys.
     *
     * @param data the map data containing keyframe information. Each key in the map represents
     *             a collection of keyframe data, where the associated value contains type and keyframe details.
     *             If null, the method returns an empty map.
     * @return a map where each key corresponds to a collection of parsed {@link PastedKeyframes}.
     *         If no keyframe data is provided or the input is null, an empty map is returned.
     */
    public static Map<String, PastedKeyframes> parseKeyframes(MapType data)
    {
        if (data == null)
        {
            return Collections.emptyMap();
        }

        Map<String, PastedKeyframes> temp = new HashMap<>();

        for (String key : data.keys())
        {
            MapType map = data.getMap(key);
            ListType list = map.getList("keyframes");
            IKeyframeFactory serializer = KeyframeFactories.FACTORIES.get(map.getString("type"));

            for (int i = 0, c = list.size(); i < c; i++)
            {
                PastedKeyframes pastedKeyframes = temp.computeIfAbsent(key, k -> new PastedKeyframes(serializer));
                Keyframe keyframe = new Keyframe("", serializer);

                keyframe.fromData(list.getMap(i));
                pastedKeyframes.keyframes.add(keyframe);
            }
        }

        return temp;
    }

    private MapType serializeKeyframes()
    {
        MapType keyframes = new MapType();

        for (UIKeyframeSheet property : this.currentGraph.getSheets())
        {
            List<Keyframe> selected = property.selection.getSelected();

            if (selected.isEmpty())
            {
                continue;
            }

            MapType data = new MapType();
            ListType list = new ListType();

            data.putString("type", CollectionUtils.getKey(KeyframeFactories.FACTORIES, property.channel.getFactory()));
            data.put("keyframes", list);

            for (Keyframe keyframe : selected)
            {
                list.add(keyframe.toData());
            }

            if (!list.isEmpty())
            {
                keyframes.put(property.id, data);
            }
        }

        return keyframes;
    }

    /**
     * Paste copied keyframes. One undo step: BEFORE (incl. dest sheet +
     * companion extras while source selection is still live) → silent inserts
     * + paste listeners → AFTER submit.
     */
    protected void pasteKeyframes(Map<String, PastedKeyframes> keyframes, float offset, int mouseY)
    {
        List<UIKeyframeSheet> sheets = this.currentGraph.getSheets();
        List<UIKeyframeSheet> destSheets = new ArrayList<>();

        if (keyframes.size() == 1)
        {
            UIKeyframeSheet current = this.currentGraph.getSheet(mouseY);

            if (current == null && !sheets.isEmpty())
            {
                current = sheets.get(0);
            }

            if (current != null)
            {
                destSheets.add(current);
            }
        }
        else
        {
            for (Map.Entry<String, PastedKeyframes> entry : keyframes.entrySet())
            {
                for (UIKeyframeSheet property : sheets)
                {
                    if (property.id.equals(entry.getKey()))
                    {
                        destSheets.add(property);
                    }
                }
            }
        }

        /* Snapshot while source selection still marks the column for expander. */
        this.cacheKeyframes();

        for (UIKeyframeSheet dest : destSheets)
        {
            this.ensureCachedSheet(dest);
        }

        this.currentGraph.clearSelection();

        if (keyframes.size() == 1)
        {
            if (!destSheets.isEmpty())
            {
                this.pasteKeyframesTo(
                    destSheets.get(0),
                    keyframes.get(keyframes.keySet().iterator().next()),
                    offset
                );
            }
        }
        else
        {
            float min = Float.MAX_VALUE;

            for (Map.Entry<String, PastedKeyframes> entry : keyframes.entrySet())
            {
                if (entry.getValue().keyframes.isEmpty())
                {
                    continue;
                }

                entry.getValue().keyframes.sort((a, b) -> Float.compare(a.getTick(), b.getTick()));

                min = Math.min(min, entry.getValue().keyframes.get(0).getTick());
            }

            for (Map.Entry<String, PastedKeyframes> entry : keyframes.entrySet())
            {
                if (entry.getValue().keyframes.isEmpty())
                {
                    continue;
                }

                float entryMin = entry.getValue().keyframes.get(0).getTick();

                for (UIKeyframeSheet property : sheets)
                {
                    if (!property.id.equals(entry.getKey()))
                    {
                        continue;
                    }

                    float d = min == Float.MAX_VALUE ? 0F : entryMin - min;

                    this.pasteKeyframesTo(property, entry.getValue(), offset + d);
                }
            }
        }

        this.currentGraph.pickSelected();
        this.submitKeyframes();
    }

    private void pasteKeyframesTo(UIKeyframeSheet sheet, PastedKeyframes pastedKeyframes, float offset)
    {
        if (sheet.channel.getFactory() != pastedKeyframes.factory)
        {
            return;
        }

        float firstX = pastedKeyframes.keyframes.get(0).getTick();
        List<Keyframe> toSelect = new ArrayList<>();

        for (Keyframe keyframe : pastedKeyframes.keyframes)
        {
            float sourceTick = keyframe.getTick();
            float destTick = sourceTick - firstX + offset;

            keyframe.setTick(destTick);

            int index = sheet.channel.insert(keyframe.getTick(), keyframe.getValue(), false);
            Keyframe inserted = sheet.channel.get(index);

            inserted.copy(keyframe);
            toSelect.add(inserted);

            if (this.pasteTickListener != null)
            {
                this.pasteTickListener.onPasted(sheet, sourceTick, destTick);
            }
        }

        for (Keyframe select : toSelect)
        {
            sheet.selection.add(sheet.channel.getKeyframes().indexOf(select));
        }
    }

    /**
     * Force a sheet into the open BEFORE cache so paste/insert/undo covers
     * tracks that were not in the source selection.
     */
    public void ensureCachedSheet(UIKeyframeSheet sheet)
    {
        if (this.cache == null || sheet == null || sheet.channel == null)
        {
            return;
        }

        for (Pair<BaseType, UIKeyframeSheet> pair : this.cache.data)
        {
            if (pair.b == sheet)
            {
                return;
            }
        }

        this.cache.data.add(new Pair<>(sheet.channel.toData(), sheet));
    }

    /**
     * Expand an open BEFORE cache to the full modifier column around
     * {@code focus} (sibling dope sheets + companion channels) even when
     * nothing is selected yet — required for ctrl+click create undo.
     */
    public void expandCacheAroundSheet(UIKeyframeSheet focus)
    {
        if (this.cache == null || focus == null || this.cacheSheetExpander == null)
        {
            return;
        }

        List<UIKeyframeSheet> all = this.currentGraph.getSheets();
        List<UIKeyframeSheet> extraSheets = new ArrayList<>();

        this.cacheSheetExpander.contributeFocusedSheet(focus, all, extraSheets);

        for (UIKeyframeSheet sheet : extraSheets)
        {
            this.ensureCachedSheet(sheet);
        }

        this.ensureCachedChannels(this.cacheSheetExpander.extraChannelsFocused(focus, all));
    }

    public void ensureCachedChannels(Collection<KeyframeChannel<?>> channels)
    {
        if (channels == null || channels.isEmpty())
        {
            return;
        }

        if (this.extraChannelCache == null)
        {
            this.extraChannelCache = ChannelCache.capture(channels);

            return;
        }

        Set<KeyframeChannel<?>> existing = new HashSet<>();

        for (Pair<BaseType, KeyframeChannel<?>> pair : this.extraChannelCache.data)
        {
            if (pair.b != null)
            {
                existing.add(pair.b);
            }
        }

        for (KeyframeChannel<?> channel : channels)
        {
            if (channel == null || existing.contains(channel))
            {
                continue;
            }

            this.extraChannelCache.data.add(new Pair<>(channel.toData(), channel));
            existing.add(channel);
        }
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

    /**
     * Hook after scale/spread/round/stack (and future bulk tick ops) so hosts
     * can repair domain invariants without duplicating per-op listeners.
     */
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

    private void notifyAfterBulkTickMutation()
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

    /**
     * Notify listeners after a graph/dope insert (ctrl+click). Source and dest
     * ticks are the same insert tick.
     */
    public void notifyKeyframeInserted(UIKeyframeSheet sheet, float tick)
    {
        if (this.keyframeInsertedListener != null && sheet != null)
        {
            this.keyframeInsertedListener.onPasted(sheet, tick, tick);
        }
    }

    /**
     * Notify listeners before selected keys move by a delta (companion relocate).
     */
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

    /**
     * Notify listeners before a dope key is deleted (companion cleanup).
     */
    public void notifyKeyframeRemoved(UIKeyframeSheet sheet, float tick)
    {
        if (this.keyframeRemovedListener != null && sheet != null)
        {
            this.keyframeRemovedListener.onPasted(sheet, tick, tick);
        }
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

    /**
     * Expands undo cache to non-selected sheets/channels that must share history
     * with the current selection (modifier column bind). Must not alter selection.
     */
    public interface CacheSheetExpander
    {
        public void contributeSheets(List<UIKeyframeSheet> allSheets, List<UIKeyframeSheet> into);

        public default List<KeyframeChannel<?>> extraChannels(List<UIKeyframeSheet> allSheets)
        {
            return List.of();
        }

        /**
         * Like {@link #contributeSheets} but keyed off a focus sheet that may
         * have no selection yet (ctrl+click create on an empty track).
         */
        public default void contributeFocusedSheet(
            UIKeyframeSheet focus,
            List<UIKeyframeSheet> allSheets,
            List<UIKeyframeSheet> into
        )
        {
        }

        public default List<KeyframeChannel<?>> extraChannelsFocused(
            UIKeyframeSheet focus,
            List<UIKeyframeSheet> allSheets
        )
        {
            return List.of();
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
        return this.selecting;
    }

    public boolean isNavigating()
    {
        return this.navigating;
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

    /**
     * Sheets that return {@code true} get a pulsing row wash while pick mode is live.
     */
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

    public boolean shouldHighlightTrackPick(UIKeyframeSheet sheet)
    {
        return this.trackPickHighlight != null && sheet != null && this.trackPickHighlight.test(sheet);
    }

    /**
     * @return {@code true} if an active handler consumed the sheet pick
     */
    public boolean tryTrackPick(UIKeyframeSheet sheet)
    {
        return this.trackPickHandler != null && sheet != null && this.trackPickHandler.test(sheet);
    }

    public void pickKeyframe(Keyframe keyframe)
    {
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
        this.currentGraph.resetView();
    }

    public void resetViewX()
    {
        int c = 0;
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;

        /* Find minimum and maximum */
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

        if (c <= 1)
        {
            min = 0;
            max = this.getDuration();
        }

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
        Area area = new Area();

        area.setPoints(this.originalX, this.originalY, context.mouseX, context.mouseY, 3);

        if (this.hasTimelineChrome())
        {
            this.contentArea.clamp(area);
        }

        return area;
    }

    /* User input */

    @Override
    public void resize()
    {
        /* Save horizontal view range, and restore it after resize */
        double minValue = this.xAxis.getMinValue();
        double maxValue = this.xAxis.getMaxValue();

        int labelWidth = this.getLabelWidth();
        boolean showLabelResizer = this.currentGraph == this.dopeSheet;
        this.labelResizer.setVisible(showLabelResizer);
        if (showLabelResizer)
        {
            this.labelResizer.relative(this).x(labelWidth - 3).y(0.35F).w(6).h(0.3F);
        }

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

        this.currentGraph.resize();

        if (!Operation.equals(minValue, maxValue))
        {
            this.xAxis.view(minValue, maxValue);
        }
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (!this.contentArea.isInside(context))
        {
            return super.subMouseClicked(context);
        }

        if (this.currentGraph.mouseClicked(context))
        {
            return true;
        }

        if (this.scaling)
        {
            this.finishScaling(false);

            return true;
        }

        if (this.stacking)
        {
            this.stackKeyframes(context.mouseButton == 1);

            return true;
        }

        if (this.graphArea.isInside(context))
        {
            this.lastX = this.originalX = context.mouseX;
            this.lastY = this.originalY = context.mouseY;

            /* Interaction mode: RMB cancels (2.2 UIInteractionModeOverlay). */
            if (context.mouseButton == 1 && this.isTrackPickActive())
            {
                if (this.trackPickCancel != null)
                {
                    this.trackPickCancel.run();
                }

                return true;
            }

            /* Interaction mode: consume track click before select/insert. */
            if (context.mouseButton == 0
                && this.tryTrackPick(this.currentGraph.getSheet(context.mouseY)))
            {
                return true;
            }

            if (Window.isCtrlPressed() && context.mouseButton == 0)
            {
                this.removeOrCreateKeyframe(context);
            }
            else if (Window.isAltPressed() && context.mouseButton == 0)
            {
                this.duplicateOrSelectColumn(context);
            }
            else if (context.mouseButton == 0)
            {
                this.pickOrStartSelectingKeyframes(context);
            }
            else if (context.mouseButton == 2)
            {
                this.navigating = true;
            }

            return context.mouseButton != 1;
        }

        return super.subMouseClicked(context);
    }

    private void removeOrCreateKeyframe(UIContext context)
    {
        Pair<Keyframe, KeyframeType> keyframe = this.currentGraph.findKeyframe(context.mouseX, context.mouseY);

        if (keyframe != null)
        {
            this.currentGraph.removeKeyframe(keyframe.a);
        }
        else
        {
            this.currentGraph.addKeyframe(context.mouseX, context.mouseY);
        }
    }

    private void duplicateOrSelectColumn(UIContext context)
    {
        if (this.currentGraph.getSelected() != null && !Window.isShiftPressed())
        {
            /* Duplicate */
            int tick = (int) Math.round(this.fromGraphX(context.mouseX));

            this.pasteKeyframes(this.parseKeyframes(this.serializeKeyframes()), tick, context.mouseY);

            return;
        }

        /* Select a column */
        this.currentGraph.selectByX(context.mouseX);
    }

    private void pickOrStartSelectingKeyframes(UIContext context)
    {
        /* Picking keyframe or initiating selection */
        Pair<Keyframe, KeyframeType> pair = this.currentGraph.findKeyframe(context.mouseX, context.mouseY);
        Keyframe found = pair == null ? null : pair.a;
        boolean shift = Window.isShiftPressed();

        if (shift && found == null)
        {
            this.selecting = true;
        }

        if (found != null)
        {
            UIKeyframeSheet sheet = this.currentGraph.getSheet(found);

            if (!shift && !sheet.selection.has(found))
            {
                this.currentGraph.clearSelection();
            }

            sheet.selection.add(found);

            found = this.currentGraph.getSelected();

            this.pickKeyframe(found);
        }
        else if (!this.selecting)
        {
            this.currentGraph.clearSelection();
            this.pickKeyframe(null);
        }

        if (!this.selecting)
        {
            this.dragging = 0;
            this.draggingData = pair;

            if (pair != null && pair.b != KeyframeType.REGULAR)
            {
                found = pair.a;
            }

            this.cacheKeyframes();

            if (found != null)
            {
                this.originalT = found.getTick();
                this.originalV = found.getFactory().copy(found.getValue());
            }
        }
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        if (this.trackHeaderChrome != null && this.trackHeaderChrome.isDragging())
        {
            this.trackHeaderChrome.onEndDrag();
        }

        this.currentGraph.mouseReleased(context);

        if (this.selecting)
        {
            this.currentGraph.selectInArea(this.getGrabbingArea(context));
        }

        if (this.dragging > 0)
        {
            this.submitKeyframes();
            this.currentGraph.pickSelected();
        }

        this.navigating = false;
        this.selecting = false;
        this.dragging = -1;

        return super.subMouseReleased(context);
    }

    @Override
    protected boolean subMouseScrolled(UIContext context)
    {
        if (this.area.isInside(context) && this.stacking)
        {
            this.stackOffset = (float) Math.max(0.05F, this.stackOffset + Math.copySign(Window.isShiftPressed() ? 0.05F : 1, context.mouseWheel));

            return true;
        }

        if (this.area.isInside(context) && !this.navigating && !this.scaling)
        {
            this.currentGraph.mouseScrolled(context);

            return true;
        }

        return super.subMouseScrolled(context);
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (this.isTrackPickActive() && context.isPressed(GLFW.GLFW_KEY_ESCAPE))
        {
            if (this.trackPickCancel != null)
            {
                this.trackPickCancel.run();
            }

            return true;
        }

        if (this.currentGraph != this.dopeSheet && context.isPressed(GLFW.GLFW_KEY_ESCAPE) && !this.single)
        {
            this.editSheet(null);

            return true;
        }

        if ((this.scaling || this.stacking) && context.isPressed(GLFW.GLFW_KEY_ESCAPE))
        {
            if (this.scaling)
            {
                this.finishScaling(true);
            }

            if (this.stacking)
            {
                this.stackKeyframes(true);
            }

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

        this.handleMouse(context);

        context.batcher.clip(this.area, context);

        context.batcher.clip(this.contentArea, context);
        this.renderBackground(context);
        this.currentGraph.render(context);

        if (this.selecting)
        {
            context.batcher.normalizedBox(this.originalX, this.originalY, context.mouseX, context.mouseY, Colors.setA(Colors.ACTIVE, 0.25F));
        }

        this.currentGraph.postRender(context);
        context.batcher.unclip(context);

        if (this.hasTimelineChrome())
        {
            TimelineChrome.render(context, this.area, this.graphArea, this.xAxis, this.xAxis.getMult());
        }

        this.renderForeground(context);
        context.batcher.unclip(context);

        /* Draw label resizer on top so it is not covered by the semi-transparent background */
        if (this.labelResizer.isVisible() && (this.labelResizer.area.isInside(context) || this.labelResizer.isDragging()))
        {
            Area a = this.labelResizer.area;
            Scroll.bar(context.batcher, a.x, a.y, a.ex(), a.ey(), Colors.A100);
        }
    }

    /**
     * Handle any related mouse logic during rendering
     */
    protected void handleMouse(UIContext context)
    {
        this.currentGraph.handleMouse(context, this.lastX, this.lastY);

        int mouseX = context.mouseX;
        int mouseY = context.mouseY;
        boolean mouseHasMoved = Math.abs(mouseX - this.originalX) > 2 || Math.abs(mouseY - this.originalY) > 2;

        if (this.scaling)
        {
            float tick = (float) this.fromGraphX(context.mouseX);
            float originalTick = (float) this.fromGraphX(this.originalX);
            float ratio = (tick - this.scalingAnchor) / (originalTick - this.scalingAnchor);

            for (Map.Entry<Keyframe, Float> entry : this.scaleTicks.entrySet())
            {
                Keyframe keyframe = entry.getKey();
                float oldTick = entry.getValue();
                float newTick = this.scalingAnchor + (oldTick - this.scalingAnchor) * ratio;

                if (Window.isCtrlPressed())
                {
                    newTick = Math.round(newTick);
                }

                /* Silent: BEFORE was cached at scale start; submit on commit. */
                keyframe.setTick(newTick, false);
            }
        }
        else if (this.dragging == 0 && mouseHasMoved)
        {
            this.dragging = 1;
        }
        else if (this.dragging == 1)
        {
            if (this.currentGraph.getSelected() != null)
            {
                this.currentGraph.dragKeyframes(context, this.draggingData, this.originalX, this.originalY, this.originalT, this.originalV);
            }
            else
            {
                this.moveNoKeyframes(context);
            }
        }

        this.lastX = mouseX;
        this.lastY = mouseY;
    }

    protected void moveNoKeyframes(UIContext context)
    {}

    /**
     * Render background, specifically backdrop and borders if the duration is present
     */
    protected void renderBackground(UIContext context)
    {
        this.area.render(context.batcher, Colors.A50);

        int duration = this.getDuration();

        if (duration > 0)
        {
            int leftBorder = this.toGraphX(0);
            int rightBorder = this.toGraphX(duration);

            if (leftBorder > this.graphArea.x) context.batcher.box(this.graphArea.x, this.graphArea.y, Math.min(this.graphArea.ex(), leftBorder), this.graphArea.y + this.graphArea.h, Colors.A50);
            if (rightBorder < this.graphArea.ex()) context.batcher.box(Math.max(this.graphArea.x, rightBorder), this.graphArea.y, this.graphArea.ex() , this.graphArea.y + this.graphArea.h, Colors.A50);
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

            this.editSheet(id.isEmpty() ? null : this.dopeSheet.getSheet(id));
        }

        this.xAxis.view(state.extra.getDouble("x_min"), state.extra.getDouble("x_max"));
        this.currentGraph.restoreState(state.extra);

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
    }

    public void copyViewport(UIKeyframes lastEditor)
    {
        this.trackLayout.copyState(lastEditor.trackLayout);
        this.getDopeSheet().setTrackHeight(lastEditor.getDopeSheet().getTrackHeight());
        this.getXAxis().copy(lastEditor.getXAxis());
        this.getDopeSheet().getYAxis().copy(lastEditor.getDopeSheet().getYAxis());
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

    private static class SheetCache
    {
        public List<Pair<BaseType, UIKeyframeSheet>> data = new ArrayList<>();

        public SheetCache(Collection<UIKeyframeSheet> sheets)
        {
            this(sheets, null);
        }

        public SheetCache(Collection<UIKeyframeSheet> sheets, CacheSheetExpander expander)
        {
            this.capture(sheets, expander, null);
        }

        public static SheetCache captureAfter(
            Collection<UIKeyframeSheet> sheets,
            CacheSheetExpander expander,
            SheetCache before
        )
        {
            SheetCache cache = new SheetCache();
            cache.capture(sheets, expander, before);

            return cache;
        }

        private SheetCache()
        {
        }

        private void capture(
            Collection<UIKeyframeSheet> sheets,
            CacheSheetExpander expander,
            SheetCache before
        )
        {
            List<UIKeyframeSheet> all = sheets instanceof List
                ? (List<UIKeyframeSheet>) sheets
                : new ArrayList<>(sheets);
            Set<UIKeyframeSheet> included = new LinkedHashSet<>();

            for (UIKeyframeSheet sheet : all)
            {
                if (sheet.selection.hasAny())
                {
                    included.add(sheet);
                }
            }

            if (expander != null)
            {
                List<UIKeyframeSheet> extra = new ArrayList<>();

                expander.contributeSheets(all, extra);
                included.addAll(extra);
            }

            if (before != null)
            {
                for (Pair<BaseType, UIKeyframeSheet> pair : before.data)
                {
                    if (pair.b != null)
                    {
                        included.add(pair.b);
                    }
                }
            }

            for (UIKeyframeSheet sheet : included)
            {
                if (sheet == null || sheet.channel == null)
                {
                    continue;
                }

                this.data.add(new Pair<>(sheet.channel.toData(), sheet));
            }
        }
    }

    private static class ChannelCache
    {
        public final List<Pair<BaseType, KeyframeChannel<?>>> data = new ArrayList<>();

        public static ChannelCache capture(Collection<KeyframeChannel<?>> channels)
        {
            return captureAfter(channels, null);
        }

        /**
         * Like sheets' {@link SheetCache#captureAfter}: always re-snapshot every
         * channel from the BEFORE extras set so merge undo cannot drop dest-only
         * companion channels.
         */
        public static ChannelCache captureAfter(
            Collection<KeyframeChannel<?>> channels,
            ChannelCache before
        )
        {
            ChannelCache cache = new ChannelCache();
            Set<KeyframeChannel<?>> included = new LinkedHashSet<>();

            if (channels != null)
            {
                for (KeyframeChannel<?> channel : channels)
                {
                    if (channel != null)
                    {
                        included.add(channel);
                    }
                }
            }

            if (before != null)
            {
                for (Pair<BaseType, KeyframeChannel<?>> pair : before.data)
                {
                    if (pair.b != null)
                    {
                        included.add(pair.b);
                    }
                }
            }

            for (KeyframeChannel<?> channel : included)
            {
                cache.data.add(new Pair<>(channel.toData(), channel));
            }

            return cache;
        }
    }
}
