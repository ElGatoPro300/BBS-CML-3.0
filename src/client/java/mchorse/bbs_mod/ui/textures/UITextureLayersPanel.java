package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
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
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.io.InputStream;
import java.util.function.Supplier;

/** Layer list only orchestrates commands on the active document. */
public final class UITextureLayersPanel extends UIElement
{
    private final Supplier<UITextureEditor> current;
    private final UIElement rows = new UIElement();
    private UITextureEditor seen;
    private long revision = -1L;
    private int active = -1;

    public UITextureLayersPanel(Supplier<UITextureEditor> current)
    {
        this.current = current;
        this.column(4).vertical().stretch();
        this.rows.column(3).vertical().stretch();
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
        UIIcon remove = new UIIcon(Icons.REMOVE, (button) -> this.edit(() -> TextureLayerOperations.remove(this.current.get().session().project)));
        remove.tooltip(UIKeys.GENERAL_REMOVE);
        UIIcon down = new UIIcon(Icons.MOVE_DOWN, (button) -> this.edit(() -> TextureLayerOperations.move(this.current.get().session().project, -1)));
        down.tooltip(UIKeys.TEX_MOVE);
        UIIcon up = new UIIcon(Icons.MOVE_UP, (button) -> this.edit(() -> TextureLayerOperations.move(this.current.get().session().project, 1)));
        up.tooltip(UIKeys.TEX_MOVE);
        UIButton flatten = new UIButton(UIKeys.TEX_MERGE, (button) -> this.edit(() ->
            TextureLayerOperations.flatten(this.current.get().session().project, UIKeys.TEX_LAYER_DEFAULT.format(1).get())));
        this.add(UI.label(UIKeys.TEX_LAYERS), this.rows, UI.row(3, add, duplicate, remove, down, up).h(20), flatten.h(20));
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
            });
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
            if (project.active.get() == index)
            {
                name.color(BBSSettings.primaryColor.get());
            }
            name.w(125);
            UIElement row = new UIElement();
            row.row(3).preferred(1).height(20);
            row.add(eye, name);
            this.rows.add(row.h(20));
        }
        TextureLayer selected = project.layer();
        UITrackpad opacity = new UITrackpad((value) ->
        {
            editor.finishStroke();
            editor.session().edit(() -> selected.opacity.set(value.floatValue() / 100F));
        });
        opacity.integer().limit(0, 100, true).delayedInput().setValue(selected.opacity.get() * 100F);
        this.rows.add(UI.labelRow(UIKeys.CAMERA_PANELS_IMAGE_OPACITY, 65, opacity));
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
        super.render(context);
    }
}
