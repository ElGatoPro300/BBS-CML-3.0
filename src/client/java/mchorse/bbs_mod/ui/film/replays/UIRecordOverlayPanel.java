package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.capture.MobCaptureSetup;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.replays.capture.UICaptureTabs;
import mchorse.bbs_mod.ui.film.replays.capture.UIEntityCapturePage;
import mchorse.bbs_mod.ui.film.replays.capture.UIPlayerCapturePage;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.OverlayWindowState;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The menu that picks the group of keyframes to record or to insert. For a take it also has the tabs of what the take captures, whose
 * pages open in this same window: the groups stay below them and start the take from any of them.
 */
public class UIRecordOverlayPanel extends UIMessageOverlayPanel
{
    private static final int MARGIN = 12;
    private static final int PAGE_TOP = 8;
    private static final int BAR_SPACE = 38;

    public UIIcon all;
    public UIIcon left;
    public UIIcon right;
    public UIIcon triggers;
    public UIIcon extra1;
    public UIIcon extra2;
    public UIIcon position;
    public UIIcon rotation;
    public UIIcon posRot;

    public UIElement bar;

    private final Consumer<List<String>> callback;
    /** The pages and their tabs, {@code null} in a menu that starts no take. */
    private UIEntityCapturePage entities;
    private UIPlayerCapturePage player;
    private UICaptureTabs tabs;
    private UICaptureTabs.Page page;

    public UIRecordOverlayPanel(IKey title, IKey message, Consumer<List<String>> callback)
    {
        this(title, message, callback, false);
    }

    /** @param capture whether the menu starts a take, and so has the tabs of what it captures */
    public UIRecordOverlayPanel(IKey title, IKey message, Consumer<List<String>> callback, boolean capture)
    {
        super(title, message);

        this.resizable(280, 140);

        this.callback = callback;

        this.all = new UIIcon(Icons.SPHERE, (b) -> this.submit(null));
        this.left = new UIIcon(Icons.LEFT_STICK, (b) -> this.submit(Arrays.asList(ReplayKeyframes.GROUP_LEFT_STICK)));
        this.right = new UIIcon(Icons.RIGHT_STICK, (b) -> this.submit(Arrays.asList(ReplayKeyframes.GROUP_RIGHT_STICK)));
        this.triggers = new UIIcon(Icons.TRIGGER, (b) -> this.submit(Arrays.asList(ReplayKeyframes.GROUP_TRIGGERS)));
        this.extra1 = new UIIcon(Icons.GRAPH, (b) -> this.submit(Arrays.asList(ReplayKeyframes.GROUP_EXTRA1)));
        this.extra2 = new UIIcon(Icons.CURVES, (b) -> this.submit(Arrays.asList(ReplayKeyframes.GROUP_EXTRA2)));
        this.position = new UIIcon(Icons.ALL_DIRECTIONS, (b) -> this.submit(Arrays.asList(ReplayKeyframes.GROUP_POSITION)));
        this.rotation = new UIIcon(Icons.REFRESH, (b) -> this.submit(Arrays.asList(ReplayKeyframes.GROUP_ROTATION)));
        this.posRot = new UIIcon(Icons.FULLSCREEN, (b) -> this.submit(Arrays.asList(ReplayKeyframes.GROUP_POSITION, ReplayKeyframes.GROUP_ROTATION)));

        this.all.tooltip(UIKeys.FILM_GROUPS_ALL);
        this.left.tooltip(UIKeys.FILM_GROUPS_LEFT_STICK);
        this.right.tooltip(UIKeys.FILM_GROUPS_RIGHT_STICK);
        this.triggers.tooltip(UIKeys.FILM_GROUPS_TRIGGERS);
        this.extra1.tooltip(UIKeys.FILM_GROUPS_EXTRA_1);
        this.extra2.tooltip(UIKeys.FILM_GROUPS_EXTRA_2);
        this.position.tooltip(UIKeys.FILM_GROUPS_ONLY_POSITION);
        this.rotation.tooltip(UIKeys.FILM_GROUPS_ONLY_ROTATION);
        this.posRot.tooltip(UIKeys.FILM_GROUPS_ONLY_POS_ROT);

        this.bar = UI.row(this.all, this.left, this.right, this.triggers, this.extra1, this.extra2, this.position, this.rotation, this.posRot);

        for (UIIcon icon : this.bar.getChildren(UIIcon.class))
        {
            icon.w(0);
        }

        this.bar.relative(this.content).x(0.5F).y(1F, -6).w(1F, -12).anchor(0.5F, 1F);

        if (capture)
        {
            this.addCapturePages();
        }

        this.content.add(this.bar);

        this.keys().register(Keys.RECORDING_GROUP_ALL, this.all::clickItself);
        this.keys().register(Keys.RECORDING_GROUP_LEFT_STICK, this.left::clickItself);
        this.keys().register(Keys.RECORDING_GROUP_RIGHT_STICK, this.right::clickItself);
        this.keys().register(Keys.RECORDING_GROUP_TRIGGERS, this.triggers::clickItself);
        this.keys().register(Keys.RECORDING_GROUP_EXTRA_1, this.extra1::clickItself);
        this.keys().register(Keys.RECORDING_GROUP_EXTRA_2, this.extra2::clickItself);
        this.keys().register(Keys.RECORDING_GROUP_ONLY_POSITION, this.position::clickItself);
        this.keys().register(Keys.RECORDING_GROUP_ONLY_ROTATION, this.rotation::clickItself);
        this.keys().register(Keys.RECORDING_GROUP_POS_ROT, this.posRot::clickItself);
    }

    private void addCapturePages()
    {
        this.entities = new UIEntityCapturePage(false);
        this.player = new UIPlayerCapturePage();
        this.tabs = new UICaptureTabs(this, this.entities::isCapturing, this::togglePage);

        for (UIElement element : List.of(this.entities, this.player))
        {
            element.relative(this.content).x(MARGIN).y(PAGE_TOP).w(1F, -MARGIN * 2).h(1F, -(PAGE_TOP + BAR_SPACE));
            element.setVisible(false);
            this.content.add(element);
        }

        this.add(this.tabs);
    }

    /** Opens the page, or goes back to the small menu when it is the one that is open. */
    private void togglePage(UICaptureTabs.Page page)
    {
        this.page = this.page == page ? null : page;

        this.tabs.select(this.page);
        this.message.setVisible(this.page == null);
        this.entities.setVisible(this.page == UICaptureTabs.Page.ENTITIES);
        this.player.setVisible(this.page == UICaptureTabs.Page.PLAYER);
        this.updateSize();

        if (this.page == UICaptureTabs.Page.ENTITIES)
        {
            this.entities.open();
        }
    }

    /** Gives the window the size of what it shows, the one it was left with the last time if there is one, without moving it. */
    private void updateSize()
    {
        int x = this.getFlex().x.offset;
        int y = this.getFlex().y.offset;

        if (this.page == UICaptureTabs.Page.ENTITIES)
        {
            this.resizable(400, 380).wh(500, 460);
        }
        else if (this.page == UICaptureTabs.Page.PLAYER)
        {
            this.resizable(300, 240).wh(360, 270);
        }
        else
        {
            this.resizable(280, 140).wh(0.5F, 0.5F);
        }

        OverlayWindowState.restore(this);
        this.getFlex().x.offset = x;
        this.getFlex().y.offset = y;
        this.getParent().resize();
    }

    /** Every page keeps a size of its own. */
    @Override
    public String getLayoutId()
    {
        return this.page == null ? super.getLayoutId() : super.getLayoutId() + "." + this.page.name().toLowerCase(Locale.ROOT);
    }

    @Override
    protected int getRightMargin()
    {
        return this.tabs == null ? 0 : UICaptureTabs.WIDTH;
    }

    public void submit(List<String> groups)
    {
        /* The entities picked wait in the setup until the take starts, which is what the callback does next */
        if (this.entities != null)
        {
            MobCaptureSetup.pending = this.entities.take();
        }

        this.close();

        if (this.callback != null)
        {
            this.callback.accept(groups);
        }

        /* A take that could not start must not leave them to the next one */
        MobCaptureSetup.pending = null;
    }
}
