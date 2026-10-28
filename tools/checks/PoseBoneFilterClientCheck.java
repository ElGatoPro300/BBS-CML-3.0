import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.hud.HudRenderScope;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.ui.ValueBoneMarks;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPoseKeyframeFactory;
import mchorse.bbs_mod.ui.utils.pose.UIPoseBoneStringList;
import mchorse.bbs_mod.ui.utils.pose.UIPoseEditor;
import mchorse.bbs_mod.utils.ScreenshotRecorder;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** Exercises real editor widgets with injected preferences, leaving user settings untouched. */
public final class PoseBoneFilterClientCheck implements BBSAddonMod
{
    private boolean tested;

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
            {
                if (this.tested || client.getOverlay() != null) return;
                this.tested = true;
                boolean shaders = Iris.getIrisConfig().areShadersEnabled();
                String pack = Iris.getIrisConfig().getShaderPackName().orElse(null);
                try
                {
                    this.check(client, draw);
                    if (Boolean.getBoolean("bbs.pose.bones.shaders"))
                    {
                        Iris.getIrisConfig().setShaderPackName("ComplementaryReimagined_r5.9.3.zip");
                        Iris.getIrisConfig().setShadersEnabled(true);
                        Iris.getPipelineManager().destroyPipeline();
                        Iris.loadShaderpack();
                        Iris.getPipelineManager().preparePipeline(new NamespacedId("minecraft", "overworld"));
                        require(Iris.getCurrentPack().isPresent() && !Iris.isFallback(), "Shader pipeline failed");
                        this.check(client, draw);
                        System.out.println("PASS: checkmark opacity with shader pipeline loaded");
                    }
                    System.out.println("PASS: marked bones, search intersection, selection safety, group isolation, reload, hierarchy and 22 rendered languages");
                }
                catch (Throwable error)
                {
                    System.err.println("FAIL: pose bone filter");
                    error.printStackTrace();
                }
                finally
                {
                    Iris.getIrisConfig().setShaderPackName(pack);
                    Iris.getIrisConfig().setShadersEnabled(shaders);
                    client.scheduleStop();
                }
            }));
    }

    private void check(MinecraftClient client, DrawContext draw) throws Exception
    {
        ValueBoneMarks marks = new ValueBoneMarks("marks");
        ValueBoolean only = new ValueBoolean("only", false);
        UIBaseMenu menu = new UIBaseMenu() {};
        UIRenderingContext rendering = new UIRenderingContext(draw);
        menu.context.setup(rendering);
        menu.resize(800, 600);
        UIPoseEditor editor = new UIPoseEditor(marks, only);
        menu.getRoot().add(editor);
        editor.set(12, 12, 390, 550);
        Pose pose = new Pose();
        editor.setPose(pose, "player");
        Model model = new Model(null);
        ModelGroup root = new ModelGroup("root");
        root.children.add(new ModelGroup("head"));
        root.children.add(new ModelGroup("arm"));
        root.children.add(new ModelGroup("leg"));
        root.children.add(new ModelGroup("disabled"));
        model.topGroups.add(root);
        model.initialize();
        editor.fillGroups(model, null, true, List.of("disabled"));
        menu.getRoot().resize();
        List<String> original = List.copyOf(editor.groups.getList());
        require(!original.contains("disabled"), "Disabled bone was restored by filtering");
        editor.boneFilter.toggleBone("head");
        editor.boneFilter.toggleBone("arm");
        editor.groups.setCurrent(List.of("arm", "leg"));
        editor.boneFilter.toggle.callback.accept(editor.boneFilter.toggle);
        require(editor.groups.getList().equals(List.of("head", "arm")), "Marked view lost model order");
        require(editor.groups.getCurrent().equals(List.of("arm")), "Hidden selection remained editable");
        require(editor.transform.getTransform() == pose.get("arm"), "Controls do not follow visible selection");
        editor.groupsSearch.filter("arm", true);
        require(editor.groups.getVisibleList().equals(List.of("arm")), "Search did not intersect marks");
        editor.boneFilter.toggleBone("arm");
        require(editor.groups.getVisibleList().isEmpty() && editor.groups.getCurrent().isEmpty(), "Unmarked bone stayed selected");
        require(editor.transform.getTransform() == null, "Empty filter still edits a hidden bone");
        editor.groupsSearch.filter("", true);
        require(editor.groups.getVisibleList().equals(List.of("head")), "Clearing search lost the mark filter");
        editor.boneFilter.toggle();
        require(editor.groups.getList().equals(original), "Full hierarchy order was not restored");
        editor.boneFilter.toggle();
        editor.selectBone("leg");
        require(!only.get() && editor.groups.getCurrentFirst().equals("leg"), "Viewport selection did not reveal an unmarked bone");
        editor.setPose(new Pose(), "other");
        editor.fillGroups(model, null, true, List.of("disabled"));
        editor.boneFilter.toggle();
        require(editor.groups.getList().isEmpty(), "Marks leaked between pose groups");
        require(marks.marked("player").equals(Set.of("head")), "Changing groups erased saved marks");
        this.layout(menu);
        this.reload(menu, model, marks, only);
        this.languages(client, draw, menu, rendering, editor, model);
    }

    private void layout(UIBaseMenu menu)
    {
        Pose pose = new Pose();
        for (int i = 0; i < 80; i++) pose.get("bone_" + i);
        UIPoseKeyframeFactory factory = new UIPoseKeyframeFactory(new Keyframe<>("0", KeyframeFactories.POSE, 0F, pose), new UIKeyframes(null));
        menu.getRoot().add(factory);
        for (int height : new int[] {400, 180, 110, 650})
        {
            factory.set(420, 12, 400, height);
            menu.getRoot().resize();
            require(Math.abs(factory.poseEditor.groupsSearch.area.ey() - factory.area.ey()) <= 6, "Mark controls broke full-height layout");
            require(factory.scroll.scroll.scrollSize <= factory.scroll.area.h, "Mark controls brought back outer scrolling");
        }
        menu.getRoot().remove(factory);
    }

    private void reload(UIBaseMenu menu, Model model, ValueBoneMarks marks, ValueBoolean only) throws Exception
    {
        Path path = Files.createTempFile("bbs-pose-filter-", ".json");
        try
        {
            Files.writeString(path, DataToString.toString(marks.toData(), true));
            ValueBoneMarks loaded = new ValueBoneMarks("loaded");
            loaded.fromData(DataParser.parse(Files.readString(path)));
            UIPoseEditor reopened = new UIPoseEditor(loaded, only);
            menu.getRoot().add(reopened);
            reopened.setPose(new Pose(), "player");
            reopened.fillGroups(model, null, true, List.of("disabled"));
            require(reopened.groups.getList().equals(List.of("head")), "Reopened editor lost persisted marks/filter");
            menu.getRoot().remove(reopened);
        }
        finally
        {
            Files.delete(path);
        }
    }

    private void opacity(DrawContext draw, SimpleFramebuffer framebuffer, File folder, int width, int height)
    {
        UIBaseMenu menu = new UIBaseMenu() {};
        UIRenderingContext rendering = new UIRenderingContext(draw);
        menu.context.setup(rendering);
        menu.resize(width, height);
        UIPoseBoneStringList list = new UIPoseBoneStringList(null);
        list.marking("checked"::equals, bone -> {});
        list.fillFlat(List.of("unchecked", "checked"));
        list.background(0xFF000000);
        list.set(10, 10, 200, 100);
        menu.getRoot().add(list);
        menu.resize(width, height);
        framebuffer.setClearColor(0F, 0F, 0F, 1F);
        framebuffer.clear();
        framebuffer.beginWrite(true);
        RenderSystem.disableBlend();
        menu.renderMenu(rendering, -100, -100);
        rendering.executeRunnables();
        draw.draw();
        ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
        GL11.glReadPixels(0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        int row = list.scroll.scrollItemSize;
        int x = list.area.x + 4;
        int y = list.area.y + (row - 16) / 2;
        int dim = this.brightness(pixels, width, height, x, y);
        int full = this.brightness(pixels, width, height, x, y + row);
        require(dim >= 60 && dim <= 90, "Unchecked icon ignored 30 percent opacity: " + dim);
        require(full >= 240, "Checked icon lost full opacity: " + full);
        new ScreenshotRecorder(folder).takeScreenshot(new File(folder, "opacity.png"), width, height);
        System.out.println("PASS: GPU checkmark brightness unchecked=" + dim + " checked=" + full);
    }

    private int brightness(ByteBuffer pixels, int width, int height, int x, int y)
    {
        int brightest = 0;
        for (int dy = 0; dy < 16; dy++)
        {
            for (int dx = 0; dx < 16; dx++)
            {
                int index = ((height - 1 - y - dy) * width + x + dx) * 4;
                for (int channel = 0; channel < 3; channel++) brightest = Math.max(brightest, Byte.toUnsignedInt(pixels.get(index + channel)));
            }
        }
        return brightest;
    }

    /** The 1.21.4 RenderLayer hook restores the declared offscreen target after font draws. */
    private static final class NativeSurface extends Framebuffer
    {
        private final SimpleFramebuffer target;

        private NativeSurface(SimpleFramebuffer target)
        {
            this.target = target;
        }

        @Override
        public void apply()
        {
            this.target.beginWrite(true);
        }
    }

    private void languages(MinecraftClient client, DrawContext draw, UIBaseMenu menu, UIRenderingContext rendering, UIPoseEditor editor, Model model)
    {
        String language = BBSModClient.getLanguageKey();
        double scale = client.getWindow().getScaleFactor();
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        ProjectionType sorting = RenderSystem.getProjectionType();
        int width = client.getWindow().getFramebufferWidth();
        int height = client.getWindow().getFramebufferHeight();
        SimpleFramebuffer framebuffer = new SimpleFramebuffer(width, height, true);
        NativeSurface surface = new NativeSurface(framebuffer);
        menu.resize(width, height);
        client.getWindow().setScaleFactor(1D);
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0F, width, height, 0F, 1000F, 21000F), ProjectionType.ORTHOGRAPHIC);
        File folder = new File("../build/PoseBoneFilterClientCheck/" + (Iris.getIrisConfig().areShadersEnabled() ? "screenshots-shaders" : "screenshots"));
        try (HudRenderScope scope = new HudRenderScope())
        {
            scope.bindSurface(surface);
            RenderSystem.getModelViewStack().translate(0F, 0F, -11000F);
            this.opacity(draw, framebuffer, folder, width, height);
            for (String locale : new String[] {"en_us", "es_es", "ar_ar", "az_az", "de_de", "fa_ir", "fr_fr", "he_il", "hu_hu", "id_id", "ko_kr", "pl_pl", "pt_br", "pt_pt", "ru_ru", "th_th", "tr_tr", "uk_ua", "ur_pk", "vi_vn", "zh_cn", "zh_tw"})
            {
                BBSModClient.reloadLanguage(locale);
                require(!UIKeys.POSE_BONES_EMPTY.get().startsWith("bbs."), "Missing empty message: " + locale);
                require(!UIKeys.POSE_BONES_FILTER_MARKED_TOOLTIP.get().startsWith("bbs."), "Missing filter label: " + locale);
                require(!UIKeys.POSE_BONES_MARK_TOOLTIP.get().startsWith("bbs."), "Missing mark help: " + locale);
                draw.draw();
                framebuffer.beginWrite(true);
                framebuffer.setClearColor(0.04F, 0.06F, 0.09F, 1F);
                framebuffer.clear();
                framebuffer.beginWrite(true);
                draw.getMatrices().push();
                try
                {
                    menu.renderMenu(rendering, -100, -100);
                    menu.context.tooltip.set(menu.context, editor.boneFilter.toggle);
                    editor.boneFilter.toggle.renderTooltip(menu.context, editor.boneFilter.toggle.area);
                    menu.context.batcher.textShadow(UIKeys.POSE_BONES_MARK_TOOLTIP.get(), 12, height - 20, -1);
                    rendering.executeRunnables();
                    draw.draw();
                    new ScreenshotRecorder(folder).takeScreenshot(new File(folder, locale + ".png"), width, height);
                    framebuffer.clear();
                    framebuffer.beginWrite(true);
                    menu.renderMenu(rendering, -100, -100);
                    menu.context.tooltip.set(menu.context, editor.groups);
                    editor.groups.renderTooltip(menu.context, editor.groups.area);
                    rendering.executeRunnables();
                    draw.draw();
                    new ScreenshotRecorder(folder).takeScreenshot(new File(folder, locale + "-help.png"), width, height);
                    if (locale.equals("en_us") || locale.equals("es_es"))
                    {
                        editor.setPose(new Pose(), "player");
                        editor.fillGroups(model, null, true, List.of("disabled"));
                        menu.resize(width, height);
                        framebuffer.clear();
                        framebuffer.beginWrite(true);
                        menu.renderMenu(rendering, -100, -100);
                        rendering.executeRunnables();
                        draw.draw();
                        new ScreenshotRecorder(folder).takeScreenshot(new File(folder, locale + "-marked.png"), width, height);
                        editor.boneFilter.toggle();
                        framebuffer.clear();
                        framebuffer.beginWrite(true);
                        menu.renderMenu(rendering, -100, -100);
                        rendering.executeRunnables();
                        draw.draw();
                        new ScreenshotRecorder(folder).takeScreenshot(new File(folder, locale + "-all.png"), width, height);
                        editor.boneFilter.toggle();
                        editor.setPose(new Pose(), "other");
                        editor.fillGroups(model, null, true, List.of("disabled"));
                    }
                }
                finally
                {
                    draw.getMatrices().pop();
                }
            }
        }
        finally
        {
            BBSModClient.reloadLanguage(language);
            client.getWindow().setScaleFactor(scale);
            RenderSystem.setProjectionMatrix(projection, sorting);
            surface.delete();
            framebuffer.delete();
            client.getFramebuffer().beginWrite(true);
        }
    }
}
