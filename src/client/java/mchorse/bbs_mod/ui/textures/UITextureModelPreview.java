package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.textures.PixelRegion;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.forms.editors.utils.UIFormRenderer;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.utils.resources.Pixels;

import org.lwjgl.opengl.GL11;

import java.util.UUID;
import java.util.function.Supplier;

/** A private texture alias previews edits without replacing the source texture in the world. */
public final class UITextureModelPreview extends UIElement
{
    private final Supplier<UITextureEditor> current;
    private final Link alias = new Link("bbs", "texture-preview/" + UUID.randomUUID());
    private Texture frameTexture;
    private UITextureEditor seen;
    private long generation = -1L;
    private PixelRegion region;
    private final UIFormRenderer renderer = new UIFormRenderer();

    public UITextureModelPreview(Supplier<UITextureEditor> current)
    {
        this.current = current;
        this.renderer.relative(this).w(1F).h(1F, -24);
        UIButton choose = new UIButton(UIKeys.FORMS_EDITOR_MODEL_PICK_MODEL, (button) ->
        {
            UITextureEditor editor = this.current.get();
            if (editor == null)
            {
                return;
            }
            ModelForm model = editor.getPreviewModel();
            UIListOverlayPanel list = new UIListOverlayPanel(UIKeys.FORMS_EDITOR_MODEL_MODELS, (name) -> model.model.set(name));
            list.addValues(BBSModClient.getModels().getAvailableKeys());
            list.list.list.sort();
            list.setValue(model.model.get());
            UIOverlay.addOverlay(this.getContext(), list);
        });
        choose.relative(this).y(1F, -22).w(1F).h(20);
        this.add(this.renderer, choose);
    }

    public void release()
    {
        BBSModClient.getTextures().textures.remove(this.alias);
        if (this.frameTexture != null)
        {
            this.frameTexture.delete();
            this.frameTexture = null;
        }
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

    @Override
    public void render(UIContext context)
    {
        UITextureEditor editor = this.current.get();
        if (editor == null)
        {
            return;
        }
        ModelForm model = editor.getPreviewModel();

        if (editor.getPreviewMaterial().isEmpty()) model.texture.set(this.alias);
        else model.materials.ensure(editor.getPreviewMaterial()).texture.set(this.alias);
        this.renderer.form = model;
        editor.session().pixels();
        Texture texture = editor.session().surface.texture();
        if (editor.session().project.animated.get())
        {
            PixelRegion visible = editor.visibleRegion();
            long version = editor.session().surface.generation();
            if (this.frameTexture == null || this.seen != editor || this.generation != version || !visible.equals(this.region))
            {
                this.release();
                Pixels pixels = Pixels.fromSize(visible.width(), visible.height());
                pixels.drawPixels(editor.getPixels(), 0, 0, visible.width(), visible.height(), visible.x(), visible.y(),
                    visible.x() + visible.width(), visible.y() + visible.height());
                this.frameTexture = Texture.textureFromPixels(pixels, GL11.GL_NEAREST);
                this.seen = editor;
                this.generation = version;
                this.region = visible;
            }
            texture = this.frameTexture;
        }
        else if (this.frameTexture != null)
        {
            this.release();
        }
        BBSModClient.getTextures().textures.put(this.alias, texture);
        try
        {
            super.render(context);
        }
        finally
        {
            BBSModClient.getTextures().textures.remove(this.alias);
        }
    }
}
