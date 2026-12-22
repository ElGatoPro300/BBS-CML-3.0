package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.film.capture.MobCaptureSetup;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;

import net.minecraft.client.MinecraftClient;

import java.util.function.Consumer;

/**
 * The window that the record key opens over the game before a take, to pick the mobs around the player to put in the film. It has the
 * pages of the record menu of the film editor, and hands the choices about the entities over when the take starts.
 */
public class UIMobCaptureOverlayPanel extends UIOverlayPanel
{
    private static final int MARGIN = 12;
    private static final int DESCRIPTION_HEIGHT = 36;
    private static final int PAGES_TOP = 8 + DESCRIPTION_HEIGHT + 4;
    private static final int FOOTER_SPACE = 36;
    private static final int BUTTON_WIDTH = 100;
    private static final int BUTTON_GAP = 8;

    private static UIMobCaptureOverlayPanel opened;

    private final Consumer<MobCaptureSetup> callback;
    private final UIEntityCapturePage entities = new UIEntityCapturePage(true);
    private final UIPlayerCapturePage player = new UIPlayerCapturePage();
    private final UICaptureTabs tabs;

    /**
     * Opens it over the game, as the window of a screen of its own.
     *
     * @param callback gets the choices when the take starts, {@code null} when it captures no entities
     */
    public static void openInGame(Consumer<MobCaptureSetup> callback)
    {
        if (isOpened())
        {
            return;
        }

        UIMobCaptureOverlayPanel panel = new UIMobCaptureOverlayPanel(callback);

        panel.onClose((event) -> MinecraftClient.getInstance().setScreen(null));

        UIScreen.open(new UIBaseMenu()
        {
            @Override
            public boolean canHideHUD()
            {
                return false;
            }

            @Override
            public void onOpen(UIBaseMenu oldMenu)
            {
                super.onOpen(oldMenu);

                UIOverlay.addOverlay(this.context, panel, 500, 480).noBackground();
            }
        });
    }

    public static boolean isOpened()
    {
        return opened != null && opened.hasParent();
    }

    public UIMobCaptureOverlayPanel(Consumer<MobCaptureSetup> callback)
    {
        super(UIKeys.FILM_MOB_CAPTURE_TITLE);

        this.callback = callback;
        this.resizable(400, 420);

        UIText description = new UIText(UIKeys.FILM_MOB_CAPTURE_DESCRIPTION).textAnchorX(0.5F);

        description.relative(this.content).x(0.5F).y(8).w(0.9F).h(DESCRIPTION_HEIGHT).anchorX(0.5F);

        this.entities.relative(this.content).x(MARGIN).y(PAGES_TOP).w(1F, -MARGIN * 2).h(1F, -(PAGES_TOP + FOOTER_SPACE));
        this.player.relative(this.content).x(MARGIN).y(PAGES_TOP).w(1F, -MARGIN * 2).h(1F, -(PAGES_TOP + FOOTER_SPACE));

        UIButton cancel = new UIButton(UIKeys.GENERAL_CANCEL, (b) -> this.close());
        UIButton start = new UIButton(UIKeys.FILM_MOB_CAPTURE_START, (b) -> this.start());

        cancel.w(BUTTON_WIDTH).h(20);
        start.w(BUTTON_WIDTH).h(20);

        UIElement footer = UI.row(BUTTON_GAP, 0, 20, cancel, start);

        footer.w(BUTTON_WIDTH * 2 + BUTTON_GAP).h(20);
        footer.relative(this.content).x(0.5F).y(1F, -MARGIN).anchor(0.5F, 1F);

        this.tabs = new UICaptureTabs(this, this.entities::isCapturing, this::showPage);
        this.content.add(description, this.entities, this.player, footer);
        this.add(this.tabs);

        this.showPage(UICaptureTabs.Page.ENTITIES);
        this.onClose((event) -> this.entities.save());

        opened = this;
    }

    @Override
    protected int getBottomMargin()
    {
        return UICaptureTabs.SIZE;
    }

    private void showPage(UICaptureTabs.Page page)
    {
        this.tabs.select(page);
        this.entities.setVisible(page == UICaptureTabs.Page.ENTITIES);
        this.player.setVisible(page == UICaptureTabs.Page.PLAYER);
        this.content.resize();

        if (page == UICaptureTabs.Page.ENTITIES)
        {
            this.entities.open();
        }
    }

    private void start()
    {
        MobCaptureSetup setup = this.entities.take();

        this.close();
        this.callback.accept(setup);
    }
}
