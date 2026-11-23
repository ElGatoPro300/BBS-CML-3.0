package mchorse.bbs_mod.ui.dashboard.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.textures.TextureProject;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.textures.TextureFiles;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.resources.Pixels;

import org.joml.Vector2i;

import java.io.File;
import java.io.IOException;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Document commands and IO orchestration; the canvas owns no file-system policy. */
public class UITextureEditor extends UIPixelsEditor
{
    private Link texture;
    private final ModelForm previewModel = new ModelForm();
    private String previewMaterial = "";

    public String getPreviewMaterial()
    {
        return this.previewMaterial;
    }

    public void setPreviewMaterial(String name)
    {
        this.previewMaterial = name;
    }
    private Consumer<Link> saveCallback;
    private Consumer<Link> renameCallback;
    private Predicate<Link> saveTargetAllowed = (link) -> true;

    public ModelForm getPreviewModel()
    {
        return this.previewModel;
    }

    public void openSaveOverlay()
    {
        this.openSaveOverlay(() -> {});
    }

    public void openSaveOverlay(Runnable onSaved)
    {
        this.finishStroke();
        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(UIKeys.TEX_SAVE_AS, UIKeys.TEXTURES_SAVE,
            (path) -> this.saveTexture(path, onSaved));
        UIOverlay.addOverlay(this.getContext(), panel);
        String path = Link.isAssets(this.texture) && this.texture.path.endsWith(".png") ? this.texture.toString()
            : Link.assets("textures/" + StringUtils.removeExtension(StringUtils.fileName(this.texture.path)) + ".png").toString();
        panel.text.setText(path);
        panel.text.textbox.selectFilename();
    }

    public void saveCurrentTexture()
    {
        this.saveCurrentTexture(() -> {});
    }

    public void saveCurrentTexture(Runnable onSaved)
    {
        this.finishStroke();
        if (this.texture != null && Link.isAssets(this.texture) && this.texture.path.endsWith(".png"))
        {
            this.saveTexture(this.texture.toString(), onSaved);
        }
        else
        {
            this.openSaveOverlay(onSaved);
        }
    }

    public void openResizeOverlay()
    {
        if (this.session() == null) return;
        TextureProject project = this.session().project;
        UIOverlay.addOverlay(this.getContext(), new UIResizeTextureOverlayPanel(project.width.get(), project.height.get(), (request) ->
        {
            this.finishStroke();
            try
            {
                this.session().edit(() ->
                {
                    project.resize(request.width(), request.height(), request.scale(), request.anchorX(), request.anchorY());
                    project.animated.set(false);
                });
                this.session().selection = null;
                this.syncSize();
            }
            catch (RuntimeException e)
            {
                this.getContext().notifyError(UIKeys.GENERAL_ERROR);
            }
        }), 400, 255);
    }

    public void openExtractOverlay()
    {
        if (this.session() != null)
        {
            UIOverlay.addOverlay(this.getContext(), new UITextureExtractOverlayPanel(this.texture, this.getPixels()), 250, 260);
        }
    }

    public UITextureEditor saveCallback(Consumer<Link> callback)
    {
        this.saveCallback = callback;
        return this;
    }

    public UITextureEditor renameCallback(Consumer<Link> callback)
    {
        this.renameCallback = callback;
        return this;
    }

    public void saveTargetAllowed(Predicate<Link> predicate)
    {
        this.saveTargetAllowed = predicate;
    }

    public Link getTexture()
    {
        return this.texture;
    }

    public void setTextureLink(Link texture)
    {
        this.texture = texture;
    }

    public boolean isDirty()
    {
        return this.session() != null && this.session().history.isDirty();
    }

    public void fillColor(Vector2i pixel, Color color, boolean replace)
    {
        this.fillAt(pixel, color.getARGBColor(), replace);
    }

    private void saveTexture(String path, Runnable onSaved)
    {
        Link link = Link.create(path == null ? "" : path.trim());
        File file = BBSMod.getAssetsPath(link.path);
        if (!Link.isAssets(link) || !link.path.endsWith(".png") || !TextureFiles.isInsideAssets(file))
        {
            this.getContext().notifyError(UIKeys.TEXTURES_SAVE_WRONG_PATH);
            return;
        }
        if (!this.saveTargetAllowed.test(link))
        {
            this.getContext().notifyError(UIKeys.GENERAL_ERROR);
            return;
        }
        if (!link.equals(this.texture) && file.exists())
        {
            UIOverlay.addOverlay(this.getContext(), new UIConfirmOverlayPanel(UIKeys.GENERAL_SAVE,
                UIKeys.TEXTURES_OVERWRITE.format(link.toString()), (confirmed) ->
                {
                    if (confirmed) this.writeTexture(link, onSaved);
                }));
        }
        else
        {
            this.writeTexture(link, onSaved);
        }
    }

    private void writeTexture(Link link, Runnable onSaved)
    {
        try
        {
            TextureProjectIO.save(this.session(), this.texture, link);
            this.session().history.markSaved();
            if (!link.equals(this.texture))
            {
                this.texture = link;
                if (this.renameCallback != null) this.renameCallback.accept(link);
            }
            if (this.saveCallback != null) this.saveCallback.accept(link);
            this.getContext().notifySuccess(UIKeys.TEXTURES_EXPORT_OVERLAY_SUCCESS.format(StringUtils.fileName(link.path)));
            onSaved.run();
        }
        catch (IOException | RuntimeException e)
        {
            e.printStackTrace();
            this.getContext().notifyError(UIKeys.TEXTURES_EXPORT_OVERLAY_ERROR.format(link.toString()));
        }
    }

    /** Transfers the decoded native image to the document and releases it immediately. */
    public void setDocument(Link texture, Pixels pixels, boolean ignoreNative)
    {
        this.texture = texture;
        try
        {
            this.setSession(new TextureEditSession(TextureProjectIO.open(texture, pixels, UIKeys.TEX_LAYER_DEFAULT.format(1).get(), ignoreNative)));
        }
        catch (IOException e)
        {
            throw new IllegalArgumentException("Unable to open the texture project", e);
        }
        finally
        {
            pixels.delete();
        }
    }

    @Override
    public void closeDocument()
    {
        super.closeDocument();
        this.saveCallback = null;
        this.renameCallback = null;
    }
}
