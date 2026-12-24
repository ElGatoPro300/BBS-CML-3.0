package mchorse.bbs_mod.ui.windows;

import mchorse.bbs_mod.graphics.window.NativeWindowSurface;
import mchorse.bbs_mod.ui.framework.FileDropImporter;

import net.minecraft.client.input.PreeditEvent;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Native callbacks queue events; BBS receives them on the main context inside an input scope.
 */
final class DetachedWindowInput implements NativeWindowSurface.Listener
{
    private final DetachedWindow window;
    private final ArrayDeque<Runnable> events = new ArrayDeque<>();
    private final Set<Integer> buttons = new HashSet<>();
    private final Set<Integer> keys = new HashSet<>();

    DetachedWindowInput(DetachedWindow window)
    {
        this.window = window;
        window.getSurface().listen(this);
    }

    @Override
    public void closeRequested()
    {
        this.window.requestClose();
    }

    @Override
    public void focusChanged(boolean focused)
    {
        if (!focused)
        {
            this.events.add(this::release);
        }
    }

    @Override
    public void mouseButton(int button, int action)
    {
        int[] point = this.cursor();

        this.events.add(() -> this.mouse(point[0], point[1], button, action));
    }

    @Override
    public void scroll(double horizontal, double vertical)
    {
        int[] point = this.cursor();

        this.events.add(() -> this.window.getMenu().mouseScrolled(point[0], point[1], horizontal, vertical));
    }

    @Override
    public void key(int key, int scan, int action, int mods)
    {
        this.events.add(() ->
        {
            if (action == NativeWindowSurface.RELEASE)
            {
                this.keys.remove(key);
            }
            else
            {
                this.keys.add(key);
            }

            this.window.getMenu().handleKey(key, scan, action, mods);
        });
    }

    @Override
    public void text(int codepoint)
    {
        this.events.add(() ->
        {
            /* What was being composed is what is typed now */
            this.window.getMenu().context.composition.set(null);

            for (char character : Character.toChars(codepoint))
            {
                this.window.getMenu().handleTextInput(character);
            }
        });
    }

    @Override
    public void composing(String text, int start, int length)
    {
        this.events.add(() -> this.window.getMenu().context.composition.set(PreeditEvent.fromSdlTextEditing(text, start, length)));
    }

    @Override
    public void filesDropped(List<String> paths)
    {
        this.events.add(() -> FileDropImporter.accept(this.window.getMenu(), paths.toArray(new String[0])));
    }

    private int[] cursor()
    {
        return new int[] {
            this.window.getViewport().cursorX(this.window.getCursorX(), this.window.getNativeWidth()),
            this.window.getViewport().cursorY(this.window.getCursorY(), this.window.getNativeHeight())
        };
    }

    private void mouse(int x, int y, int button, int action)
    {
        if (action == NativeWindowSurface.PRESS)
        {
            this.buttons.add(button);
            this.window.getMenu().mouseClicked(x, y, button);
        }
        else
        {
            this.buttons.remove(button);
            this.window.getMenu().mouseReleased(x, y, button);
        }
    }

    boolean isMouseButtonPressed(int button)
    {
        return this.buttons.contains(button);
    }

    boolean isKeyPressed(int key)
    {
        return this.keys.contains(key);
    }

    void pump()
    {
        this.updatePointer();

        while (!this.events.isEmpty())
        {
            this.events.removeFirst().run();
        }

        this.updatePointer();
    }

    private void updatePointer()
    {
        int[] point = this.cursor();
        boolean hover = this.window.getSurface().hovered();
        int button = this.buttons.isEmpty() ? -1 : this.buttons.iterator().next();

        this.window.getMenu().context.setMouse(hover || button >= 0 ? point[0] : -10000,
            hover || button >= 0 ? point[1] : -10000, button);
    }

    void release()
    {
        this.window.getMenu().releaseVirtualInput();

        for (int button : Set.copyOf(this.buttons))
        {
            this.mouse(this.window.getMenu().context.mouseX, this.window.getMenu().context.mouseY,
                button, NativeWindowSurface.RELEASE);
        }

        for (int key : Set.copyOf(this.keys))
        {
            this.keys.remove(key);
            this.window.getMenu().handleKey(key, 0, NativeWindowSurface.RELEASE, 0);
        }

        this.keys.clear();
    }
}
