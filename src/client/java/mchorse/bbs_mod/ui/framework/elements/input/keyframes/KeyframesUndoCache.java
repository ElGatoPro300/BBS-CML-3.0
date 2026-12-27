package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Captures and commits BEFORE/AFTER undo snapshots of keyframe sheets and companion channels
 * for {@link UIKeyframes}.
 */
final class KeyframesUndoCache
{
    private final UIKeyframes keyframes;
    private SheetCache cache;
    private ChannelCache extraChannelCache;

    KeyframesUndoCache(UIKeyframes keyframes)
    {
        this.keyframes = keyframes;
    }

    void cacheKeyframes(UIKeyframes.CacheSheetExpander expander)
    {
        List<UIKeyframeSheet> sheets = this.keyframes.getGraph().getSheets();

        this.cache = new SheetCache(sheets, expander);
        this.extraChannelCache = ChannelCache.capture(
            expander == null ? List.of() : expander.extraChannels(sheets)
        );
    }

    void submitKeyframes(UIKeyframes.CacheSheetExpander expander, Runnable preSubmitKeyframes)
    {
        if (this.cache == null)
        {
            return;
        }

        if (preSubmitKeyframes != null)
        {
            preSubmitKeyframes.run();
        }

        Map<UIKeyframeSheet, List<Integer>> selection = new HashMap<>();
        List<UIKeyframeSheet> sheets = this.keyframes.getGraph().getSheets();

        for (UIKeyframeSheet sheet : sheets)
        {
            sheet.sort();
            selection.put(sheet, new ArrayList<>(sheet.selection.getIndices()));
        }

        SheetCache afterSheets = SheetCache.captureAfter(sheets, expander, this.cache);
        ChannelCache afterExtras = ChannelCache.captureAfter(
            expander == null ? List.of() : expander.extraChannels(sheets),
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
            pair.b.selection.addAll(this.cache.selections.getOrDefault(pair.b, List.of()));
            pair.b.channel.preNotify(IValueListener.FLAG_UNMERGEABLE);
        }

        for (Pair<BaseType, UIKeyframeSheet> pair : afterSheets.data)
        {
            pair.b.channel.fromData(pair.a);
            pair.b.selection.clear();
            pair.b.selection.addAll(selection.getOrDefault(pair.b, List.of()));
            pair.b.channel.postNotify(IValueListener.FLAG_UNMERGEABLE);
        }

        for (Pair<BaseType, KeyframeChannel<?>> pair : afterExtras.data)
        {
            pair.b.fromData(pair.a);
            pair.b.postNotify(IValueListener.FLAG_UNMERGEABLE);
        }

        this.discard();
    }

    void discard()
    {
        this.cache = null;
        this.extraChannelCache = null;
    }

    void ensureCachedSheet(UIKeyframeSheet sheet)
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

        this.cache.add(sheet);
    }

    void expandCacheAroundSheet(UIKeyframeSheet focus, UIKeyframes.CacheSheetExpander expander)
    {
        if (this.cache == null || focus == null || expander == null)
        {
            return;
        }

        List<UIKeyframeSheet> all = this.keyframes.getGraph().getSheets();
        List<UIKeyframeSheet> extraSheets = new ArrayList<>();

        expander.contributeFocusedSheet(focus, all, extraSheets);

        for (UIKeyframeSheet sheet : extraSheets)
        {
            this.ensureCachedSheet(sheet);
        }

        this.ensureCachedChannels(expander.extraChannelsFocused(focus, all));
    }

    void ensureCachedChannels(Collection<KeyframeChannel<?>> channels)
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

    private static final class SheetCache
    {
        public final List<Pair<BaseType, UIKeyframeSheet>> data = new ArrayList<>();
        /** The selection is of the keyframes of the data: an edit can add or split some, and the same places are other keyframes then. */
        public final Map<UIKeyframeSheet, List<Integer>> selections = new HashMap<>();

        public SheetCache(Collection<UIKeyframeSheet> sheets, UIKeyframes.CacheSheetExpander expander)
        {
            this.capture(sheets, expander, null);
        }

        public static SheetCache captureAfter(
            Collection<UIKeyframeSheet> sheets,
            UIKeyframes.CacheSheetExpander expander,
            SheetCache before
        )
        {
            SheetCache cache = new SheetCache();

            cache.capture(sheets, expander, before);

            return cache;
        }

        private SheetCache()
        {}

        public void add(UIKeyframeSheet sheet)
        {
            this.data.add(new Pair<>(sheet.channel.toData(), sheet));
            this.selections.put(sheet, new ArrayList<>(sheet.selection.getIndices()));
        }

        private void capture(
            Collection<UIKeyframeSheet> sheets,
            UIKeyframes.CacheSheetExpander expander,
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

                this.add(sheet);
            }
        }
    }

    private static final class ChannelCache
    {
        public final List<Pair<BaseType, KeyframeChannel<?>>> data = new ArrayList<>();

        public static ChannelCache capture(Collection<KeyframeChannel<?>> channels)
        {
            return captureAfter(channels, null);
        }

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
