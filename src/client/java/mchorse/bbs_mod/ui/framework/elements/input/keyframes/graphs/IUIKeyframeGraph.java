package mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.interps.Interpolation;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBridge;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;

import java.util.ArrayList;
import java.util.List;

public interface IUIKeyframeGraph
{
    public static final int TOP_MARGIN = 25;

    public void resetView();

    public UIKeyframeSheet getLastSheet();

    public List<UIKeyframeSheet> getSheets();

    /* Selection */

    public default void clearSelection()
    {
        for (UIKeyframeSheet sheet : this.getSheets())
        {
            sheet.selection.clear();
        }

        this.pickKeyframe(null);
    }

    public default void selectAll()
    {
        for (UIKeyframeSheet sheet : this.getSheets())
        {
            sheet.selection.all();
        }

        this.pickSelected();
    }

    public default void selectAfter(float tick, int direction)
    {
        for (UIKeyframeSheet sheet : this.getSheets())
        {
            sheet.selection.after(tick, direction);
        }

        this.pickSelected();
    }

    public void selectByX(int mouseX);

    public void selectInArea(Area area);

    /** Whether the keyframe is on the graph: one of a single number leaves out the keyframes without a key of it. */
    public default boolean isShown(Keyframe keyframe)
    {
        return true;
    }

    /** What is copied of the keyframe: only what the graph shows of it. */
    public default Keyframe toCopy(Keyframe keyframe)
    {
        return keyframe;
    }

    /** Before the selected keyframes change their ticks, inside the cache of the change. */
    public default void beginMove()
    {}

    /** After the selected keyframes changed their ticks, before the change is submitted. */
    public default void finishMove()
    {}

    public default Keyframe getSelected()
    {
        for (UIKeyframeSheet sheet : this.getSheets())
        {
            Keyframe first = sheet.selection.getFirst();

            if (first != null)
            {
                return first;
            }
        }

        return null;
    }

    /* Keyframe management */

    public default UIKeyframeSheet getSheet(Keyframe keyframe)
    {
        if (keyframe == null)
        {
            return null;
        }

        KeyframeChannel channel = (KeyframeChannel) keyframe.getParent();

        for (UIKeyframeSheet sheet : this.getSheets())
        {
            if (sheet.channel == channel)
            {
                return sheet;
            }
        }

        return null;
    }

    public default UIKeyframeSheet getSheet(String id)
    {
        for (UIKeyframeSheet sheet : this.getSheets())
        {
            if (sheet.id.equals(id))
            {
                return sheet;
            }
        }

        return null;
    }

    public UIKeyframeSheet getSheet(int mouseY);

    public boolean addKeyframe(int mouseX, int mouseY);

    public default Keyframe addKeyframe(UIKeyframeSheet sheet, float tick, Object value)
    {
        if (sheet == null)
        {
            return null;
        }

        UIKeyframes view = this.getKeyframesView();
        boolean batch = view != null;

        if (batch)
        {
            view.cacheKeyframes();
            view.ensureCachedSheet(sheet);
            view.expandCacheAroundSheet(sheet);
        }

        KeyframeSegment segment = sheet.channel.find(tick);
        Keyframe extra = value == null ? PerLimbService.findExtraSource(sheet.channel, tick) : null;
        BaseValueBasic property = sheet.property;

        if (value == null)
        {
            if (sheet.insertValue != null)
            {
                value = sheet.channel.getFactory().copy(sheet.insertValue);
            }
            else if (segment != null)
            {
                value = segment.createInterpolated();
            }
            else if (property != null)
            {
                value = sheet.channel.getFactory().copy(property.get());
            }
            else
            {
                value = sheet.channel.getFactory().createEmpty();
            }
        }

        if ((value == null || (value instanceof Link link && TextureTweenBridge.isRuntimeLink(link)))
            && sheet.channel.getFactory() == KeyframeFactories.LINK
            && TextureTweenMode.isTextureChannel(sheet.channel.getId())
            && property != null)
        {
            Form ownerForm = FormUtils.getForm(property);

            if (ownerForm instanceof ModelForm modelForm)
            {
                Link formTexture = modelForm.texture.getOriginalValue();

                if (formTexture != null && !TextureTweenBridge.isRuntimeLink(formTexture))
                {
                    value = sheet.channel.getFactory().copy(formTexture);
                }
                else
                {
                    ModelInstance modelInstance = ModelFormRenderer.getModel(modelForm);

                    if (modelInstance != null && modelInstance.texture != null && !TextureTweenBridge.isRuntimeLink(modelInstance.texture))
                    {
                        value = sheet.channel.getFactory().copy(modelInstance.texture);
                    }
                }
            }
        }

        boolean hadKeyframe = false;

        for (Object obj : sheet.channel.getKeyframes())
        {
            if (obj instanceof Keyframe existing && existing.getTick() == tick)
            {
                hadKeyframe = true;

                break;
            }
        }

        int index = sheet.channel.insert(tick, value, !batch);
        Keyframe keyframe = sheet.channel.get(index);

        if (!hadKeyframe && keyframe != null && !sheet.channel.holdsChoices() && BBSSettings.shouldApplyDefaultKeyframeInterpolation())
        {
            keyframe.getInterpolation().setInterp(BBSSettings.getDefaultKeyframeInterpolation(sheet.channel));
        }

        if (extra != null)
        {
            keyframe.copyOverExtra(extra);
        }

        /* Notify before pickKeyframe so hosts can pin companions before the
         * side panel fill() reads mid-fade scope weights. Column seed/repair
         * runs here (silent) inside the open cache/submit window. */
        this.afterKeyframeInserted(sheet, keyframe);
        this.clearSelection();
        this.pickKeyframe(keyframe);
        sheet.selection.add(index);

        if (batch)
        {
            view.submitKeyframes();

            /* The submit loads the channel again, so the keyframe made above is gone from it: the one that stays is the same index of the loaded channel. The editor held the old one,
             * and what it edited (an anchor, the shape keys) never reached the track until the keyframe was picked again */
            Keyframe loaded = sheet.channel.get(index);

            if (loaded != null)
            {
                keyframe = loaded;

                this.pickKeyframe(keyframe);
            }
        }

        return keyframe;
    }

    /**
     * Hook after a key is inserted but <em>before</em> {@link #pickKeyframe}
     * (ctrl+click / graph create). Default no-op; dope sheet notifies the
     * parent {@code UIKeyframes}.
     */
    public default void afterKeyframeInserted(UIKeyframeSheet sheet, Keyframe keyframe)
    {
    }

    /**
     * Ctrl+click remove of a single key. Must notify the same remove hook as
     * {@link #removeSelected} so hosts (e.g. modifier column sync) can drop
     * children / companions at that tick.
     */
    public default void removeKeyframe(Keyframe keyframe)
    {
        UIKeyframeSheet sheet = this.getSheet(keyframe);

        if (sheet == null || keyframe == null)
        {
            return;
        }

        List<UIKeyframeSheet> removedSheets = new ArrayList<>();
        List<Keyframe> removed = new ArrayList<>();

        removedSheets.add(sheet);
        removed.add(keyframe);

        sheet.remove(keyframe);
        this.clearSelection();
        this.pickKeyframe(null);
        this.notifySelectedTickRemoves(removedSheets, removed);
    }

    public default void removeSelected()
    {
        List<UIKeyframeSheet> sheets = this.getSheets();
        List<Keyframe> removed = new ArrayList<>();
        List<UIKeyframeSheet> removedSheets = new ArrayList<>();

        for (UIKeyframeSheet sheet : sheets)
        {
            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                removedSheets.add(sheet);
                removed.add(keyframe);
            }
        }

        for (UIKeyframeSheet sheet : sheets)
        {
            sheet.selection.removeSelected();
        }

        this.pickKeyframe(null);
        this.notifySelectedTickRemoves(removedSheets, removed);
    }

    /**
     * Hook after {@link #removeSelected} / {@link #removeKeyframe}: hosts can
     * drop hidden companion channels when no dope key remains at that tick.
     * Default is a no-op.
     */
    public default void notifySelectedTickRemoves(List<UIKeyframeSheet> sheets, List<Keyframe> keyframes)
    {
    }

    public Pair<Keyframe, KeyframeType> findKeyframe(int mouseX, int mouseY);

    /** Moves the view (not the zoom) so the selected keyframe is in view, when it is not already */
    public default void revealSelection()
    {}

    /** Moves the view (not the zoom) so the keyframe of the sheet at the tick is in view, when it is not already */
    public default void revealAt(UIKeyframeSheet sheet, float tick)
    {}

    public default void pickSelected()
    {
        this.pickKeyframe(this.getSelected());
    }

    public default void onCallback(Keyframe keyframe)
    {}

    public void pickKeyframe(Keyframe keyframe);

    public void selectKeyframe(Keyframe keyframe);

    public default void setTick(float tick, boolean dirty)
    {
        Keyframe selected = this.getSelected();

        if (selected == null)
        {
            return;
        }

        this.moveSelectedBy(tick - selected.getTick(), dirty);
    }

    /**
     * Parent {@link UIKeyframes} for undo cache/submit. Default null (no batch).
     */
    public default UIKeyframes getKeyframesView()
    {
        return null;
    }

    /**
     * Move all selected keyframes on all sheets by the given tick delta.
     * {@code dirty == true} (alt-scroll nudge, etc.) wraps
     * cache → silent move → committed hooks (column coalesce) → submit.
     * {@code dirty == false} is live drag / trackpad (outer cache/submit).
     */
    public default void moveSelectedBy(float diff, boolean dirty)
    {
        if (Math.abs(diff) <= 1.0E-4F)
        {
            return;
        }

        UIKeyframes view = this.getKeyframesView();
        boolean batch = dirty && view != null;

        if (batch)
        {
            view.cacheKeyframes();
            this.beginMove();
        }

        this.notifySelectedTickMoves(diff);

        for (UIKeyframeSheet sheet : this.getSheets())
        {
            /* Silent: undo owned by cache/submit (batch or outer drag). */
            sheet.setTickBy(diff, false);
        }

        this.notifySelectedTickMovesCommitted(diff, dirty);

        if (batch)
        {
            this.finishMove();
            view.submitKeyframes();
        }
    }

    /**
     * Hook before {@link #moveSelectedBy}: hosts can relocate hidden companion
     * channels that share the selected keys' ticks. Default is a no-op.
     */
    public default void notifySelectedTickMoves(float diff)
    {
    }

    /**
     * Hook after selected keys have actually moved ({@code setTickBy} done).
     * {@code dirty} is false during live drag / trackpad scrub (defer merges
     * until submit); true for discrete nudges that commit immediately.
     */
    public default void notifySelectedTickMovesCommitted(float diff, boolean dirty)
    {
    }

    public default void setDuration(float duration)
    {
        for (UIKeyframeSheet sheet : this.getSheets())
        {
            sheet.setDuration(duration);
        }
    }

    public default void setInterpolation(Interpolation interpolation)
    {
        for (UIKeyframeSheet sheet : this.getSheets())
        {
            sheet.setInterpolation(interpolation);
        }
    }

    public default void setValue(Object value, boolean unmergeable)
    {
        Keyframe selected = this.getSelected();
        IKeyframeFactory factory = selected.getFactory();
        Object keyframe = factory.copy(selected.getValue());

        for (UIKeyframeSheet sheet : this.getSheets())
        {
            if (sheet.channel.getFactory() == factory)
            {
                sheet.setValue(value, keyframe, unmergeable);
            }
        }
    }

    public void resize();

    /* Input handling */

    public boolean mouseClicked(UIContext context);

    public void mouseReleased(UIContext context);

    public void mouseScrolled(UIContext context);

    public void handleMouse(UIContext context, int lastX, int lastY);

    public void dragKeyframes(UIContext context, Pair<Keyframe, KeyframeType> type, int originalX, int originalY, float originalT, Object originalV);

    /* Rendering */

    public void render(UIContext context);

    public void postRender(UIContext context);

    /* State recovery */

    public void saveState(MapType extra);

    public void restoreState(MapType extra);
}
