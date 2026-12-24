package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.textures.PixelOperations;
import mchorse.bbs_mod.textures.PixelRegion;
import mchorse.bbs_mod.textures.TextureLayer;
import mchorse.bbs_mod.textures.TextureLayerOperations;
import mchorse.bbs_mod.textures.TextureProject;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.io.InputStream;
import java.util.function.Supplier;

/** Layer list only orchestrates commands on the active document. */
public final class UITextureLayersPanel extends UIElement
{
    private final Supplier<UITextureEditor> current;
    private final UIScrollView rows = UI.scrollView(3, 4);
    private final UIScrollView toolbar = new UIScrollView(ScrollDirection.HORIZONTAL);
    private final UITrackpad opacity;
    private final UIButton blend;
    private final TextureLayerThumbnails thumbnails = new TextureLayerThumbnails();
    private UITextureEditor seen;
    private long revision = -1L;
    private int active = -1;

    public UITextureLayersPanel(Supplier<UITextureEditor> current)
    {
        this.current = current;
        this.toolbar.relative(this).xy(4, 4).w(1F, -8).h(20).row(3).scroll().height(20);
        this.rows.relative(this).y(28).w(1F).h(1F, -28);
        UIIcon add = new UIIcon(Icons.ADD, (button) -> this.edit(() ->
        {
            TextureProject project = this.current.get().session().project;
            project.addLayer(UIKeys.TEX_LAYER_DEFAULT.format(project.layers.getList().size() + 1).get(),
                new int[project.width.get() * project.height.get()]);
        }));
        add.tooltip(UIKeys.GENERAL_ADD);
        add.context((menu) ->
        {
            menu.action(Icons.IMAGE, UIKeys.SELECTION_OPEN, () -> this.importLayer());
            menu.action(Icons.OUTLINE, UIKeys.TEX_SELECT, () -> this.edit(() ->
            {
                UITextureEditor editor = this.current.get();
                TextureProject project = editor.session().project;
                int[] pixels = new int[project.width.get() * project.height.get()];
                PixelRegion region = editor.session().region();
                for (int y = region.y(); y < region.y() + region.height(); y++)
                {
                    System.arraycopy(project.layer().pixels.get(), region.x() + y * project.width.get(),
                        pixels, region.x() + y * project.width.get(), region.width());
                }
                project.addLayer(UIKeys.TEX_LAYER_DEFAULT.format(project.layers.getList().size() + 1).get(), pixels);
            }));
        });
        UIIcon duplicate = new UIIcon(Icons.DUPE, (button) -> this.edit(() ->
            TextureLayerOperations.duplicate(this.current.get().session().project, this.current.get().session().project.layer().name.get() + " 2")));
        duplicate.tooltip(UIKeys.GENERAL_DUPE);
        this.opacity = TextureEditorStyle.number((value) -> this.edit(() -> this.current.get().session().project.layer().opacity.set(value.floatValue() / 100F)));
        this.opacity.integer().limit(0, 100, true).delayedInput();
        this.opacity.tooltip(UIKeys.CAMERA_PANELS_IMAGE_OPACITY);
        this.opacity.w(42);
        this.blend = TextureEditorStyle.button(UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_NORMAL,
            (button) -> this.getContext().replaceContextMenu(button.createContextMenu(this.getContext())));
        this.blend.w(84);
        this.blend.context((menu) ->
        {
            menu.action(Icons.IMAGE, UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_NORMAL, () -> this.edit(() -> this.current.get().session().project.layer().blend.set(0)));
            menu.action(Icons.IMAGE, UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_MULTIPLY, () -> this.edit(() -> this.current.get().session().project.layer().blend.set(1)));
            menu.action(Icons.IMAGE, UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_SCREEN, () -> this.edit(() -> this.current.get().session().project.layer().blend.set(2)));
            menu.action(Icons.IMAGE, UIKeys.TEXTURE_PAINTER_BLEND_OVERLAY, () -> this.edit(() -> this.current.get().session().project.layer().blend.set(3)));
            menu.action(Icons.IMAGE, UIKeys.TEXTURE_PAINTER_BLEND_ADD, () -> this.edit(() -> this.current.get().session().project.layer().blend.set(4)));
            menu.action(Icons.IMAGE, UIKeys.TEXTURE_PAINTER_BLEND_DARKEN, () -> this.edit(() -> this.current.get().session().project.layer().blend.set(5)));
            menu.action(Icons.IMAGE, UIKeys.TEXTURE_PAINTER_BLEND_LIGHTEN, () -> this.edit(() -> this.current.get().session().project.layer().blend.set(6)));
        });
        UIIcon more = TextureEditorStyle.icon(Icons.MORE, UIKeys.TEX_LAYERS,
            (button) -> this.getContext().replaceContextMenu(button.createContextMenu(this.getContext())));
        more.context((menu) ->
        {
            menu.action(Icons.MOVE_UP, UIKeys.TEX_MOVE, () -> this.edit(() -> TextureLayerOperations.move(this.current.get().session().project, 1)));
            menu.action(Icons.MOVE_DOWN, UIKeys.TEX_MOVE, () -> this.edit(() -> TextureLayerOperations.move(this.current.get().session().project, -1)));
            menu.action(Icons.REMOVE, UIKeys.GENERAL_REMOVE, () -> this.edit(() -> TextureLayerOperations.remove(this.current.get().session().project)));
            menu.action(Icons.IMAGE, UIKeys.TEX_MERGE, () -> this.edit(() -> TextureLayerOperations.flatten(this.current.get().session().project, UIKeys.TEX_LAYER_DEFAULT.format(1).get())));
        });
        add.iconColor(TextureEditorStyle.TEXT).hoverColor(0xffffffff);
        duplicate.iconColor(TextureEditorStyle.TEXT).hoverColor(0xffffffff);
        this.toolbar.add(add, duplicate, this.opacity, this.blend, more);
        this.add(this.toolbar, this.rows);
    }

    private void importLayer()
    {
        UITextureEditor editor = this.current.get();
        if (editor == null)
        {
            return;
        }
        UITexturePicker.findAllTextures(this.getContext(), null, (path) ->
        {
            try (InputStream stream = BBSMod.getProvider().getAsset(Link.create(path)))
            {
                Pixels image = Pixels.fromPNGStream(stream);
                try
                {
                    int[] colors = new int[image.width * image.height];
                    for (int i = 0; i < colors.length; i++)
                    {
                        colors[i] = image.getColor(i % image.width, i / image.width).getARGBColor();
                    }
                    TextureProject project = editor.session().project;
                    int[] pixels = PixelOperations.resize(colors, image.width, image.height,
                        project.width.get(), project.height.get(), false, 0, 0);
                    this.edit(() -> project.addLayer(StringUtils.fileName(path), pixels));
                }
                finally
                {
                    image.delete();
                }
            }
            catch (Exception e)
            {
                this.getContext().notifyError(UIKeys.GENERAL_ERROR);
            }
        });
    }

    private void edit(Runnable action)
    {
        UITextureEditor editor = this.current.get();
        if (editor == null)
        {
            return;
        }
        editor.finishStroke();
        try
        {
            editor.session().edit(action);
        }
        catch (RuntimeException e)
        {
            this.getContext().notifyError(UIKeys.GENERAL_ERROR);
        }
    }

    private void rebuild(UITextureEditor editor)
    {
        this.rows.removeAll();
        TextureProject project = editor.session().project;
        for (int i = project.layers.getList().size() - 1; i >= 0; i--)
        {
            final int index = i;
            TextureLayer layer = project.layers.getList().get(i);
            UIButton name = new UIButton(IKey.raw(layer.name.get()), (button) ->
            {
                editor.finishStroke();
                project.active.set(index);
            })
            {
                @Override
                protected void renderSkin(UIContext context)
                {
                    String text = context.batcher.getFont().limitToWidth(this.label.get(), Math.max(1, this.area.w - 4));
                    boolean activeLayer = project.active.get() == index;

                    context.batcher.text(text, this.area.x + 2, this.area.my() - context.batcher.getFont().getHeight() / 2,
                        activeLayer || this.hover ? Colors.WHITE : TextureEditorStyle.TEXT);
                }
            };
            name.background(false);
            name.context((menu) ->
            {
                menu.action(Icons.EDIT, UIKeys.GENERAL_RENAME, () ->
                {
                    UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(UIKeys.GENERAL_RENAME, UIKeys.TEXTURES_BROWSER_ENTER_NEW_NAME,
                        (text) -> this.edit(() -> layer.name.set(text)));
                    UIOverlay.addOverlay(this.getContext(), prompt);
                    prompt.text.setText(layer.name.get());
                });
                menu.action(Icons.LOCKED, UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_LOCK, () -> this.edit(() -> layer.locked.set(!layer.locked.get())));
                menu.action(Icons.VISIBLE, UIKeys.FORMS_EDITORS_GENERAL_VISIBLE, () -> this.edit(() -> layer.visible.set(!layer.visible.get())));
                menu.action(Icons.IMAGE, UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_NORMAL, () -> this.edit(() -> layer.blend.set(0)));
                menu.action(Icons.IMAGE, UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_MULTIPLY, () -> this.edit(() -> layer.blend.set(1)));
                menu.action(Icons.IMAGE, UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_SCREEN, () -> this.edit(() -> layer.blend.set(2)));
            });
            UIIcon eye = new UIIcon(() -> layer.visible.get() ? Icons.VISIBLE : Icons.INVISIBLE,
                (button) -> this.edit(() -> layer.visible.set(!layer.visible.get())));
            eye.tooltip(UIKeys.FORMS_EDITORS_GENERAL_VISIBLE);
            UIElement row = new UIElement()
            {
                @Override
                public void render(UIContext context)
                {
                    boolean activeLayer = project.active.get() == index;

                    this.area.render(context.batcher, TextureEditorStyle.panel());

                    if (activeLayer)
                    {
                        TextureEditorStyle.selectionGradient(context.batcher, this.area.x, this.area.y, this.area.ex(), this.area.ey());
                    }
                    else if (this.area.isInside(context))
                    {
                        this.area.render(context.batcher, TextureEditorStyle.hover());
                    }

                    UITextureLayersPanel.this.thumbnails.render(context, index, this.area.x + 3, this.area.y + 3);
                    super.render(context);
                }
            };
            row.h(26);
            name.relative(row).xy(27, 3).w(1F, -73).h(20);
            eye.iconColor(TextureEditorStyle.TEXT).hoverColor(0xffffffff);
            eye.relative(row).x(1F, -22).y(3);
            UIIcon lock = new UIIcon(() -> layer.locked.get() ? Icons.LOCKED : Icons.UNLOCKED,
                (button) -> this.edit(() -> layer.locked.set(!layer.locked.get())));
            lock.iconColor(TextureEditorStyle.TEXT).hoverColor(0xffffffff);
            lock.tooltip(UIKeys.FORMS_EDITORS_MODEL_IK_JOINT_LOCK);
            lock.relative(row).x(1F, -44).y(3);
            row.add(name, lock, eye);
            this.rows.add(row);
        }
        TextureLayer selected = project.layer();
        if (!this.opacity.isFocused() && !this.opacity.isDraggingTime())
        {
            this.opacity.setValue(selected.opacity.get() * 100F);
        }
        this.blend.label = switch (selected.blend.get())
        {
            case 1 -> UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_MULTIPLY;
            case 2 -> UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_SCREEN;
            case 3 -> UIKeys.TEXTURE_PAINTER_BLEND_OVERLAY;
            case 4 -> UIKeys.TEXTURE_PAINTER_BLEND_ADD;
            case 5 -> UIKeys.TEXTURE_PAINTER_BLEND_DARKEN;
            case 6 -> UIKeys.TEXTURE_PAINTER_BLEND_LIGHTEN;
            default -> UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_NORMAL;
        };
        this.seen = editor;
        this.active = project.active.get();
        this.revision = editor.session().history.revision();
        this.getParent().resize();
    }

    @Override
    public void render(UIContext context)
    {
        UITextureEditor editor = this.current.get();
        if (editor != null && (editor != this.seen || this.revision != editor.session().history.revision() || this.active != editor.session().project.active.get()))
        {
            this.rebuild(editor);
        }
        this.area.render(context.batcher, TextureEditorStyle.panel());
        if (editor != null)
        {
            this.thumbnails.update(editor);
        }
        super.render(context);
    }

    public void release()
    {
        this.thumbnails.close();
    }

    @Override
    public void setVisible(boolean visible)
    {
        super.setVisible(visible);
        if (!visible)
        {
            this.release();
        }
    }
}
