package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.textures.TextureAnimationOperations;
import mchorse.bbs_mod.textures.TextureProject;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Supplier;

public final class UITextureFramesPanel extends UIElement
{
    public final UITrackpad frameWidth = new UITrackpad();
    public final UITrackpad frameHeight = new UITrackpad();
    private final Supplier<UITextureEditor> current;
    private final UIScrollView strip = new UIScrollView(ScrollDirection.HORIZONTAL);
    private final UITrackpad time;
    private UITextureEditor seen;
    private long revision = -1L;

    public UITextureFramesPanel(Supplier<UITextureEditor> current)
    {
        this.current = current;
        this.frameWidth.integer().limit(1, 4096, true).setValue(16);
        this.frameHeight.integer().limit(1, 4096, true).setValue(16);
        this.strip.relative(this).w(1F).h(48).row(3).resize().scroll();
        UIIcon play = new UIIcon(() -> this.current.get() != null && this.current.get().session().playing ? Icons.PAUSE : Icons.PLAY,
            (button) -> this.togglePlaying());
        play.tooltip(UIKeys.TEX_ANIMATION);
        UIIcon previous = new UIIcon(Icons.FRAME_PREV, (button) -> this.step(-1));
        previous.tooltip(UIKeys.TEX_FRAME);
        UIIcon next = new UIIcon(Icons.FRAME_NEXT, (button) -> this.step(1));
        next.tooltip(UIKeys.TEX_FRAME);
        UIIcon add = new UIIcon(Icons.ADD, (button) -> this.append(false));
        add.tooltip(UIKeys.GENERAL_ADD);
        UIIcon duplicate = new UIIcon(Icons.DUPE, (button) -> this.append(true));
        duplicate.tooltip(UIKeys.GENERAL_DUPE);
        UIIcon remove = new UIIcon(Icons.REMOVE, (button) -> this.edit(() -> TextureAnimationOperations.remove(
            this.current.get().session().project, this.current.get().session().frame)));
        remove.tooltip(UIKeys.GENERAL_REMOVE);
        UIIcon left = new UIIcon(Icons.ARROW_LEFT, (button) -> this.move(-1));
        left.tooltip(UIKeys.TEX_MOVE);
        UIIcon right = new UIIcon(Icons.ARROW_RIGHT, (button) -> this.move(1));
        right.tooltip(UIKeys.TEX_MOVE);
        this.time = new UITrackpad((value) ->
        {
            UITextureEditor editor = this.current.get();
            TextureProject project = editor.session().project;
            this.edit(() ->
            {
                int[] times = project.frameTimes.get().clone();
                times[Math.floorMod(editor.session().frame, times.length)] = value.intValue();
                project.frameTimes.set(times);
            });
        });
        this.time.integer().limit(1, 1200, true).delayedInput();
        this.time.tooltip(UIKeys.TEX_FRAME_TIME);
        this.time.w(70);
        UIElement controls = UI.row(4, play, previous, next, add, duplicate, remove, left, right, this.time);
        controls.relative(this).y(50).h(20);
        this.add(this.strip, controls);
    }

    private void step(int direction)
    {
        UITextureEditor editor = this.current.get();
        if (editor != null)
        {
            editor.finishStroke();
            editor.session().playing = false;
            editor.session().selection = null;
            editor.session().frame = Math.floorMod(editor.session().frame + direction, editor.session().project.frameOrder.get().length);
        }
    }

    private void togglePlaying()
    {
        UITextureEditor editor = this.current.get();
        if (editor != null)
        {
            editor.finishStroke();
            editor.session().selection = null;
            editor.session().playing = !editor.session().playing;
        }
    }

    public void toggle()
    {
        UITextureEditor editor = this.current.get();
        if (editor == null)
        {
            return;
        }
        this.edit(() ->
        {
            TextureProject project = editor.session().project;
            if (project.animated.get())
            {
                project.animated.set(false);
            }
            else
            {
                TextureAnimationOperations.enable(project, (int) this.frameWidth.getValue(), (int) this.frameHeight.getValue());
            }
        });
        editor.session().frame = 0;
        editor.session().selection = null;
        this.getParent().resize();
    }

    private void append(boolean duplicate)
    {
        UITextureEditor editor = this.current.get();
        this.edit(() -> TextureAnimationOperations.append(editor.session().project, editor.session().frame, duplicate));
        editor.session().frame = editor.session().project.frameOrder.get().length - 1;
        editor.session().selection = null;
    }

    private void move(int direction)
    {
        UITextureEditor editor = this.current.get();
        int index = Math.floorMod(editor.session().frame, editor.session().project.frameOrder.get().length);
        this.edit(() -> TextureAnimationOperations.move(editor.session().project, index, direction));
        editor.session().frame = Math.max(0, Math.min(editor.session().project.frameOrder.get().length - 1, index + direction));
    }

    private void edit(Runnable action)
    {
        UITextureEditor editor = this.current.get();
        if (editor == null)
        {
            return;
        }
        editor.finishStroke();
        editor.session().playing = false;
        try
        {
            editor.session().edit(action);
        }
        catch (RuntimeException e)
        {
            this.getContext().notifyError(UIKeys.GENERAL_ERROR);
        }
    }

    public void sync(UITextureEditor editor)
    {
        this.frameWidth.setValue(editor.session().project.frameWidth.get());
        this.frameHeight.setValue(editor.session().project.frameHeight.get());
        this.strip.removeAll();
        TextureProject project = editor.session().project;
        int[] order = project.frameOrder.get();
        for (int i = 0; i < order.length; i++)
        {
            final int frame = i;
            UIElement cell = new UIElement()
            {
                @Override
                public boolean subMouseClicked(UIContext context)
                {
                    if (this.area.isInside(context) && context.mouseButton == 0)
                    {
                        editor.finishStroke();
                        editor.session().playing = false;
                        editor.session().frame = frame;
                        editor.session().selection = null;
                        return true;
                    }
                    return super.subMouseClicked(context);
                }

                @Override
                public void render(UIContext context)
                {
                    Texture texture = editor.session().surface.texture();
                    if (texture == null)
                    {
                        return;
                    }
                    int width = project.frameWidth.get();
                    int height = project.frameHeight.get();
                    int columns = project.width.get() / width;
                    int index = project.frameOrder.get()[frame];
                    int x = index % columns * width;
                    int y = index / columns * height;
                    boolean activeFrame = Math.floorMod(editor.session().frame, order.length) == frame;
                    boolean hovered = this.area.isInside(context);

                    this.area.render(context.batcher, TextureEditorStyle.recessed());

                    if (activeFrame)
                    {
                        TextureEditorStyle.selectionGradient(context.batcher, this.area.x, this.area.y, this.area.ex(), this.area.ey());
                    }
                    else if (hovered)
                    {
                        this.area.render(context.batcher, TextureEditorStyle.hover());
                    }

                    context.batcher.texturedBox(texture, Colors.WHITE, this.area.x + 2, this.area.y + 2, 36, 30,
                        x, y, x + width, y + height, texture.width, texture.height);
                    context.batcher.text(String.valueOf(frame + 1), this.area.x + 4, this.area.y + 34, Colors.WHITE);

                    if (activeFrame)
                    {
                        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), TextureEditorStyle.accent());
                    }
                    else if (hovered)
                    {
                        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), TextureEditorStyle.accentSoft());
                    }
                }
            };
            cell.wh(40, 46);
            this.strip.add(cell);
        }
        this.seen = editor;
        this.revision = editor.session().history.revision();
        this.strip.resize();
    }

    @Override
    public void render(UIContext context)
    {
        UITextureEditor editor = this.current.get();
        if (editor != null && (this.seen != editor || this.revision != editor.session().history.revision()))
        {
            this.sync(editor);
        }
        if (editor != null && !this.time.isFocused() && !this.time.isDraggingTime() && editor.session().project.frameTimes.get().length > 0)
        {
                this.time.setValue(editor.session().project.frameTimes.get()[Math.floorMod(editor.session().frame, editor.session().project.frameTimes.get().length)]);
        }
        super.render(context);
    }
}
