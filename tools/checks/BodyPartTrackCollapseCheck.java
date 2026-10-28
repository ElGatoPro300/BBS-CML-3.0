import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.settings.ui.UIValueFactory;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeTrackLayout;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.utils.ScreenshotRecorder;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Real nested track rows, clicks, selection and settings labels without user document writes. */
public final class BodyPartTrackCollapseCheck implements BBSAddonMod
{
    private boolean tested;

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }

    private static UIKeyframeTrackLayout.TrackGroup group(List<UIKeyframeElement> elements, String id)
    {
        for (UIKeyframeElement element : elements)
        {
            if (element instanceof UIKeyframeTrackLayout.TrackGroup track)
            {
                if (track.id.equals(id)) return track;
                UIKeyframeTrackLayout.TrackGroup child = group(track.children, id);
                if (child != null) return child;
            }
        }
        return null;
    }

    private static ModelForm child(ModelForm owner, String name)
    {
        ModelForm form = new ModelForm();
        form.trackName.set(name);
        BodyPart part = new BodyPart("");
        part.setForm(form);
        owner.parts.addBodyPart(part);
        return form;
    }

    private static UIKeyframeSheet sheet(String path, ModelForm form)
    {
        KeyframeChannel<Boolean> channel = new KeyframeChannel<>(path, KeyframeFactories.BOOLEAN);
        channel.add(new Keyframe<>("0", KeyframeFactories.BOOLEAN, 0F, true));
        return new UIKeyframeSheet(0x7CCAC7, false, channel, form.visible);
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
                    if (Boolean.getBoolean("bbs.bodyparts.shaders"))
                    {
                        Iris.getIrisConfig().setShaderPackName("ComplementaryReimagined_r5.9.3.zip");
                        Iris.getIrisConfig().setShadersEnabled(true);
                        Iris.getPipelineManager().destroyPipeline();
                        Iris.loadShaderpack();
                        Iris.getPipelineManager().preparePipeline(new NamespacedId("minecraft", "overworld"));
                        require(Iris.getCurrentPack().isPresent() && !Iris.isFallback(), "Shader pipeline failed");
                        this.check(client, draw);
                    }
                    System.out.println("PASS: independent body-part folding, deep descendants, row picking, selection, remembered defaults and 22 settings languages");
                }
                catch (Throwable error)
                {
                    System.err.println("FAIL: body-part track folding");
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

    private void check(MinecraftClient client, DrawContext draw)
    {
        ModelForm actor = new ModelForm();
        ModelForm parent = child(actor, "Parent");
        ModelForm child = child(parent, "Child");
        ModelForm grandchild = child(child, "Grandchild");
        ModelForm sibling = child(parent, "Sibling");
        ModelForm other = child(actor, "Other");
        List<UIKeyframeSheet> sheets = List.of(sheet("visible", actor), sheet("0/visible", parent),
            sheet("0/0/visible", child), sheet("0/0/0/visible", grandchild), sheet("0/1/visible", sibling), sheet("1/visible", other));
        List<UIKeyframeElement> elements = UIKeyframeTrackLayout.arrange(sheets, Map.of(), false);
        UIBaseMenu menu = new UIBaseMenu() {};
        UIRenderingContext rendering = new UIRenderingContext(draw);
        menu.context.setup(rendering);
        UIKeyframes editor = new UIKeyframes(null);
        editor.set(10, 45, 750, 400);
        menu.getRoot().add(editor);
        menu.resize(800, 600);
        UIKeyframeDopeSheet graph = editor.getDopeSheet();
        graph.replaceElements(elements);
        int row = (int) graph.getTrackHeight();
        int parentY = graph.getDopeSheetY(sheets.get(1)) - row * 2;
        menu.context.setMouse(editor.area.x + 5, parentY + row / 2, 0);
        require(graph.mouseClicked(menu.context), "Parent header did not accept click");
        require(group(elements, "body:0").collapsed, "Parent did not fold");
        require(!group(elements, "body:0/0").collapsed, "Child fold state was changed");
        require(!this.visible(graph, sheets.get(1)), "Parent's own channels stayed visible");
        for (int i : new int[] {0, 2, 3, 4, 5}) require(this.visible(graph, sheets.get(i)), "Independent descendant or sibling was hidden: " + i);
        graph.selectAll();
        require(!sheets.get(1).selection.hasAny() && sheets.get(2).selection.hasAny(), "Selection used different visibility from rendering");
        int childY = graph.getDopeSheetY(sheets.get(2)) - row * 2;
        menu.context.setMouse(editor.area.x + 15, childY + row / 2, 0);
        require(graph.mouseClicked(menu.context) && group(elements, "body:0/0").collapsed, "Nested child header was not clickable under folded parent");
        require(!this.visible(graph, sheets.get(2)) && this.visible(graph, sheets.get(3)), "Child folding hid grandchild channels");
        require(this.visible(graph, sheets.get(4)), "Child folding hid its sibling");
        Map<String, Boolean> remembered = new HashMap<>();
        UIKeyframeTrackLayout.remember(elements, remembered);
        List<UIKeyframeElement> rebuilt = UIKeyframeTrackLayout.arrange(sheets, remembered, true);
        require(group(rebuilt, "body:0").collapsed && group(rebuilt, "body:0/0").collapsed, "Folded groups were forgotten");
        require(!group(rebuilt, "body:0/1").collapsed, "Default overwrote remembered open group");
        List<UIKeyframeElement> closed = UIKeyframeTrackLayout.arrange(sheets, Map.of(), true);
        for (String id : new String[] {"body:0", "body:0/0", "body:0/0/0", "body:0/1", "body:1"}) require(group(closed, id).collapsed, "New body part ignored collapsed default: " + id);
        require(group(closed, ":appearance").getVisibleChildren().contains(sheets.getFirst()), "Default collapsed actor channels too");
        ValueBoolean saved = new ValueBoolean("body_parts_collapsed", false);
        saved.set(true);
        ValueBoolean reloaded = new ValueBoolean("body_parts_collapsed", false);
        reloaded.fromData(saved.toData());
        require(reloaded.get(), "Preference did not serialize");
        require(UIValueFactory.getValueLabelKey(BBSSettings.editorBodyPartsCollapsed).equals("bbs.config.appearance.body_parts_collapsed"), "Preference is not exposed under Appearance");
        graph.replaceElements(elements);
        this.capture(client, draw, menu, rendering, graph, closed);
    }

    private boolean visible(UIKeyframeDopeSheet graph, UIKeyframeSheet sheet)
    {
        return graph.getSheet(graph.getDopeSheetY(sheet) + (int) graph.getTrackHeight() / 2) == sheet;
    }

    private void capture(MinecraftClient client, DrawContext draw, UIBaseMenu menu, UIRenderingContext rendering,
        UIKeyframeDopeSheet graph, List<UIKeyframeElement> closed)
    {
        String language = BBSModClient.getLanguageKey();
        double scale = client.getWindow().getScaleFactor();
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        ProjectionType sorting = RenderSystem.getProjectionType();
        int width = client.getWindow().getFramebufferWidth();
        int height = client.getWindow().getFramebufferHeight();
        SimpleFramebuffer framebuffer = new SimpleFramebuffer(width, height, true);
        client.getWindow().setScaleFactor(1D);
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0F, width, height, 0F, 1000F, 21000F), ProjectionType.ORTHOGRAPHIC);
        UIToggle setting = UIValueFactory.booleanUI(BBSSettings.editorBodyPartsCollapsed, null);
        setting.set(10, 10, 700, 20);
        menu.getRoot().add(setting);
        File folder = new File("../build/BodyPartTrackCollapseCheck/" + (Iris.getIrisConfig().areShadersEnabled() ? "shaders" : "vanilla"));
        try
        {
            for (String locale : new String[] {"en_us", "es_es", "ar_ar", "az_az", "de_de", "fa_ir", "fr_fr", "he_il", "hu_hu", "id_id", "ko_kr", "pl_pl", "pt_br", "pt_pt", "ru_ru", "th_th", "tr_tr", "uk_ua", "ur_pk", "vi_vn", "zh_cn", "zh_tw"})
            {
                BBSModClient.reloadLanguage(locale);
                String key = UIValueFactory.getValueLabelKey(BBSSettings.editorBodyPartsCollapsed);
                require(!L10n.lang(key).get().equals(key) && !L10n.lang(key + "-comment").get().equals(key + "-comment"), "Missing setting translation: " + locale);
                menu.resize(width, height);
                this.draw(draw, menu, rendering, framebuffer);
                menu.context.tooltip.set(menu.context, setting);
                setting.renderTooltip(menu.context, setting.area);
                draw.draw();
                new ScreenshotRecorder(folder).takeScreenshot(new File(folder, locale + ".png"), width, height);
            }
            graph.replaceElements(closed);
            this.draw(draw, menu, rendering, framebuffer);
            new ScreenshotRecorder(folder).takeScreenshot(new File(folder, "all-closed.png"), width, height);
        }
        finally
        {
            BBSModClient.reloadLanguage(language);
            client.getWindow().setScaleFactor(scale);
            RenderSystem.setProjectionMatrix(projection, sorting);
            framebuffer.delete();
            client.getFramebuffer().beginWrite(true);
        }
    }

    private void draw(DrawContext draw, UIBaseMenu menu, UIRenderingContext rendering, SimpleFramebuffer framebuffer)
    {
        draw.draw();
        framebuffer.setClearColor(0.04F, 0.06F, 0.09F, 1F);
        framebuffer.clear();
        framebuffer.beginWrite(true);
        menu.renderMenu(rendering, -100, -100);
        rendering.executeRunnables();
        draw.draw();
    }
}
