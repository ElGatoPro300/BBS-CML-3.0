package mchorse.bbs_mod.ui.dashboard.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.textures.undo.ImageSnapshot;
import mchorse.bbs_mod.ui.dashboard.textures.undo.ImageSnapshotUndo;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageFolderOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.textures.TextureFiles;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.resources.FloodFill;
import mchorse.bbs_mod.utils.resources.Pixels;

import org.joml.Vector2i;

import java.io.File;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class UITextureEditor extends UIPixelsEditor
{
    private Link texture;
    private boolean dirty;
    private ImageSnapshot saved;

    private Consumer<Link> saveCallback;
    private Consumer<Link> renameCallback;
    private Predicate<Link> saveTargetAllowed = (link) -> true;

    public UITextureEditor()
    {
        super();
    }

    /** Opens the save path prompt. */
    public void openSaveOverlay()
    {
        this.openSaveOverlay(() -> {});
    }

    public void openSaveOverlay(Runnable onSaved)
    {
        this.finishStroke();
        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(
            UIKeys.GENERAL_EXPORT, UIKeys.TEXTURES_SAVE, (path) -> this.saveTexture(path, onSaved)
        );

        UIOverlay.addOverlay(this.getContext(), panel);
        panel.text.setText(this.texture.toString());
        panel.text.textbox.selectFilename();
    }

    public void openResizeOverlay()
    {
        Pixels pixels = this.getPixels();

        if (pixels == null)
        {
            return;
        }

        UIOverlay.addOverlay(this.getContext(), new UIResizeTextureOverlayPanel(
            pixels.width, pixels.height, (size) -> this.resizeImage(size.x, size.y)
        ));
    }

    private void resizeImage(int width, int height)
    {
        this.finishStroke();
        Pixels pixels = this.getPixels();
        width = MathUtils.clamp(width, 1, 4096);
        height = MathUtils.clamp(height, 1, 4096);

        if (pixels == null || (pixels.width == width && pixels.height == height))
        {
            return;
        }

        ImageSnapshot before = new ImageSnapshot(pixels);
        Pixels resized = Pixels.fromSize(width, height);

        resized.drawPixels(pixels, 0, 0, width, height, 0, 0, pixels.width, pixels.height);
        this.undoManager.pushUndo(new ImageSnapshotUndo(before, new ImageSnapshot(resized), this::replacePixels));
        this.replacePixels(resized);
        this.dirty();
    }

    /** Opens the extract frames overlay. */
    public void openExtractOverlay()
    {
        if (this.getTexture() == null || this.getPixels() == null)
        {
            return;
        }
        UIOverlay.addOverlay(this.getContext(), new UITextureExtractOverlayPanel(this.getTexture(), this.getPixels()), 200, 231);
    }

    public UITextureEditor saveCallback(Consumer<Link> saveCallback)
    {
        this.saveCallback = saveCallback;

        return this;
    }

    public void saveTargetAllowed(Predicate<Link> saveTargetAllowed)
    {
        this.saveTargetAllowed = saveTargetAllowed;
    }

    /**
     * Notifies the owning tab after a successful Save As. Other open documents
     * are protected by the save-target predicate before any file is written.
     */
    public UITextureEditor renameCallback(Consumer<Link> renameCallback)
    {
        this.renameCallback = renameCallback;

        return this;
    }

    public Link getTexture()
    {
        return this.texture;
    }

    public boolean isDirty()
    {
        return this.dirty;
    }

    public void dirty()
    {
        this.setDirty(true);
    }

    public void setDirty(boolean dirty)
    {
        this.dirty = dirty;

        if (!dirty && this.getPixels() != null)
        {
            this.saved = new ImageSnapshot(this.getPixels());
        }
    }

    @Override
    protected void wasChanged()
    {
        this.dirty();
    }

    @Override
    protected void historyChanged()
    {
        this.dirty = this.saved == null || !this.saved.matches(this.getPixels());
    }

    @Override
    public void closeDocument()
    {
        super.closeDocument();
        this.saved = null;
        this.saveCallback = null;
        this.renameCallback = null;
    }

    public void setTextureLink(Link link)
    {
        this.texture = link;
    }

    public void fillColor(Vector2i pixel, Color color, boolean colorReplace)
    {
        this.finishStroke();
        Pixels pixels = this.getPixels();

        if (pixels == null || this.undoManager == null)
        {
            return;
        }

        Color target = pixels.getColor(pixel.x, pixel.y);
        int replacement = color.getARGBColor();

        if (target == null || target.getARGBColor() == replacement)
        {
            return;
        }

        int targetColor = target.getARGBColor();
        Color replacementColor = new Color().set(replacement, true);
        ImageSnapshot before = new ImageSnapshot(pixels);

        if (colorReplace)
        {
            for (int y = 0; y < pixels.height; y++)
            {
                for (int x = 0; x < pixels.width; x++)
                {
                    if (pixels.getColor(x, y).getARGBColor() == targetColor)
                    {
                        pixels.setColor(x, y, replacementColor);
                    }
                }
            }
        }
        else
        {
            FloodFill.fill(pixels.width, pixels.height, pixel.x, pixel.y,
                (index) -> pixels.getColor(index % pixels.width, index / pixels.width).getARGBColor(),
                (index) -> pixels.setColor(index % pixels.width, index / pixels.width, replacementColor));
        }

        this.undoManager.pushUndo(new ImageSnapshotUndo(before, new ImageSnapshot(pixels), this::replacePixels));
        this.updateTexture();
        this.dirty();
    }

    private void saveTexture(String path, Runnable onSaved)
    {
        Link link = Link.create(path == null ? "" : path.trim());

        if (!Link.isAssets(link) || !link.path.endsWith(".png"))
        {
            this.getContext().notifyError(UIKeys.TEXTURES_SAVE_WRONG_PATH);

            return;
        }

        File file = BBSMod.getAssetsPath(link.path);

        if (!TextureFiles.isInsideAssets(file))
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
            UIOverlay.addOverlay(this.getContext(), new UIConfirmOverlayPanel(
                UIKeys.GENERAL_SAVE, UIKeys.TEXTURES_OVERWRITE.format(link.toString()), (confirmed) ->
                {
                    if (confirmed)
                    {
                        this.writeTexture(link, file, onSaved);
                    }
                }));
        }
        else
        {
            this.writeTexture(link, file, onSaved);
        }
    }

    private void writeTexture(Link link, File file, Runnable onSaved)
    {
        Pixels pixels = this.getPixels();

        try
        {
            TextureFiles.writePixels(pixels, file, true);
            UIMessageFolderOverlayPanel panel = new UIMessageFolderOverlayPanel(
                UIKeys.TEXTURES_EXPORT_OVERLAY_TITLE,
                UIKeys.TEXTURES_EXPORT_OVERLAY_SUCCESS.format(file.getName()),
                file.getParentFile()
            );

            panel.folder.tooltip(UIKeys.TEXTURES_EXPORT_OVERLAY_OPEN_FOLDER, Direction.LEFT);

            UIOverlay.addOverlay(this.getContext(), panel);

            this.setDirty(false);

            if (!link.equals(this.texture))
            {
                this.texture = link;

                if (this.renameCallback != null)
                {
                    this.renameCallback.accept(link);
                }
            }

            if (this.saveCallback != null)
            {
                this.saveCallback.accept(link);
            }

            onSaved.run();
        }
        catch (Exception e)
        {
            e.printStackTrace();

            this.getContext().notifyError(UIKeys.TEXTURES_EXPORT_OVERLAY_ERROR.format(file.getName()));
        }
    }

    /**
     * Transfers ownership of the supplied native pixel buffer to this editor.
     */
    public void setDocument(Link link, Pixels pixels)
    {
        this.texture = link;

        this.fillPixels(pixels);
        this.setDirty(false);
        this.setEditing(true);
    }

    @Override
    protected Texture getRenderTexture(UIContext context)
    {
        return this.isEditing() ? super.getRenderTexture(context) : context.render.getTextures().getTexture(this.texture);
    }
}
