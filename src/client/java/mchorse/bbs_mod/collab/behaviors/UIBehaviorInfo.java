package mchorse.bbs_mod.collab.behaviors;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.collab.locks.UIPlayerFaceRenderer;
import mchorse.bbs_mod.forms.categories.FormCategory;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockPanel;
import mchorse.bbs_mod.ui.morphing.UIMorphingPanel;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.core.BlockPos;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Right-hand inspector pane displaying metadata, asset target jump links, items/clips,
 * and edit timeline for the currently selected {@link BehaviorEntry}.
 */
public class UIBehaviorInfo extends UIElement
{
    private static final SimpleDateFormat FULL_TIME_FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
    private static final int LINE_HEIGHT = 13;

    private final UIDashboard dashboard;
    private final Scroll scroll;
    private final Area targetHitbox = new Area();
    private BehaviorEntry entry;
    private Runnable onJump;

    public UIBehaviorInfo(UIDashboard dashboard)
    {
        this(dashboard, null);
    }

    public UIBehaviorInfo(UIDashboard dashboard, Runnable onJump)
    {
        super();

        this.dashboard = dashboard;
        this.onJump = onJump;
        this.scroll = new Scroll(this.area, 1, ScrollDirection.VERTICAL);
    }

    public void setEntry(BehaviorEntry entry)
    {
        if (this.entry != entry)
        {
            this.entry = entry;
            this.scroll.setScroll(0);
        }
    }

    @Override
    public void resize()
    {
        super.resize();

        this.scroll.clamp();
    }

    @Override
    protected boolean subMouseScrolled(UIContext context)
    {
        if (this.area.isInside(context))
        {
            return this.scroll.mouseScroll(context);
        }

        return super.subMouseScrolled(context);
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (this.scroll.mouseClicked(context))
        {
            return true;
        }

        if (context.mouseButton == 0 && this.entry != null && this.targetHitbox.w > 0 && this.targetHitbox.isInside(context))
        {
            if (this.jumpToTarget(this.entry))
            {
                if (this.onJump != null)
                {
                    this.onJump.run();
                }

                return true;
            }
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        this.scroll.mouseReleased(context);

        return super.subMouseReleased(context);
    }

    @Override
    public void render(UIContext context)
    {
        this.targetHitbox.set(0, 0, 0, 0);

        if (this.entry == null)
        {
            FontRenderer font = context.batcher.getFont();
            String empty = UIKeys.COLLAB_BEHAVIORS_DETAILS_EMPTY.get();
            int textW = font.getWidth(empty);

            context.batcher.textShadow(empty, this.area.x + (this.area.w - textW) / 2, this.area.y + this.area.h / 2 - font.getHeight() / 2, Colors.LIGHTEST_GRAY);
            super.render(context);

            return;
        }

        this.scroll.drag(context);
        context.batcher.clip(this.area, context);

        int x = this.area.x + 10;
        int w = Math.max(40, this.area.w - 20);
        int startY = this.area.y + 10 - (int) this.scroll.getScroll();
        int y = this.renderDetails(context, x, startY, w);

        this.scroll.setSize((y + (int) this.scroll.getScroll()) - this.area.y + 10);
        this.scroll.clamp();

        context.batcher.unclip(context);
        this.scroll.renderScrollbar(context.batcher);

        super.render(context);
    }

    private int renderDetails(UIContext context, int x, int y, int width)
    {
        BehaviorEntry current = this.entry;
        int accent = UIBehaviorList.typeColor(current.type);

        context.batcher.box(x - 10, y - 4, x + width + 10, y + 16, Colors.setA(accent, 0.25F));
        context.batcher.icon(UIBehaviorList.typeIcon(current.type), x, y - 2);
        context.batcher.textShadow(typeLabel(current.type).get(), x + 20, y + 2, Colors.WHITE);
        y += 24;

        context.batcher.textShadow(UIBehaviorList.formatDescription(current), x, y, Colors.WHITE);
        y += LINE_HEIGHT + 4;

        String playerLabel = UIKeys.COLLAB_BEHAVIORS_DETAILS_PLAYER.get() + ": ";
        int playerLabelW = context.batcher.getFont().getWidth(playerLabel);

        context.batcher.textShadow(playerLabel, x, y, Colors.LIGHTEST_GRAY);
        UIPlayerFaceRenderer.draw(context.batcher, current.playerName, current.playerId, x + playerLabelW, y - 2, 12);
        context.batcher.textShadow(current.playerName == null ? "?" : current.playerName, x + playerLabelW + 16, y, Colors.WHITE);
        y += LINE_HEIGHT + 2;

        y = this.line(context, x, y, width, UIKeys.COLLAB_BEHAVIORS_DETAILS_TIME, formatFullTime(current.time), Colors.WHITE);

        if (current.target != null && !current.target.isEmpty())
        {
            y = this.renderTargetRow(context, x, y, width, current);
        }

        y = this.renderExtraDetails(context, current, x, y, width);
        y = this.renderListSection(context, current, x, y, width);
        y = this.renderTimeline(context, current, x, y, width);

        return y;
    }

    private int renderTargetRow(UIContext context, int x, int y, int width, BehaviorEntry current)
    {
        FontRenderer font = context.batcher.getFont();
        String keyText = UIKeys.COLLAB_BEHAVIORS_DETAILS_TARGET.get() + ": ";
        int keyW = font.getWidth(keyText);
        boolean jumpable = this.canJumpToTarget(current);
        String targetText = font.limitToWidth(current.target, Math.max(30, width - keyW));

        context.batcher.textShadow(keyText, x, y, Colors.LIGHTEST_GRAY);

        int valueX = x + keyW;
        int valueW = font.getWidth(targetText);

        if (jumpable)
        {
            this.targetHitbox.set(valueX - 2, y - 2, valueW + 4, LINE_HEIGHT);

            boolean hover = this.targetHitbox.isInside(context);
            int color = hover ? 0xFF81D4FA : 0xFF4FC3F7;

            context.batcher.textShadow(targetText, valueX, y, color);
            context.batcher.box(valueX, y + font.getHeight() + 1, valueX + valueW, y + font.getHeight() + 2, color);
        }
        else
        {
            context.batcher.textShadow(targetText, valueX, y, Colors.WHITE);
        }

        return y + LINE_HEIGHT + 2;
    }

    private int renderExtraDetails(UIContext context, BehaviorEntry current, int x, int y, int width)
    {
        String size = current.extra.get("size");

        if (size != null && !size.isEmpty())
        {
            y = this.line(context, x, y, width, UIKeys.COLLAB_BEHAVIORS_DETAILS_SIZE, size, Colors.WHITE);
        }

        String status = current.extra.get("status");

        if (status != null && !status.isEmpty())
        {
            String statusText = statusLabel(status).get();
            int color = "approved".equals(status) ? 0xFF66BB6A : ("denied".equals(status) ? 0xFFEF5350 : 0xFFFFCA28);

            y = this.line(context, x, y, width, UIKeys.COLLAB_BEHAVIORS_DETAILS_STATUS, statusText, color);
        }

        String approver = current.extra.get("by");

        if (approver != null && !approver.isEmpty())
        {
            y = this.line(context, x, y, width, UIKeys.COLLAB_BEHAVIORS_DETAILS_APPROVER, approver, Colors.WHITE);
        }

        if ("client".equals(current.extra.get("source")))
        {
            y = this.line(context, x, y, width, UIKeys.COLLAB_BEHAVIORS_DETAILS_SOURCE, UIKeys.COLLAB_BEHAVIORS_DETAILS_SOURCE_CLIENT.get(), 0xFFFFCA28);
        }

        return y;
    }

    private int renderListSection(UIContext context, BehaviorEntry current, int x, int y, int width)
    {
        if (current.items.isEmpty())
        {
            return y;
        }

        y += 4;
        IKey headerKey = current.subType == BehaviorType.SUB_EDIT_FILM
            ? UIKeys.COLLAB_BEHAVIORS_DETAILS_CLIPS
            : UIKeys.COLLAB_BEHAVIORS_DETAILS_ITEMS;

        context.batcher.textShadow(headerKey.format(current.items.size()).get(), x, y, Colors.LIGHTEST_GRAY);
        y += LINE_HEIGHT;

        FontRenderer font = context.batcher.getFont();

        for (String item : current.items)
        {
            context.batcher.textShadow(font.limitToWidth("- " + item, Math.max(30, width - 8)), x + 8, y, Colors.WHITE);
            y += LINE_HEIGHT;
        }

        return y;
    }

    private int renderTimeline(UIContext context, BehaviorEntry current, int x, int y, int width)
    {
        String timeline = current.extra.get("timeline");

        if (timeline == null || timeline.isEmpty())
        {
            return y;
        }

        String[] parts = timeline.split(",");
        int limit = Math.min(parts.length, 40);

        y += 4;
        context.batcher.textShadow(UIKeys.COLLAB_BEHAVIORS_DETAILS_TIMELINE.format(parts.length).get(), x, y, Colors.LIGHTEST_GRAY);
        y += LINE_HEIGHT;

        FontRenderer font = context.batcher.getFont();

        for (int i = 0; i < limit; i++)
        {
            String raw = parts[i].trim();

            if (raw.isEmpty())
            {
                continue;
            }

            try
            {
                long ts = Long.parseLong(raw);
                String formatted = formatFullTime(ts);

                context.batcher.textShadow(font.limitToWidth("- " + formatted, Math.max(30, width - 8)), x + 8, y, Colors.WHITE);
                y += LINE_HEIGHT;
            }
            catch (NumberFormatException ignored)
            {}
        }

        return y;
    }

    private int line(UIContext context, int x, int y, int width, IKey key, String value, int valueColor)
    {
        FontRenderer font = context.batcher.getFont();
        String prefix = key.get() + ": ";
        int prefixW = font.getWidth(prefix);

        context.batcher.textShadow(prefix, x, y, Colors.LIGHTEST_GRAY);
        context.batcher.textShadow(font.limitToWidth(value, Math.max(30, width - prefixW)), x + prefixW, y, valueColor);

        return y + LINE_HEIGHT + 2;
    }

    private boolean canJumpToTarget(BehaviorEntry current)
    {
        if (this.dashboard == null || current.type != BehaviorType.EDIT.id || current.target == null || current.target.isEmpty())
        {
            return false;
        }

        return current.subType == BehaviorType.SUB_EDIT_FILM
            || current.subType == BehaviorType.SUB_EDIT_MODEL
            || (current.subType == BehaviorType.SUB_EDIT_MODEL_BLOCK && parseBlockPos(current.extra.get("pos")) != null);
    }

    private boolean jumpToTarget(BehaviorEntry current)
    {
        if (!this.canJumpToTarget(current))
        {
            return false;
        }

        if (current.subType == BehaviorType.SUB_EDIT_FILM)
        {
            UIFilmPanel filmPanel = this.dashboard.getPanel(UIFilmPanel.class);

            if (filmPanel != null)
            {
                this.dashboard.setPanel(filmPanel);
                filmPanel.pickData(current.target);

                return true;
            }
        }
        else if (current.subType == BehaviorType.SUB_EDIT_MODEL)
        {
            UIMorphingPanel morphPanel = this.dashboard.getPanel(UIMorphingPanel.class);
            Form match = findModelForm(current.target);

            if (morphPanel != null)
            {
                this.dashboard.setPanel(morphPanel);

                if (match != null)
                {
                    morphPanel.palette.setSelected(match);
                }

                return true;
            }
        }
        else if (current.subType == BehaviorType.SUB_EDIT_MODEL_BLOCK)
        {
            BlockPos targetPos = parseBlockPos(current.extra.get("pos"));
            UIModelBlockPanel modelBlockPanel = this.dashboard.getPanel(UIModelBlockPanel.class);

            if (targetPos != null && modelBlockPanel != null)
            {
                for (ModelBlockEntity entity : BBSRendering.capturedModelBlocks)
                {
                    if (targetPos.equals(entity.getBlockPos()))
                    {
                        this.dashboard.setPanel(modelBlockPanel);
                        modelBlockPanel.fill(entity, true);

                        return true;
                    }
                }
            }
        }

        return false;
    }

    private static Form findModelForm(String modelId)
    {
        for (FormCategory category : BBSModClient.getFormCategories().getAllCategories())
        {
            for (Form form : category.getForms())
            {
                if (form instanceof ModelForm modelForm && modelId.equals(modelForm.model.get()))
                {
                    return form;
                }
            }
        }

        return null;
    }

    private static BlockPos parseBlockPos(String raw)
    {
        if (raw == null || raw.isEmpty())
        {
            return null;
        }

        String[] parts = raw.trim().split("\\s+");

        if (parts.length != 3)
        {
            return null;
        }

        try
        {
            return new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        }
        catch (NumberFormatException ignored)
        {
            return null;
        }
    }

    private static synchronized String formatFullTime(long time)
    {
        return FULL_TIME_FORMAT.format(new Date(time));
    }

    private static IKey typeLabel(int type)
    {
        if (type == BehaviorType.EDIT.id)
        {
            return UIKeys.COLLAB_BEHAVIORS_TYPE_EDIT;
        }

        if (type == BehaviorType.DOWNLOAD.id)
        {
            return UIKeys.COLLAB_BEHAVIORS_TYPE_DOWNLOAD;
        }

        if (type == BehaviorType.UPLOAD.id)
        {
            return UIKeys.COLLAB_BEHAVIORS_TYPE_UPLOAD;
        }

        return UIKeys.COLLAB_BEHAVIORS_TYPE_OTHER;
    }

    private static IKey statusLabel(String status)
    {
        if ("approved".equals(status))
        {
            return UIKeys.COLLAB_BEHAVIORS_STATUS_APPROVED;
        }

        if ("denied".equals(status))
        {
            return UIKeys.COLLAB_BEHAVIORS_STATUS_DENIED;
        }

        return UIKeys.COLLAB_BEHAVIORS_STATUS_PENDING;
    }
}
