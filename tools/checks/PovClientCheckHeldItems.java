import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.film.pov.PovHeldItemPalette;
import mchorse.bbs_mod.ui.film.pov.PovHeldItemPreviewScene;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.utils.Pair;

import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import org.joml.Matrix4f;

import org.lwjgl.opengl.GL11;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

/** Mesh selection, native gizmo gestures and one-shot palette completion for both held-item sides. */
public final class PovClientCheckHeldItems
{
    public static void verify(UIBaseMenu menu, UIRenderingContext rendering, DrawContext draw,
        SimpleFramebuffer target, Path folder, int width, int height) throws Exception
    {
        for (boolean left : new boolean[] {false, true})
        {
            ItemForm original = new ItemForm();
            original.stack.set(new ItemStack(Items.REDSTONE_BLOCK));
            ModelForm arms = new ModelForm();
            arms.model.set("player/steve");
            ItemForm other = new ItemForm();
            other.stack.set(new ItemStack(Items.DIAMOND));
            AtomicReference<ItemForm> accepted = new AtomicReference<>();
            PovHeldItemPreviewScene scene = new PovHeldItemPreviewScene(arms, other, left);
            PovHeldItemPalette untouched = PovHeldItemPalette.open(menu.main, original, scene, accepted::set);
            untouched.exit();
            require(accepted.get() == null, "Opening/closing a held-item editor authored an unchanged timeline sample");
            PovHeldItemPalette palette = PovHeldItemPalette.open(menu.main, original, scene, accepted::set);
            menu.resize(width, height);
            ItemForm edited = (ItemForm) palette.editor.form;
            Area viewport = palette.editor.renderer.area;
            PovClientCheckHands.render(menu, rendering, draw, target, viewport.mx(), viewport.my());
            int[] pick = pick(palette.editor.renderer.getStencil(), edited);
            float scale = BBSModClient.getGUIScale();
            int x = viewport.x + (int) (pick[0] / scale);
            int y = viewport.y + viewport.h - 1 - (int) (pick[1] / scale);
            PovClientCheckHands.render(menu, rendering, draw, target, x, y);
            Pair<Form, String> actual = palette.editor.renderer.getStencil().getPicked();
            require(actual != null && actual.a == edited && actual.b.isEmpty(), "Held-item mesh did not resolve to its native form gizmo: "
                + actual + ", pointer=" + x + "/" + y + ", pixel=" + pick[0] + "/" + pick[1] + ", viewport=" + viewport);
            menu.context.mouseButton = 0;
            palette.editor.renderer.subMouseClicked(menu.context);
            Matrix4f placement = PovHeldItemPreviewScene.placement(edited, left);
            require(palette.editor.editor.getOriginMatrix(0F).equals(placement, 0.0001F), "Held-item gizmo disagreed with drawn placement");
            require(left ? placement.m30() < 0F : placement.m30() > 0F, "Held item was placed on the wrong physical side");
            UIPropTransform transform = palette.editor.editor.getEditableTransform();
            transform.preCallback();
            transform.getTransform().translate.x += 0.2F;
            transform.postCallback();
            PovClientCheckHands.render(menu, rendering, draw, target, x, y);
            palette.editor.undo();
            require(edited.transform.get().translate.x == 0F, "Held-item native gesture undo failed");
            palette.editor.redo();
            require(edited.transform.get().translate.x == 0.2F, "Held-item native gesture redo failed");
            PovClientCheckHands.render(menu, rendering, draw, target, x, y);
            try (NativeImage image = ScreenshotRecorder.takeScreenshot(target))
            {
                image.writeTo(folder.resolve(left ? "held-item-left.png" : "held-item-right.png"));
            }
            palette.exit();
            require(accepted.get() != null && accepted.get().transform.get().translate.x == 0.2F
                && original.transform.get().translate.x == 0F && !palette.hasParent(), "Held-item completion lost edits or mutated its source");
            require(FormUtils.getRoot(accepted.get()) == accepted.get(), "Held-item editing retained a temporary form parent");
        }
        System.out.println("PASS: actual main/off held-item mesh picking, handed placement, native gizmo origin/gesture undo/redo and unchanged/edited palette completion");
    }

    private static int[] pick(StencilFormFramebuffer stencil, ItemForm item) throws Exception
    {
        Texture texture = stencil.getFramebuffer().getMainTexture();
        int id = stencil.indexOf(item, "");
        int[] found = null;
        int count = 0;
        try (RenderPassState state = new RenderPassState(); NativeImage image = new NativeImage(texture.width, texture.height, false))
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.id);
            image.loadFromTextureImage(0, false);
            for (int y = 2; y < image.getHeight() - 2; y++)
            {
                for (int x = 2; x < image.getWidth() - 2; x++)
                {
                    int pixel = image.getColor(x, y);
                    if (pixel >>> 24 == 255 && (pixel & 0xFFFFFF) == id && id != 0)
                    {
                        count++;
                        if (found == null && image.getColor(x - 2, y) == pixel && image.getColor(x + 2, y) == pixel
                            && image.getColor(x, y - 2) == pixel && image.getColor(x, y + 2) == pixel) found = new int[] {x, y};
                    }
                }
            }
        }
        require(found != null && count > 50, "Native held-item stencil contained no selectable geometry: " + count);
        return found;
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
