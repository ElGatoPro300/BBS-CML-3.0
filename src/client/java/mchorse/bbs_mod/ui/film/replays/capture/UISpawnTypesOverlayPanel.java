package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.actions.CapturableSpawns;
import mchorse.bbs_mod.film.capture.EntityTypeFilter;
import mchorse.bbs_mod.film.capture.MobCaptureSetup;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Which types of entities a take records when they appear: every one but the chosen ones, or only those, with a list for each mode; and
 * how many at most. A click on a type moves it from one list to the other.
 */
public final class UISpawnTypesOverlayPanel extends UIOverlayPanel
{
    private static final int PADDING = 6;
    private static final int GAP = 6;
    private static final int ROW = 20;
    private static final int HINT_TOP = PADDING + ROW + 4;
    private static final int TITLE_TOP = HINT_TOP + 24;
    private static final int LISTS_TOP = TITLE_TOP + 12;
    private static final int BUTTON_WIDTH = 90;
    private static final int LIMIT_WIDTH = 70;

    private final MobCaptureSetup setup;
    private final List<String> types;
    private final UICirculate mode;
    private final UIText hint = new UIText().color(Colors.LIGHTER_GRAY, true);
    private final UISearchList<String> available;
    private final UISearchList<String> chosen;

    public UISpawnTypesOverlayPanel(MobCaptureSetup setup)
    {
        super(UIKeys.FILM_MOB_CAPTURE_NEW_TYPES);

        this.resizable(320, 220);
        this.setup = setup;
        this.types = capturableTypes();

        this.mode = new UICirculate((b) ->
        {
            this.setup.newEntityMode = EntityTypeFilter.Mode.values()[b.getValue()];
            this.fill();
        });
        this.mode.addLabel(UIKeys.FILM_MOB_CAPTURE_NEW_TYPES_EXCLUDE);
        this.mode.addLabel(UIKeys.FILM_MOB_CAPTURE_NEW_TYPES_INCLUDE);
        this.mode.setValue(setup.newEntityMode.ordinal());
        this.mode.relative(this.content).xy(PADDING, PADDING).w(1F, -PADDING * 2).h(ROW);
        this.hint.relative(this.content).xy(PADDING, HINT_TOP).w(1F, -PADDING * 2).h(ROW);

        this.available = new UISearchList<>(new UIEntityTypeList(Icons.ADD, this::choose)).label(UIKeys.GENERAL_SEARCH);
        this.chosen = new UISearchList<>(new UIEntityTypeList(Icons.REMOVE, this::discard)).label(UIKeys.GENERAL_SEARCH);

        UILabel availableTitle = UI.label(UIKeys.FILM_MOB_CAPTURE_NEW_TYPES_AVAILABLE);
        UILabel chosenTitle = UI.label(UIKeys.FILM_MOB_CAPTURE_NEW_TYPES_CHOSEN);

        this.column(availableTitle, this.available, 0F, PADDING);
        this.column(chosenTitle, this.chosen, 0.5F, GAP / 2);

        UITrackpad limit = new UITrackpad((v) -> this.setup.maxNewEntities = v.intValue());
        UIButton clear = new UIButton(UIKeys.FILM_MOB_CAPTURE_NEW_TYPES_CLEAR, (b) -> this.clearChosen());
        UILabel limitTitle = UI.label(UIKeys.FILM_MOB_CAPTURE_NEW_LIMIT).labelAnchor(0F, 0.5F);

        limit.limit(0, MobCaptureSetup.MAX_NEW_ENTITIES, true).setValue(setup.maxNewEntities);
        limit.tooltip(UIKeys.FILM_MOB_CAPTURE_NEW_LIMIT_TOOLTIP);
        limitTitle.tooltip(UIKeys.FILM_MOB_CAPTURE_NEW_LIMIT_TOOLTIP);
        limit.relative(this.content).x(PADDING).y(1F, -PADDING - ROW).w(LIMIT_WIDTH).h(ROW);
        limitTitle.relative(this.content).x(PADDING + LIMIT_WIDTH + GAP).y(1F, -PADDING - ROW).w(1F, -LIMIT_WIDTH - BUTTON_WIDTH - (PADDING + GAP) * 2).h(ROW);
        clear.relative(this.content).x(1F, -PADDING - BUTTON_WIDTH).y(1F, -PADDING - ROW).w(BUTTON_WIDTH).h(ROW);

        this.content.add(this.mode, this.hint, availableTitle, chosenTitle, this.available, this.chosen, limit, limitTitle, clear);
        this.fill();
    }

    /** Half of the window with a title over a list. */
    private void column(UILabel title, UIElement list, float x, int offset)
    {
        int width = -PADDING - GAP / 2;

        title.relative(this.content).x(x, offset).y(TITLE_TOP).w(0.5F, width).h(12);
        list.relative(this.content).x(x, offset).y(LISTS_TOP).w(0.5F, width).h(1F, -LISTS_TOP - ROW - PADDING * 2);
    }

    private void choose(String type)
    {
        this.setup.newEntityList().add(type);
        this.fill();
    }

    private void discard(String type)
    {
        this.setup.newEntityList().remove(type);
        this.fill();
    }

    private void clearChosen()
    {
        this.setup.newEntityList().clear();
        this.fill();
    }

    /** Puts each type in its list; a chosen one that this game does not have, of a mod that is not loaded, stays with the chosen ones. */
    private void fill()
    {
        Set<String> picked = this.setup.newEntityList();
        List<String> left = new ArrayList<>(this.types);

        left.removeAll(picked);
        ((UIEntityTypeList) this.available.list).show(left, this.available.search.getText());
        ((UIEntityTypeList) this.chosen.list).show(new ArrayList<>(picked), this.chosen.search.getText());
        this.hint.text(this.describe(picked.isEmpty()));
    }

    private IKey describe(boolean empty)
    {
        if (this.setup.newEntityMode == EntityTypeFilter.Mode.INCLUDE)
        {
            return empty ? UIKeys.FILM_MOB_CAPTURE_NEW_TYPES_INCLUDE_EMPTY : UIKeys.FILM_MOB_CAPTURE_NEW_TYPES_INCLUDE_HINT;
        }

        return empty ? UIKeys.FILM_MOB_CAPTURE_NEW_TYPES_EXCLUDE_EMPTY : UIKeys.FILM_MOB_CAPTURE_NEW_TYPES_EXCLUDE_HINT;
    }

    private static List<String> capturableTypes()
    {
        List<String> types = new ArrayList<>();
        ClientLevel world = Minecraft.getInstance().level;

        if (world != null)
        {
            for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE)
            {
                if (CapturableSpawns.accepts(type, world))
                {
                    types.add(EntityType.getKey(type).toString());
                }
            }
        }

        return types;
    }
}
