package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.film.capture.CaptureConditions;
import mchorse.bbs_mod.film.capture.MobCaptureAreaScanner;
import mchorse.bbs_mod.film.capture.MobCaptureRecorder;
import mchorse.bbs_mod.film.capture.MobCaptureSetup;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.minecraft.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The Entities tab of the mob capture overlay: the types found in the area, each with its entities to pick. */
final class MobCaptureEntitiesTab
{
    private MobCaptureEntitiesTab()
    {}

    /** Fills the pane with a row for each type (and for each entity of the types that are opened). */
    static void fill(UIScrollView pane, Map<String, MobCaptureAreaScanner.TypeBucket> buckets, MobCaptureSetup setup, CaptureConditions area, Set<String> opened, Runnable changed)
    {
        pane.removeAll();
        pane.add(new UIText(UIKeys.FILM_MOB_CAPTURE_DESCRIPTION));

        if (buckets.isEmpty())
        {
            pane.add(UI.label(UIKeys.FILM_MOB_CAPTURE_EMPTY));

            return;
        }

        for (MobCaptureAreaScanner.TypeBucket bucket : buckets.values())
        {
            pane.add(typeRow(bucket, setup, opened, changed));

            if (opened.contains(bucket.typeId))
            {
                for (int i = 0; i < bucket.entities.size(); i++)
                {
                    pane.add(entityRow(bucket.entities.get(i), i, setup, area, changed));
                }
            }
        }
    }

    /** How many entities are picked and in how many types. */
    static int[] counts(Map<String, MobCaptureAreaScanner.TypeBucket> buckets, MobCaptureSetup setup)
    {
        int entities = 0;
        int types = 0;

        for (MobCaptureAreaScanner.TypeBucket bucket : buckets.values())
        {
            int picked = 0;

            for (Entity entity : bucket.entities)
            {
                picked += setup.selectedEntityIds.contains(entity.getId()) ? 1 : 0;
            }

            entities += picked;
            types += picked > 0 ? 1 : 0;
        }

        return new int[] {entities, types};
    }

    private static UIElement typeRow(MobCaptureAreaScanner.TypeBucket bucket, MobCaptureSetup setup, Set<String> opened, Runnable changed)
    {
        UIElement row = new UIElement();
        boolean all = allPicked(bucket.entities, setup);
        UIToggle toggle = new UIToggle(IKey.constant(bucket.label + " (" + bucket.entities.size() + ")"), all, (b) ->
        {
            for (Entity entity : bucket.entities)
            {
                if (b.getValue())
                {
                    setup.selectedEntityIds.add(entity.getId());
                }
                else
                {
                    setup.selectedEntityIds.remove(entity.getId());
                }
            }

            changed.run();
        });
        UIIcon expand = new UIIcon(opened.contains(bucket.typeId) ? Icons.ARROW_DOWN : Icons.ARROW_RIGHT, (b) ->
        {
            if (!opened.remove(bucket.typeId))
            {
                opened.add(bucket.typeId);
            }

            changed.run();
        });

        UIToggle vanilla = vanillaToggle(bucket.entities, setup, changed);

        row.h(20);
        toggle.relative(row).w(1F, -48).h(20);
        vanilla.relative(row).x(1F, -44).w(20).h(20);
        expand.relative(row).x(1F, -20).w(20).h(20);
        row.add(toggle, vanilla, expand);

        return row;
    }

    private static UIElement entityRow(Entity entity, int index, MobCaptureSetup setup, CaptureConditions area, Runnable changed)
    {
        String distance = UIKeys.FILM_MOB_CAPTURE_DISTANCE.format(String.valueOf(area.distanceBlocks(entity.getX(), entity.getY(), entity.getZ()))).get();
        String name = entity.hasCustomName() ? entity.getCustomName().getString() : "#" + (index + 1);
        UIToggle toggle = new UIToggle(
            IKey.constant(name + " (" + (int) entity.getX() + ", " + (int) entity.getY() + ", " + (int) entity.getZ() + ") · " + distance),
            setup.selectedEntityIds.contains(entity.getId()),
            (b) ->
            {
                if (b.getValue())
                {
                    setup.selectedEntityIds.add(entity.getId());
                }
                else
                {
                    setup.selectedEntityIds.remove(entity.getId());
                }

                changed.run();
            }
        );
        UIElement row = new UIElement();

        UIToggle vanilla = vanillaToggle(List.of(entity), setup, changed);

        row.h(20);
        toggle.relative(row).x(16).w(1F, -40).h(20);
        vanilla.relative(row).x(1F, -44).w(20).h(20);
        row.add(toggle, vanilla);

        return row;
    }

    /**
     * The mark of the vanilla mob playback for the entities of a row: on when every picked one that
     * can have it has it, and only for entities that are picked.
     */
    private static UIToggle vanillaToggle(List<Entity> entities, MobCaptureSetup setup, Runnable changed)
    {
        List<Entity> eligible = new ArrayList<>();

        for (Entity entity : entities)
        {
            if (setup.selectedEntityIds.contains(entity.getId()) && MobCaptureRecorder.allowsVanillaPlayback(entity, setup.playerModelForms))
            {
                eligible.add(entity);
            }
        }

        boolean all = !eligible.isEmpty();

        for (Entity entity : eligible)
        {
            all &= setup.vanillaPlaybackEntityIds.contains(entity.getId());
        }

        UIToggle toggle = new UIToggle(IKey.EMPTY, all, (b) ->
        {
            for (Entity entity : eligible)
            {
                if (b.getValue())
                {
                    setup.vanillaPlaybackEntityIds.add(entity.getId());
                }
                else
                {
                    setup.vanillaPlaybackEntityIds.remove(entity.getId());
                }
            }

            changed.run();
        });

        toggle.tooltip(UIKeys.FILM_REPLAY_VANILLA_MOB_PLAYBACK_TOOLTIP);
        toggle.setEnabled(!eligible.isEmpty());

        return toggle;
    }

    private static boolean allPicked(List<Entity> entities, MobCaptureSetup setup)
    {
        for (Entity entity : entities)
        {
            if (!setup.selectedEntityIds.contains(entity.getId()))
            {
                return false;
            }
        }

        return !entities.isEmpty();
    }
}
