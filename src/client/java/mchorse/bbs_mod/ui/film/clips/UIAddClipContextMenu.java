package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.context.UITabbedContextMenu;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.factory.IFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Context menu for adding timeline clips, organized under icon tabs.
 */
public class UIAddClipContextMenu extends UITabbedContextMenu
{
    public UIAddClipContextMenu(IFactory<Clip, ClipFactoryData> factory, Consumer<Link> addCallback, Runnable onClose)
    {
        super(onClose);

        this.buildGroups(factory, addCallback);
        this.setupTabs();
    }

    private void buildGroups(IFactory<Clip, ClipFactoryData> factory, Consumer<Link> addCallback)
    {
        Map<IKey, List<Link>> buckets = new LinkedHashMap<>();
        Map<IKey, Icon> icons = new LinkedHashMap<>();
        IKey extrasLabel;
        Icon extrasIcon = Icons.MORE;

        boolean isAction = factory == BBSMod.getFactoryActionClips();

        if (isAction)
        {
            extrasLabel = UIKeys.ACTION_TIMELINE_CLIPS_TABS_OTHER;

            buckets.put(UIKeys.ACTION_TIMELINE_CLIPS_TABS_BLOCKS,
                List.of(Link.bbs("place_block"), Link.bbs("interact_block"), Link.bbs("break_block"), Link.bbs("close_container"),
                    Link.bbs("spawn_entity"), Link.bbs("interact_entity"), Link.bbs("sound")));
            icons.put(UIKeys.ACTION_TIMELINE_CLIPS_TABS_BLOCKS, Icons.BLOCK);

            buckets.put(UIKeys.ACTION_TIMELINE_CLIPS_TABS_ITEMS,
                List.of(Link.bbs("use_item"), Link.bbs("use_block_item"), Link.bbs("projectile"), Link.bbs("drop_item"), Link.bbs("pickup_item"), Link.bbs("inventory"), Link.bbs("world_item")));
            icons.put(UIKeys.ACTION_TIMELINE_CLIPS_TABS_ITEMS, Icons.POINTER);

            buckets.put(UIKeys.ACTION_TIMELINE_CLIPS_TABS_COMBAT,
                List.of(Link.bbs("attack"), Link.bbs("damage"), Link.bbs("mob_death"), Link.bbs("swipe")));
            icons.put(UIKeys.ACTION_TIMELINE_CLIPS_TABS_COMBAT, Icons.BULLET);

            buckets.put(UIKeys.ACTION_TIMELINE_CLIPS_TABS_OTHER,
                List.of(Link.bbs("chat"), Link.bbs("command")));
            icons.put(UIKeys.ACTION_TIMELINE_CLIPS_TABS_OTHER, Icons.MORE);
        }
        else
        {
            extrasLabel = UIKeys.CAMERA_TIMELINE_CLIPS_TABS_EXTRAS;

            buckets.put(UIKeys.CAMERA_TIMELINE_CLIPS_TABS_CAMERA,
                List.of(Link.bbs("idle"), Link.bbs("path"), Link.bbs("keyframe"), Link.bbs("dolly"), Link.bbs("dolly_zoom"), Link.bbs("pov")));
            icons.put(UIKeys.CAMERA_TIMELINE_CLIPS_TABS_CAMERA, Icons.CAMERA);

            buckets.put(UIKeys.CAMERA_TIMELINE_CLIPS_TABS_RESOURCE,
                List.of(Link.bbs("curve"), Link.bbs("audio"), Link.bbs("shake"), Link.bbs("translate"), Link.bbs("angle")));
            icons.put(UIKeys.CAMERA_TIMELINE_CLIPS_TABS_RESOURCE, Icons.FOLDER);

            buckets.put(UIKeys.CAMERA_TIMELINE_CLIPS_TABS_SCREEN,
                List.of(Link.bbs("effects"), Link.bbs("image"), Link.bbs("video"), Link.bbs("subtitle"), Link.bbs("boss_bar"), Link.bbs("hotbar")));
            icons.put(UIKeys.CAMERA_TIMELINE_CLIPS_TABS_SCREEN, Icons.CONSOLE);

            buckets.put(UIKeys.CAMERA_TIMELINE_CLIPS_TABS_ANCHOR,
                List.of(Link.bbs("look"), Link.bbs("orbit"), Link.bbs("tracker")));
            icons.put(UIKeys.CAMERA_TIMELINE_CLIPS_TABS_ANCHOR, Icons.ORBIT);

            buckets.put(UIKeys.CAMERA_TIMELINE_CLIPS_TABS_EXTRAS,
                List.of(Link.bbs("drag"), Link.bbs("math"), Link.bbs("remapper")));
            icons.put(UIKeys.CAMERA_TIMELINE_CLIPS_TABS_EXTRAS, Icons.MORE);
        }

        Map<IKey, Tab> tabMap = new LinkedHashMap<>();

        for (Map.Entry<IKey, List<Link>> entry : buckets.entrySet())
        {
            Tab tab = this.tab(entry.getKey(), icons.get(entry.getKey()));

            tabMap.put(entry.getKey(), tab);
        }

        List<Link> remaining = new ArrayList<>(factory.getKeys());

        for (Map.Entry<IKey, List<Link>> entry : buckets.entrySet())
        {
            Tab tab = tabMap.get(entry.getKey());

            for (Link type : entry.getValue())
            {
                if (factory.getKeys().contains(type))
                {
                    this.addAction(tab, factory, type, addCallback);
                    remaining.remove(type);
                }
            }
        }

        /* Place any leftover types into the extras group */
        if (!remaining.isEmpty())
        {
            Tab extrasTab = tabMap.get(extrasLabel);

            if (extrasTab == null)
            {
                extrasTab = this.tab(extrasLabel, extrasIcon);
            }

            for (Link type : remaining)
            {
                this.addAction(extrasTab, factory, type, addCallback);
            }
        }
    }

    private void addAction(Tab tab, IFactory<Clip, ClipFactoryData> factory, Link type, Consumer<Link> addCallback)
    {
        IKey typeKey = UIKeys.CAMERA_TIMELINE_CONTEXT_ADD_CLIP_TYPE.format(UIKeys.C_CLIP.get(type));
        ClipFactoryData data = factory.getData(type);
        Runnable runnable = () ->
        {
            if (addCallback != null)
            {
                addCallback.accept(type);
            }
        };

        tab.action(new ClipContextAction(data.icon, typeKey, runnable, data.color));
    }

    /**
     * Renders clip entries with a clean theme hover and a subtle left color bar
     * instead of stacking saturated full-row gradients.
     */
    private static class ClipContextAction extends ContextAction
    {
        private static final int INDICATOR_W = 2;

        private final int color;

        public ClipContextAction(Icon icon, IKey label, Runnable runnable, int color)
        {
            super(icon, label, runnable);

            this.color = color;
        }

        @Override
        protected void renderBackground(UIContext context, int x, int y, int w, int h, boolean hover, boolean selected)
        {
            super.renderBackground(context, x, y, w, h, hover, selected);

            int accent = Colors.setA(this.color, hover ? 1F : 0.85F);

            context.batcher.box(x, y, x + INDICATOR_W, y + h, accent);
        }
    }
}
