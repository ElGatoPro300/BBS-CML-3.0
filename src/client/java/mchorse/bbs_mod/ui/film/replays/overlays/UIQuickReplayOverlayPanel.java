package mchorse.bbs_mod.ui.film.replays.overlays;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.keys.KeyAction;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.option.KeyBinding;

import java.util.List;
import java.util.function.Consumer;

/**
 * Small list of the replays of a film that opens over the game without pausing it: the wheel
 * moves the selection, a click or the key that opened it picks the replay.
 */
public class UIQuickReplayOverlayPanel extends UIOverlayPanel
{
    private static final int WIDTH = 240;
    private static final int ROW_HEIGHT = 24;
    private static final int MAX_ROWS = 5;

    public final UIList<Replay> list;
    private final Consumer<Replay> callback;
    private boolean centerCursor = true;

    public static void open(UIQuickReplayOverlayPanel panel)
    {
        panel.onClose((event) -> MinecraftClient.getInstance().setScreen(null));

        UIScreen.open(new UIBaseMenu()
        {
            @Override
            public boolean canHideHUD()
            {
                return false;
            }

            @Override
            public boolean canPause()
            {
                return false;
            }

            @Override
            public void onOpen(UIBaseMenu oldMenu)
            {
                super.onOpen(oldMenu);

                UIOverlay.addOverlay(this.context, panel, WIDTH, 0.35F).noBackground();
            }
        });
    }

    public static UIQuickReplayOverlayPanel getOpened()
    {
        Screen screen = MinecraftClient.getInstance().currentScreen;

        if (!(screen instanceof UIScreen uiScreen))
        {
            return null;
        }

        List<UIQuickReplayOverlayPanel> panels = uiScreen.getMenu().getRoot().getChildren(UIQuickReplayOverlayPanel.class);

        return panels.isEmpty() ? null : panels.get(0);
    }

    public static boolean isOpened()
    {
        return getOpened() != null;
    }

    public UIQuickReplayOverlayPanel(List<Replay> replays, Replay selected, Consumer<Replay> callback)
    {
        super(UIKeys.FILM_REPLAY_TITLE);

        this.callback = callback;
        this.list = new UIList<>((current) -> this.pick(current.isEmpty() ? null : current.get(0)))
        {
            @Override
            protected String elementToString(UIContext context, int i, Replay element)
            {
                return element.getName();
            }

            @Override
            public boolean subMouseScrolled(UIContext context)
            {
                if (UIQuickReplayOverlayPanel.this.moveWithWheel(context))
                {
                    return true;
                }

                return super.subMouseScrolled(context);
            }

            @Override
            protected void renderElementPart(UIContext context, Replay element, int i, int x, int y, boolean hover, boolean selected)
            {
                int size = ROW_HEIGHT - 4;
                int textY = y + (this.scroll.scrollItemSize - context.batcher.getFont().getHeight()) / 2;
                Form form = element.form.get();

                context.batcher.box(x + 2, y + 2, x + 2 + size, y + 2 + size, hover ? Colors.A75 : Colors.A50);

                if (form != null)
                {
                    context.batcher.clip(x + 2, y + 2, size, size, context);
                    FormUtilsClient.renderUI(form, context, x + 2, y + 2, x + 2 + size, y + 2 + size);
                    context.batcher.unclip(context);
                }

                context.batcher.textShadow(this.elementToString(context, i, element), x + size + 6, textY, hover ? Colors.HIGHLIGHT : Colors.WHITE);
            }
        };

        this.list.scroll.scrollItemSize = ROW_HEIGHT;
        this.list.scroll.scrollSpeed = ROW_HEIGHT * 2;
        this.list.add(replays);
        this.list.update();

        if (selected != null)
        {
            this.list.setCurrentScroll(selected);
        }

        int height = 32 + Math.min(MAX_ROWS, Math.max(1, replays.size())) * ROW_HEIGHT;

        this.minW(WIDTH).maxW(WIDTH);
        this.minH(height).maxH(height);
        this.list.relative(this.content).x(6).y(6).w(1F, -12).h(1F, -12);
        this.content.add(this.list);
    }

    private void pick(Replay replay)
    {
        if (replay != null && this.callback != null)
        {
            this.callback.accept(replay);
        }

        this.close();
    }

    /** The wheel moves the marked replay one row, instead of scrolling the list. */
    private boolean moveWithWheel(UIContext context)
    {
        if (this.list.getList().isEmpty() || !this.list.area.isInside(context) || context.mouseWheel == 0)
        {
            return false;
        }

        int step = context.mouseWheel > 0 ? -1 : 1;
        int index = this.list.getIndex();

        if (index == -1)
        {
            index = step > 0 ? 0 : this.list.getList().size() - 1;
        }
        else
        {
            index = Math.max(0, Math.min(this.list.getList().size() - 1, index + step));
        }

        this.list.setIndex(index);
        this.list.scroll.setScroll(index * this.list.scroll.scrollItemSize);

        return true;
    }

    /** Puts the cursor in the middle of the panel once, so the wheel works right away. */
    private void centerCursor(UIContext context)
    {
        if (context.menu.width <= 0 || context.menu.height <= 0 || this.area.w <= 0 || this.area.h <= 0)
        {
            return;
        }

        net.minecraft.client.util.Window window = MinecraftClient.getInstance().getWindow();
        int x = (int) Math.round(this.area.mx() * window.getWidth() / (double) context.menu.width);
        int y = (int) Math.round(this.area.my() * window.getHeight() / (double) context.menu.height);

        Window.moveCursor(x, y);
        context.mouseX = this.area.mx();
        context.mouseY = this.area.my();
        this.centerCursor = false;
    }

    @Override
    public void render(UIContext context)
    {
        if (this.centerCursor)
        {
            this.centerCursor(context);
        }

        super.render(context);
    }

    @Override
    public boolean subKeyPressed(UIContext context)
    {
        if (context.isPressed(Keys.CLOSE))
        {
            return super.subKeyPressed(context);
        }

        KeyBinding key = BBSModClient.getKeyOpenQuickReplays();

        if (key != null && context.getKeyAction() == KeyAction.PRESSED && key.matchesKey(new KeyInput(context.getKeyCode(), context.getScanCode(), 0)))
        {
            this.pick(this.list.getCurrentFirst());

            return true;
        }

        return super.subKeyPressed(context);
    }
}
