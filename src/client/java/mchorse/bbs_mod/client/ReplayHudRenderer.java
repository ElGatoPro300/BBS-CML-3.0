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
 * The small card of the replay that is selected in the film editor, drawn over the
 * game while the editor is closed: its form and, if wanted, its name.
 */
public final class ReplayHudRenderer
{
    private static final int FORM_SIZE = 24;
    private static final int PADDING = 3;
    private static final int GAP = 4;
    private static final int MARGIN = 5;
    private static final float TEXT_SCALE = 0.67F;
    /** The first position (top left) leaves room for the recording label of the game. */
    private static final int TOP_LEFT_EXTRA = 12;

    private static final int TOP_LEFT = 0;
    private static final int BOTTOM_LEFT = 2;
    private static final int BOTTOM_RIGHT = 3;
    private static final int TOP_RIGHT = 1;

    /** Only there to give the form preview a UI context to draw with. */
    private static final UIBaseMenu CONTEXT_MENU = new UIBaseMenu() {};

    private record PendingDraw(GuiGraphicsExtractor drawContext, int yOffset)
    {}

    private static PendingDraw pending;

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
        Replay replay = getSelectedReplay();

        if (replay == null)
        {
            return;
        }

        Form form = replay.form.get();
        String label = getLabel(replay, form);
        boolean hasLabel = BBSSettings.replayHudDisplayName.get() && !label.isEmpty();
        boolean hasForm = form != null;

        if (!hasForm && !hasLabel)
        {
            return;
        }

        int size = hasForm ? FORM_SIZE : 0;
        int gap = hasForm && hasLabel ? GAP : 0;
        int textWidth = hasLabel ? batcher2D.getFont().getWidth(label) : 0;
        int textHeight = hasLabel ? batcher2D.getFont().getHeight() : 0;
        int scaledTextWidth = Math.round(textWidth * TEXT_SCALE);
        int scaledTextHeight = Math.round(textHeight * TEXT_SCALE);
        int boxH = Math.max(size, scaledTextHeight) + PADDING * 2;
        int textBoxW = hasLabel ? scaledTextWidth + PADDING * 2 : 0;
        int totalW = size + (hasLabel ? gap + textBoxW : 0);
        int x = getX(totalW);
        int y = getY(yOffset, boxH);
        int contentX = x + PADDING;
        int contentY = y + PADDING;

        int textBoxX = contentX + (hasForm ? size + gap : 0) - PADDING;
        int textBoxH = scaledTextHeight + PADDING * 2;
        int textBoxY = y + (boxH - textBoxH) / 2;

        if (hasLabel)
        {
            batcher2D.box(textBoxX, textBoxY, textBoxX + textBoxW, textBoxY + textBoxH, Colors.A50);
        }

        if (hasForm)
        {
            renderForm(drawContext, form, contentX, contentY + (boxH - PADDING * 2 - size) / 2, size);
        }

        if (hasLabel)
        {
            drawContext.pose().pushMatrix();
            drawContext.pose().scale(TEXT_SCALE, TEXT_SCALE);
            batcher2D.textShadow(label, (textBoxX + PADDING) / TEXT_SCALE, (textBoxY + PADDING) / TEXT_SCALE);
            drawContext.pose().popMatrix();
        }
    }

    private static void renderForm(GuiGraphicsExtractor drawContext, Form form, int x, int y, int size)
    {
        Minecraft mc = Minecraft.getInstance();

        CONTEXT_MENU.resize(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
        CONTEXT_MENU.context.setup(new UIRenderingContext(drawContext));

        /* Plain: the name has its own card next to the form */
        BBSRendering.renderOffscreen(() -> FormUtilsClient.renderUIPlain(form, CONTEXT_MENU.context, x, y, x + size, y + size));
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

    private static int getX(int totalW)
    {
        int position = BBSSettings.replayHudPosition.get();
        int screenW = Minecraft.getInstance().getWindow().getGuiScaledWidth();

        return position == TOP_RIGHT || position == BOTTOM_RIGHT ? screenW - MARGIN - totalW : MARGIN;
    }

    private static int getY(int yOffset, int boxH)
    {
        int position = BBSSettings.replayHudPosition.get();
        int screenH = Minecraft.getInstance().getWindow().getGuiScaledHeight();

        if (position == BOTTOM_LEFT || position == BOTTOM_RIGHT)
        {
            return screenH - MARGIN - boxH;
        }

        return MARGIN + yOffset + (position == TOP_LEFT ? TOP_LEFT_EXTRA : 0);
    }
}
