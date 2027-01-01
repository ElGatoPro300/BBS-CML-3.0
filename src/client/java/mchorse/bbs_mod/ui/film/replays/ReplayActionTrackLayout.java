package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.platform.Swings;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeTrackLayout;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Presentation-only families, colors and action parameter relationships. */
public final class ReplayActionTrackLayout
{
    private record Track(String id, int color, String parent)
    {
        private Track(String id, int color)
        {
            this(id, color, "");
        }
    }

    private record Family(String id, int color, List<Track> tracks)
    {}

    private static final Set<String> NEWER = Set.of("player_swing_duration", "action_swing_none", "action_swing_whack", "action_swing_stab", "action_spear_charge");
    private static final List<Family> FAMILIES = List.of(
        new Family("movement", 0x55cc77, List.of(
            new Track("sneaking", 0x71b85a), new Track("sprinting", 0x34e889),
            new Track("grounded", 0xa4ce67), new Track("fall", 0x7a9b45))),
        new Family("water_flight", 0x4fbbef, List.of(
            new Track("action_swimming", 0x379be6), new Track("player_lean", 0x6bbce8, "action_swimming"),
            new Track("action_crawling", 0x648fd0), new Track("action_touching_water", 0x48d5e3),
            new Track("action_elytra", 0x82b7ff), new Track("player_flight_ticks", 0xa5caff, "action_elytra"),
            new Track("action_creative_flying", 0x60e2c4), new Track("action_riptide", 0x3cb8bf))),
        new Family("combat", 0xeb6265, List.of(
            new Track("action_attack", 0xf15b62), new Track("player_swing", 0xff8b91, "action_attack"),
            new Track("player_swing_duration", 0xffb0a0, "action_attack"),
            new Track("action_swing_none", 0xb59b9d, "action_attack"), new Track("action_swing_whack", 0xe88670, "action_attack"),
            new Track("action_swing_stab", 0xf5a15c, "action_attack"),
            new Track("action_block", 0xcc7479), new Track("action_bow", 0xe28d52),
            new Track("action_crossbow", 0xc56345), new Track("action_crossbow_hold", 0xe6ad83, "action_crossbow"),
            new Track("action_spear", 0xd04f83), new Track("action_spear_charge", 0xb97551))),
        new Family("items", 0xe9a34e, List.of(
            new Track("action_eat", 0xf0ad43), new Track("action_drink", 0xe7c170),
            new Track("action_spyglass", 0xcd994d), new Track("action_toot_horn", 0xd88340),
            new Track("action_brush", 0xf2ce93), new Track("action_bundle", 0xbda06b), new Track("player_use_ticks", 0xbca76b))),
        new Family("states", 0xb58be5, List.of(
            new Track("action_riding", 0x9b8be0), new Track("bbs:ridden", 0xb29cf0),
            new Track("bbs:mount", 0x8976d6), new Track("action_sleeping", 0x8795ef),
            new Track("player_sleep_yaw", 0xacb6ff, "action_sleeping"), new Track("damage", 0xd787d5),
            new Track("bbs:invulnerable", 0xe5a2e3), new Track("action_dying", 0x9d64b5),
            new Track("player_death_ticks", 0xc195d3, "action_dying"))),
        new Family("hands", 0xe5d357, List.of(
            new Track("action_left_handed", 0xd3c14f), new Track("action_using_offhand", 0xf0dc70),
            new Track("action_swinging_offhand", 0xbca84b)))
    );

    public static final class ActionGroup extends UIKeyframeGroup
    {
        public final String id;

        private ActionGroup(Family family, boolean collapsed)
        {
            super(L10n.lang("bbs.ui.film.replays.action_group." + family.id()));
            this.id = family.id();
            this.color = family.color();
            this.collapsed = collapsed;
        }
    }

    private ReplayActionTrackLayout()
    {}

    /** Whether the track is of something this version of the game has, or the film already brings it from a newer one. */
    public static boolean isOffered(String id, KeyframeChannel<?> channel)
    {
        return Swings.EXIST || !NEWER.contains(id) || !channel.isEmpty();
    }

    public static int getColor(String id)
    {
        for (Family family : FAMILIES)
        {
            for (Track track : family.tracks())
            {
                if (track.id().equals(id))
                {
                    return track.color();
                }
            }
        }

        return 0xb58be5;
    }

    public static List<UIKeyframeElement> arrange(List<UIKeyframeSheet> sheets,
        Map<UIKeyframeSheet, List<UIKeyframeSheet>> tabs, Map<UIKeyframeSheet, TreeGuides.Meta> metas,
        Map<String, Boolean> collapsed)
    {
        Map<String, UIKeyframeSheet> remaining = new HashMap<>();

        for (UIKeyframeSheet sheet : sheets)
        {
            remaining.put(sheet.id, sheet);
        }

        List<UIKeyframeElement> elements = new ArrayList<>();

        for (Family family : FAMILIES)
        {
            ActionGroup group = new ActionGroup(family, collapsed.getOrDefault(family.id(), false));

            for (Track track : family.tracks())
            {
                if (BBSModClient.getTrackPresentations().get(track.id()) != null)
                {
                    continue;
                }

                UIKeyframeSheet sheet = remaining.remove(track.id());

                if (sheet == null)
                {
                    continue;
                }

                group.add(sheet);
                UIKeyframeSheet parent = sheets.stream().filter(candidate -> candidate.id.equals(track.parent())).findFirst().orElse(null);

                if (parent != null)
                {
                    tabs.computeIfAbsent(parent, key -> new ArrayList<>()).add(sheet);
                    metas.put(sheet, new TreeGuides.Meta(1, 0, true));
                }
            }

            if (!group.children.isEmpty())
            {
                elements.add(group);
            }
        }

        List<UIKeyframeSheet> extraSheets = new ArrayList<>();

        for (UIKeyframeSheet sheet : sheets)
        {
            if (remaining.containsKey(sheet.id))
            {
                extraSheets.add(sheet);
            }
        }

        elements.addAll(UIKeyframeTrackLayout.arrange(extraSheets, collapsed));

        return elements;
    }
}
