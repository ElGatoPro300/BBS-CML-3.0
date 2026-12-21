package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.mixin.client.GameRendererAccessor;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.fog.FogRenderer;

import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

/**
 * Compact HUD card for the replay currently selected in the film editor while in-game.
 * Briefly expands to show which replay is active ("Using: ..."), then smoothly collapses
 * to show only the framed 3D model avatar.
 */
public final class ReplayHudRenderer
{
    private static final int AVATAR_SIZE = 28;
    private static final int PADDING = 4;
    private static final int GAP = 6;
    private static final int ACCENT_WIDTH = 2;
    private static final int MARGIN = 6;
    private static final float TITLE_SCALE = 0.82F;
    private static final float HEADER_SCALE = 0.65F;
    private static final int LINE_GAP = 2;

    private static final long EXPAND_MS = 280L;
    private static final long HOLD_MS = 2400L;
    private static final long COLLAPSE_MS = 380L;
    private static final long REOPEN_GAP_MS = 250L;

    private static final int TOP_LEFT = 0;
    private static final int TOP_RIGHT = 1;
    private static final int BOTTOM_LEFT = 2;
    private static final int BOTTOM_RIGHT = 3;

    private static final int BG_TOP = 0xD8151924;
    private static final int BG_BOTTOM = 0xE60B0E15;
    private static final int BORDER_COLOR = 0x3AFFFFFF;
    private static final int AVATAR_BG = 0x7006080E;
    private static final int AVATAR_BORDER = 0x26FFFFFF;
    private static final int HEADER_RGB = 0x00A6B2C6;
    private static final int RECORDING_ACCENT = 0xFFE84040;

    /** Only there to give the form preview a UI context to draw with. */
    private static final UIBaseMenu CONTEXT_MENU = new UIBaseMenu() {};

    private record PendingDraw(GuiGraphicsExtractor drawContext, int yOffset)
    {}

    private static PendingDraw pending;
    private static Replay lastReplay;
    private static String lastIdentity = "";
    private static long lastRenderMs;
    private static long animStartMs;

    private ReplayHudRenderer()
    {}

    /** Defers the replay HUD card past {@code GuiRenderer#render} so its 3D form preview never flushes the main HUD during extract. */
    public static void queue(GuiGraphicsExtractor drawContext, int yOffset)
    {
        pending = drawContext != null && getSelectedReplay() != null ? new PendingDraw(drawContext, yOffset) : null;
    }

    public static void clearPending()
    {
        pending = null;
    }

    public static void renderPending()
    {
        PendingDraw current = pending;
        pending = null;

        Minecraft client = Minecraft.getInstance();

        if (current == null || getSelectedReplay() == null || UIScreen.getCurrentMenu() != null || client.gui.screen() != null || client.gui.overlay() != null)
        {
            return;
        }

        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel film = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);

        if (film == null || film.getData() == null || film.replayEditor == null || film.replayEditor.getReplay() == null)
        {
            return;
        }

        int width = client.getWindow().getGuiScaledWidth();
        int height = client.getWindow().getGuiScaledHeight();

        try (RenderPassState state = new RenderPassState())
        {
            MatrixStackUtils.cacheMatrices();

            try
            {
                Framebuffer.bindMinecraft(client.gameRenderer.mainRenderTarget());
                BBSRendering.setProjectionMatrix(DepthConvention.ortho(new Matrix4f(), 0F, width, height, 0F, -1000F, 1000F), ProjectionType.ORTHOGRAPHIC);
                RenderSystem.setShaderFog(((GameRendererAccessor) client.gameRenderer).bbs$getFogRenderer().getBuffer(FogRenderer.FogMode.NONE));

                Batcher2D batcher = new Batcher2D(current.drawContext);

                render(current.drawContext, batcher, current.yOffset);
                batcher.flush();
            }
            finally
            {
                MatrixStackUtils.restoreMatrices();
            }
        }
    }

    public static void render(GuiGraphicsExtractor drawContext, Batcher2D batcher2D, int yOffset)
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel film = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);

        if (film == null || film.getData() == null || film.replayEditor == null)
        {
            return;
        }

        Replay replay = film.replayEditor.getReplay();

        if (replay == null)
        {
            return;
        }

        Form form = replay.form.get();
        String title = getLabel(replay, form);
        boolean wantsLabel = BBSSettings.replayHudDisplayName.get() && !title.isEmpty();
        boolean hasForm = form != null;

        if (!hasForm && !wantsLabel)
        {
            return;
        }

        long now = System.currentTimeMillis();
        int replayIndex = film.getData().replays.getList().indexOf(replay);
        String identity = replayIndex + "|" + title;

        /* Trigger entrance expansion when switching replays or returning from a menu */
        if (replay != lastReplay || !identity.equals(lastIdentity) || now - lastRenderMs > REOPEN_GAP_MS)
        {
            lastReplay = replay;
            lastIdentity = identity;
            animStartMs = now;
        }

        lastRenderMs = now;

        float expand = wantsLabel ? computeExpandProgress(now - animStartMs, hasForm) : 0F;
        boolean showText = wantsLabel && expand > 0.01F;

        String header = buildHeader(replayIndex);
        int fontH = batcher2D.getFont().getHeight();
        int titleW = wantsLabel ? (int) Math.ceil(batcher2D.getFont().getWidth(title) * TITLE_SCALE) : 0;
        int titleH = wantsLabel ? (int) Math.ceil(fontH * TITLE_SCALE) : 0;
        int headerW = wantsLabel ? (int) Math.ceil(batcher2D.getFont().getWidth(header) * HEADER_SCALE) : 0;
        int headerH = wantsLabel ? (int) Math.ceil(fontH * HEADER_SCALE) : 0;

        int fullTextW = Math.max(titleW, headerW) + 4;
        int textBlockH = wantsLabel ? headerH + LINE_GAP + titleH : 0;
        int contentH = Math.max(hasForm ? AVATAR_SIZE : 0, textBlockH);

        int expandedExtra = (hasForm && wantsLabel ? GAP : 0) + fullTextW;
        int animatedExtra = Math.round(expandedExtra * expand);

        int cardW = ACCENT_WIDTH + PADDING * 2 + (hasForm ? AVATAR_SIZE : 0) + animatedExtra;
        int cardH = contentH + PADDING * 2;

        if (!hasForm && animatedExtra <= 0)
        {
            return;
        }

        int position = BBSSettings.replayHudPosition.get();
        boolean rightSide = position == TOP_RIGHT || position == BOTTOM_RIGHT;
        int x = getX(position, cardW);
        int y = getY(position, yOffset, cardH);

        boolean recording = BBSModClient.getFilms().getRecorder() != null;
        int accent = recording ? RECORDING_ACCENT : BBSSettings.primaryColor(Colors.A100);

        /* Card shadow, background gradient, border and side accent bar */
        batcher2D.dropShadow(x, y, x + cardW, y + cardH, 6, 0x55000000, 0x00000000);
        batcher2D.gradientVBox(x, y, x + cardW, y + cardH, BG_TOP, BG_BOTTOM);
        batcher2D.outline(x, y, x + cardW, y + cardH, BORDER_COLOR);

        if (rightSide)
        {
            batcher2D.box(x + cardW - ACCENT_WIDTH, y, x + cardW, y + cardH, accent);
        }
        else
        {
            batcher2D.box(x, y, x + ACCENT_WIDTH, y + cardH, accent);
        }

        int cursorX = x + (rightSide ? PADDING : ACCENT_WIDTH + PADDING);

        if (hasForm)
        {
            int avatarY = y + (cardH - AVATAR_SIZE) / 2;

            batcher2D.box(cursorX, avatarY, cursorX + AVATAR_SIZE, avatarY + AVATAR_SIZE, AVATAR_BG);
            batcher2D.outline(cursorX, avatarY, cursorX + AVATAR_SIZE, avatarY + AVATAR_SIZE, AVATAR_BORDER);
            batcher2D.flush();
            renderForm(drawContext, form, cursorX + 1, avatarY + 1, AVATAR_SIZE - 2);
            cursorX += AVATAR_SIZE + GAP;
        }

        if (showText)
        {
            int clipRight = rightSide ? x + cardW - ACCENT_WIDTH - PADDING : x + cardW - PADDING;

            if (clipRight > cursorX)
            {
                float alphaFactor = Math.min(1F, Math.max(0F, (expand - 0.15F) / 0.85F));
                int alpha = Math.max(8, Math.round(alphaFactor * 255F)) << 24;
                int textY = y + (cardH - textBlockH) / 2;

                int clipLeft = Math.max(x + 1, cursorX - 2);

                drawContext.enableScissor(clipLeft, y, clipRight + 1, y + cardH);
                drawScaledText(drawContext, batcher2D, header, cursorX, textY, HEADER_SCALE, alpha | HEADER_RGB);
                drawScaledText(drawContext, batcher2D, title, cursorX, textY + headerH + LINE_GAP, TITLE_SCALE, alpha | 0x00FFFFFF);
                drawContext.disableScissor();
            }
        }
    }

    private static float computeExpandProgress(long elapsedMs, boolean canCollapseToAvatar)
    {
        if (elapsedMs < 0L)
        {
            return 0F;
        }

        if (elapsedMs < EXPAND_MS)
        {
            return easeOutCubic(elapsedMs / (float) EXPAND_MS);
        }

        if (!canCollapseToAvatar)
        {
            return 1F;
        }

        long collapseStart = EXPAND_MS + HOLD_MS;

        if (elapsedMs < collapseStart)
        {
            return 1F;
        }

        long collapseElapsed = elapsedMs - collapseStart;

        if (collapseElapsed >= COLLAPSE_MS)
        {
            return 0F;
        }

        return 1F - easeInOutCubic(collapseElapsed / (float) COLLAPSE_MS);
    }

    private static float easeOutCubic(float t)
    {
        float inv = 1F - t;

        return 1F - inv * inv * inv;
    }

    private static float easeInOutCubic(float t)
    {
        return t < 0.5F ? 4F * t * t * t : 1F - (float) Math.pow(-2F * t + 2F, 3) / 2F;
    }

    private static void drawScaledText(GuiGraphicsExtractor drawContext, Batcher2D batcher2D, String text, int x, int y, float scale, int color)
    {
        drawContext.pose().pushMatrix();
        drawContext.pose().scale(scale, scale);
        batcher2D.textShadow(text, x / scale, y / scale, color);
        drawContext.pose().popMatrix();
    }

    private static void renderForm(GuiGraphicsExtractor drawContext, Form form, int x, int y, int size)
    {
        Minecraft mc = Minecraft.getInstance();
        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();

        BBSModClient.getTextures().getModelPreviews().beginFrame();

        CONTEXT_MENU.resize(width, height);
        CONTEXT_MENU.context.setup(new UIRenderingContext(drawContext));
        CONTEXT_MENU.context.setTransition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));

        /* Plain: the name has its own card next to the form */
        BBSRendering.renderOffscreen(() -> FormUtilsClient.renderUIPlain(form, CONTEXT_MENU.context, x, y, x + size, y + size));
        CONTEXT_MENU.context.render.executeRunnables();
    }

    /** The replay that is open in the film editor, if a film is. */
    private static Replay getSelectedReplay()
    {
        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel film = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);

        if (film == null || film.getData() == null || film.replayEditor == null)
        {
            return null;
        }

        return film.replayEditor.getReplay();
    }

    private static String getLabel(Replay replay, Form form)
    {
        String label = replay.label.get();

        if (!label.isEmpty())
        {
            return label;
        }

        return form == null ? "" : form.getDefaultDisplayNameForHud();
    }

    private static String buildHeader(int index)
    {
        String using = UIKeys.REPLAY_HUD_USING.get();

        return index >= 0 ? using + " · #" + (index + 1) : using;
    }

    private static int getX(int position, int totalW)
    {
        int screenW = Minecraft.getInstance().getWindow().getGuiScaledWidth();

        return position == TOP_RIGHT || position == BOTTOM_RIGHT ? screenW - MARGIN - totalW : MARGIN;
    }

    private static int getY(int position, int yOffset, int boxH)
    {
        int screenH = Minecraft.getInstance().getWindow().getGuiScaledHeight();

        if (position == BOTTOM_LEFT || position == BOTTOM_RIGHT)
        {
            return screenH - MARGIN - boxH;
        }

        return MARGIN + yOffset;
    }
}
