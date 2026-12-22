package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.film.capture.EntityTypeFilter;
import mchorse.bbs_mod.film.capture.MobCaptureSetup;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.tooltips.ITooltip;
import mchorse.bbs_mod.ui.framework.tooltips.styles.TooltipStyle;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;

/** The summary of the conditions of the capture, shown while the mouse is over their tab: a bold title and a gray line for each one. */
final class CaptureConditionsTooltip implements ITooltip
{
    private static final int MAX_WIDTH = 240;
    private static final int LINE_GAP = 4;
    private static final int OFFSET = 6;
    private static final int PADDING = 3;

    private final MobCaptureSetup setup;

    CaptureConditionsTooltip(MobCaptureSetup setup)
    {
        this.setup = setup;
    }

    @Override
    public IKey getLabel()
    {
        return UIKeys.FILM_MOB_CAPTURE_SECTION_CONDITIONS;
    }

    @Override
    public void renderTooltip(UIContext context)
    {
        FontRenderer font = context.batcher.getFont();
        TooltipStyle style = TooltipStyle.get();
        String title = "\u00A7l" + this.getLabel().get();
        List<String> lines = new ArrayList<>();
        int width = font.getWidth(title);

        for (IKey condition : this.conditions())
        {
            for (String line : font.wrap(condition.get(), MAX_WIDTH))
            {
                lines.add(line);
                width = Math.max(width, font.getWidth(line));
            }
        }

        Area tab = context.tooltip.area;
        int step = font.getHeight() + LINE_GAP;
        int height = step * (lines.size() + 1) - LINE_GAP;
        int x = MathUtils.clamp(tab.x, PADDING, context.menu.width - width - PADDING);
        int y = tab.ey() + OFFSET;

        /* With no room below the tab it goes above it */
        if (y + height + PADDING > context.menu.height)
        {
            y = Math.max(PADDING, tab.y - OFFSET - height);
        }

        Area.SHARED.set(x - PADDING, y - PADDING, width + PADDING * 2, height + PADDING * 2);
        style.renderBackground(context, Area.SHARED);
        context.batcher.text(title, x, y, style.getTextColor());

        for (String line : lines)
        {
            y += step;
            context.batcher.text(line, x, y, style == TooltipStyle.LIGHT ? Colors.DARK_GRAY : Colors.LIGHTER_GRAY);
        }
    }

    private List<IKey> conditions()
    {
        IKey origin = this.setup.usePlayerOrigin ? UIKeys.FILM_MOB_CAPTURE_ORIGIN_PLAYER : UIKeys.FILM_MOB_CAPTURE_ORIGIN_COORDS;

        List<IKey> conditions = new ArrayList<>(List.of(
            UIKeys.FILM_MOB_CAPTURE_SUMMARY_RADIUS.format(String.valueOf((int) this.setup.areaSize)),
            UIKeys.FILM_MOB_CAPTURE_SUMMARY_HEIGHT.format(yesNo(this.setup.includeHeight)),
            UIKeys.FILM_MOB_CAPTURE_SUMMARY_ORIGIN.format(origin.get()),
            UIKeys.FILM_MOB_CAPTURE_SUMMARY_COORDS.format(block(this.setup.originX), block(this.setup.originY), block(this.setup.originZ)),
            UIKeys.FILM_MOB_CAPTURE_SUMMARY_NEW_ENTITIES.format(yesNo(this.setup.recordNewEntities)),
            UIKeys.FILM_MOB_CAPTURE_SUMMARY_PLAYERS.format(yesNo(this.setup.capturePlayers)),
            UIKeys.FILM_MOB_CAPTURE_SUMMARY_NAMETAGS.format(yesNo(this.setup.playerNametags)),
            UIKeys.FILM_MOB_CAPTURE_SUMMARY_MODELS.format(yesNo(this.setup.playerModelForms)),
            UIKeys.FILM_MOB_CAPTURE_SUMMARY_SOUNDS.format(yesNo(this.setup.recordSounds))
        ));

        if (this.setup.recordNewEntities)
        {
            IKey mode = this.setup.newEntityMode == EntityTypeFilter.Mode.INCLUDE ? UIKeys.FILM_MOB_CAPTURE_NEW_TYPES_INCLUDE : UIKeys.FILM_MOB_CAPTURE_NEW_TYPES_EXCLUDE;

            conditions.add(UIKeys.FILM_MOB_CAPTURE_SUMMARY_NEW_TYPES.format(mode.get(), String.valueOf(this.setup.newEntityList().size())));

            if (this.setup.maxNewEntities > 0)
            {
                conditions.add(UIKeys.FILM_MOB_CAPTURE_SUMMARY_NEW_LIMIT.format(String.valueOf(this.setup.maxNewEntities)));
            }
        }

        return conditions;
    }

    /** The block a coordinate is in, as the game shows it. */
    private static String block(double coordinate)
    {
        return String.valueOf((int) Math.floor(coordinate));
    }

    private static String yesNo(boolean value)
    {
        return (value ? UIKeys.FILM_MOB_CAPTURE_VALUE_YES : UIKeys.FILM_MOB_CAPTURE_VALUE_NO).get();
    }
}
