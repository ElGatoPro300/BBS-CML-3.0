import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.model.ArmBoneVisibilityScope;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.film.pov.PovHandFormEditor;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.utils.Pair;

import net.minecraft.block.Blocks;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;

import org.joml.Matrix4f;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/** Actual first-person mesh/stencil picking, shared editor origins, gesture undo and orbit fallback. */
public final class PovClientCheckHands
{
    public static void verify(UIBaseMenu menu, UIRenderingContext rendering, DrawContext draw, SimpleFramebuffer output,
        Path folder, int width, int height) throws Exception
    {
        for (String id : new String[] {"player/steve", "emoticons/steve"})
        {
            ModelForm original = new ModelForm();
            original.model.set(id);
            BodyPart camera = new BodyPart("0");
            BlockForm block = new BlockForm();
            block.blockState.set(Blocks.REDSTONE_BLOCK.getDefaultState());
            camera.setForm(block);
            camera.transform.get().translate.set(0F, 0.5F, 0F);
            camera.transform.get().scale.set(0.18F);
            original.parts.add(camera);
            BodyPart pendant = new BodyPart("1");
            pendant.bone.set(ModelFormRenderer.getModel(original).fpMain.group);
            ModelForm shared = new ModelForm();
            shared.model.set(id);
            pendant.setForm(shared);
            pendant.transform.get().translate.set(0F, 0.7F, 0F);
            pendant.transform.get().scale.set(0.15F);
            original.parts.add(pendant);
            AtomicReference<Form> accepted = new AtomicReference<>();
            UIFormPalette palette = UIFormPalette.open(menu.main, true, original, value -> accepted.set(FormUtils.copy(value)));
            UIIcon mode = PovHandFormEditor.configure(palette);
            menu.resize(width, height);
            Area area = palette.editor.sidebars.getPreviewArea();
            ModelForm edited = (ModelForm) palette.editor.form;
            BodyPart editedPendant = edited.parts.getAllTyped().get(1);
            Matrix4f parent = palette.editor.renderer.collectMatrices(edited, 0F).get(editedPendant.bone.get()).matrix();
            editedPendant.transform.get().fromMatrix(new Matrix4f(parent).invert()
                .mul(new Matrix4f().translate(0.35F, -0.05F, -1.3F).rotateY((float) Math.PI).scale(0.18F)));
            render(menu, rendering, draw, output, area.mx(), area.my());
            Pick pick = findArm(palette.editor.renderer.getStencil(), edited);
            Area viewport = palette.editor.renderer.area;
            float scale = BBSModClient.getGUIScale();
            int x = viewport.x + (int) (pick.x / scale);
            int y = viewport.y + viewport.h - 1 - (int) (pick.y / scale);
            render(menu, rendering, draw, output, x, y);
            Pair<Form, String> actual = palette.editor.renderer.getStencil().getPicked();
            if (actual == null || actual.a != edited || !actual.b.equals(pick.bone))
            {
                throw new AssertionError("Native first-person stencil did not pick the actual displayed arm: " + id + ", expected=" + pick.bone + ", actual=" + actual);
            }
            menu.context.mouseButton = 0;
            palette.editor.renderer.subMouseClicked(menu.context);
            UIPropTransform transform = palette.editor.editor.getPoseGizmoTransform();
            if (transform == null || transform.getTransform() == null) throw new AssertionError("Picked hand bone has no native pose gizmo target");
            MatrixCache matrices = palette.editor.renderer.collectMatrices(edited, 0F);
            Matrix4f expected = matrices.get(actual.b).matrix();
            if (expected == null || !palette.editor.getOriginMatrix(0F).equals(expected, 0.0001F))
            {
                throw new AssertionError("Native gizmo origin did not use first-person hand placement");
            }
            float before = transform.getTransform().translate.x;
            transform.preCallback();
            transform.getTransform().translate.x += 0.25F;
            transform.postCallback();
            render(menu, rendering, draw, output, x, y);
            palette.editor.undo();
            if (poseX(edited, actual.b) != before) throw new AssertionError("Hand pose gesture undo failed");
            palette.editor.redo();
            if (poseX(edited, actual.b) != before + 0.25F) throw new AssertionError("Hand pose gesture redo failed");
            if (!actual.b.equals(palette.editor.editor.getPoseEditor().getGroup())) throw new AssertionError("Undo/redo lost the selected hand bone and its gizmo target");
            render(menu, rendering, draw, output, x, y);
            try (NativeImage image = ScreenshotRecorder.takeScreenshot(output))
            {
                image.writeTo(folder.resolve(id.startsWith("player") ? "hand-editor-cubic.png" : "hand-editor-bobj.png"));
            }
            mode.callback.accept(mode);
            render(menu, rendering, draw, output, width / 2, height / 2);
            if (palette.editor.renderer.hasPreviewScene()) throw new AssertionError("Native hand/orbit mode control did not switch previews");
            verifyBody(palette.editor.renderer.getStencil(), edited);
            palette.exit();
            if (accepted.get() == null || ((ModelForm) accepted.get()).pose.get().transforms.get(actual.b).translate.x != before + 0.25F
                || !original.pose.get().transforms.isEmpty())
            {
                throw new AssertionError("Finishing the native hand editor lost edits or mutated its original source");
            }
            palette.removeFromParent();
        }
        System.out.println("PASS: actual Cubic/BOBJ first-person form editor, mesh/stencil arm picking, gizmo placement, pose gesture undo/redo and palette completion");
    }

    private record Pick(int x, int y, String bone)
    {}

    private static float poseX(ModelForm form, String bone)
    {
        return form.pose.get().transforms.containsKey(bone) ? form.pose.get().transforms.get(bone).translate.x : 0F;
    }

    @SuppressWarnings("unchecked")
    private static Pick findArm(StencilFormFramebuffer stencil, ModelForm root) throws Exception
    {
        Field field = StencilFormFramebuffer.class.getDeclaredField("indexMap");
        field.setAccessible(true);
        Map<Integer, Pair<Form, String>> ids = (Map<Integer, Pair<Form, String>>) field.get(stencil);
        Texture texture = stencil.getFramebuffer().getMainTexture();
        ModelInstance model = ModelFormRenderer.getModel(root);
        Pick found = null;
        int arm = 0;
        int other = 0;
        int child = 0;
        int pendantHead = 0;
        try (RenderPassState state = new RenderPassState(); NativeImage image = new NativeImage(texture.width, texture.height, false))
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.id);
            image.loadFromTextureImage(0, false);
            for (int y = 2; y < image.getHeight() - 2; y++)
            {
                for (int x = 2; x < image.getWidth() - 2; x++)
                {
                    int pixel = image.getColor(x, y);
                    Pair<Form, String> pair = ids.get(pixel & 0xFFFFFF);
                    if ((pixel >>> 24) != 255 || pair == null || pair.a == null) continue;
                    if (pair.a != root)
                    {
                        child++;
                        if (pair.a instanceof ModelForm && pair.b.equals("head")) pendantHead++;
                    }
                    else if (ArmBoneVisibilityScope.belongs(model.getModel().getBone(pair.b), model.fpMain.group)
                        || ArmBoneVisibilityScope.belongs(model.getModel().getBone(pair.b), model.fpOffhand.group))
                    {
                        arm++;
                        if (found == null && interior(image, x, y, pixel)) found = new Pick(x, y, pair.b);
                    }
                    else other++;
                }
            }
        }
        if (found == null || arm < 10 || other != 0 || child < 1 || pendantHead < 1)
        {
            throw new AssertionError("FP stencil must paint both arm-only model geometry and camera accessories: model=" + root.model.get()
                + ", arm=" + arm + ", body=" + other + ", child=" + child + ", shared-model accessory head=" + pendantHead);
        }
        return found;
    }

    private static boolean interior(NativeImage image, int x, int y, int pixel)
    {
        for (int dy = -2; dy <= 2; dy++)
        {
            for (int dx = -2; dx <= 2; dx++)
            {
                if (image.getColor(x + dx, y + dy) != pixel) return false;
            }
        }
        return true;
    }

    private static void verifyBody(StencilFormFramebuffer stencil, ModelForm root) throws Exception
    {
        Texture texture = stencil.getFramebuffer().getMainTexture();
        int head = stencil.indexOf(root, "head");
        int pixels = 0;
        try (RenderPassState state = new RenderPassState(); NativeImage image = new NativeImage(texture.width, texture.height, false))
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.id);
            image.loadFromTextureImage(0, false);
            for (int y = 0; y < image.getHeight(); y++)
            {
                for (int x = 0; x < image.getWidth(); x++)
                {
                    int color = image.getColor(x, y);
                    if ((color >>> 24) == 255 && (color & 0xFFFFFF) == head && head != 0) pixels++;
                }
            }
        }
        if (pixels < 10) throw new AssertionError("Returning to ordinary orbit preview lost full-body stencil geometry: " + root.model.get());
    }

    private static void render(UIBaseMenu menu, UIRenderingContext rendering, DrawContext draw, SimpleFramebuffer target, int x, int y)
    {
        target.setClearColor(0.05F, 0.07F, 0.1F, 1F);
        target.clear(false);
        target.beginWrite(true);
        menu.renderMenu(rendering, x, y);
        int menuTarget = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        rendering.executeRunnables();
        int runnableTarget = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        draw.draw();
        if (GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) != target.fbo)
        {
            throw new AssertionError("Native hand stencil returned to a different framebuffer: expected=" + target.fbo
                + ", menu=" + menuTarget + ", runnables=" + runnableTarget + ", draw=" + GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING));
        }
    }
}
