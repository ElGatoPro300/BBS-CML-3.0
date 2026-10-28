import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.client.hud.HudRenderScope;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.data.DataParser;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.PixelReadScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.ui.UIValueFactory;
import mchorse.bbs_mod.settings.values.core.ValueForm;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.ui.ValueBoneMarks;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.UIFormUndoHandler;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeTrackLayout;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPoseKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.ui.utils.pose.UIPoseBoneStringList;
import mchorse.bbs_mod.ui.utils.pose.UIPoseEditor;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.undo.UndoManager;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Modern deferred-GUI regression using the same undo, filter and track behavior contracts. */
public final class MergeCommonUiClientCheck implements BBSAddonMod
{
    private static ModelForm child(ModelForm owner, String name)
    {
        ModelForm form = new ModelForm();
        form.trackName.set(name);
        BodyPart part = new BodyPart("");
        part.setForm(form);
        owner.parts.addBodyPart(part);
        return form;
    }

    private int markRow;
    private static final Link TEXTURE = Link.assets("textures/pixel.png");
    private boolean tested;

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }

    private static UIFormUndoHandler handler(ValueGroup group)
    {
        UIBaseMenu menu = new UIBaseMenu() {};
        UIElement element = new UIElement();
        menu.getRoot().add(element);
        UIFormUndoHandler handler = new UIFormUndoHandler(element);
        group.preCallback(handler::handlePreValues);
        return handler;
    }

    private static void snapshots()
    {
        for (boolean initial : new boolean[] {false, true})
        {
            for (boolean after : new boolean[] {false, true})
            {
                ValueGroup group = new ValueGroup("");
                ValueLink texture = new ValueLink("texture", initial ? TEXTURE : null);
                group.add(texture);
                UIFormUndoHandler handler = handler(group);
                UndoManager<ValueGroup> history = handler.getUndoManager();
                texture.set(after ? TEXTURE : null);
                handler.submitUndo();
                require(history.getTotalUndos() == (initial == after ? 0 : 1), "Nullable texture no-op/change classification");
                if (initial != after)
                {
                    require(history.undo(group), "Missing texture undo");
                    require(Objects.equals(texture.get(), initial ? TEXTURE : null), "Texture undo lost nullable state");
                    require(history.redo(group), "Missing texture redo");
                    require(Objects.equals(texture.get(), after ? TEXTURE : null), "Texture redo lost nullable state");
                }
                handler.submitUndo();
                require(history.getTotalUndos() == (initial == after ? 0 : 1), "Duplicate history on subsequent frame");
            }
        }
        for (boolean initial : new boolean[] {false, true})
        {
            ValueGroup group = new ValueGroup("");
            ValueForm form = new ValueForm("form");
            group.add(form);
            if (initial) form.set(new ModelForm());
            UIFormUndoHandler handler = handler(group);
            form.set(initial ? null : new ModelForm());
            handler.submitUndo();
            require(handler.getUndoManager().getTotalUndos() == 1, "Nullable form change was discarded");
            handler.getUndoManager().undo(group);
            require((form.get() != null) == initial, "Form undo");
            handler.getUndoManager().redo(group);
            require((form.get() != null) != initial, "Form redo");
        }
        ValueGroup group = new ValueGroup("");
        ValueLink texture = new ValueLink("texture", TEXTURE);
        ValueForm form = new ValueForm("form");
        form.set(new ModelForm());
        group.add(texture);
        group.add(form);
        UIFormUndoHandler handler = handler(group);
        texture.set(null);
        form.set(null);
        handler.submitUndo();
        require(handler.getUndoManager().getTotalUndos() == 1, "Compound clear must be a single history step");
        handler.getUndoManager().undo(group);
        require(TEXTURE.equals(texture.get()) && form.get() != null, "Compound undo");
        handler.getUndoManager().redo(group);
        require(texture.get() == null && form.get() == null, "Compound redo");
        int size = handler.getUndoManager().getTotalUndos();
        texture.set(TEXTURE);
        texture.set(null);
        handler.submitUndo();
        require(handler.getUndoManager().getTotalUndos() == size, "Transient edit returning to null created history");
        System.out.println("PASS: null/null, value/null, null/value, unchanged values, form clear/restore and compound undo/redo");
    }

    private void boneState(UIRenderingContext rendering) throws Exception
    {
        ValueBoneMarks marks = new ValueBoneMarks("marks");
        ValueBoolean only = new ValueBoolean("only", false);
        UIBaseMenu menu = new UIBaseMenu() {};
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
        menu.renderMenu(rendering, -100, -100);
        rendering.executeRunnables();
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

    private void tracks(UIRenderingContext rendering)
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
        menu.renderMenu(rendering, -100, -100);
        rendering.executeRunnables();
    }

    private static UIKeyframeSheet sheet(String path, ModelForm form)
    {
        KeyframeChannel<Boolean> channel = new KeyframeChannel<>(path, KeyframeFactories.BOOLEAN);
        channel.add(new Keyframe<>("0", KeyframeFactories.BOOLEAN, 0F, true));
        return new UIKeyframeSheet(0x7CCAC7, false, channel, form.visible);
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

    private boolean visible(UIKeyframeDopeSheet graph, UIKeyframeSheet sheet)
    {
        return graph.getSheet(graph.getDopeSheetY(sheet) + (int) graph.getTrackHeight() / 2) == sheet;
    }

    private void opacity(Framebuffer target, int width, int height, double scale)
    {
        target.apply();
        GL11.glClearColor(0F, 0F, 0F, 1F);
        target.clear();
        FormRenderCommands.get().getHudGui().render(target, (float) (width / scale), (float) (height / scale), batcher ->
        {
            UIRenderingContext rendering = new UIRenderingContext(batcher.getContext());
            rendering.batcher = batcher;
            UIBaseMenu menu = new UIBaseMenu() {};
            menu.context.setup(rendering);
            menu.resize(800, 600);
            UIPoseBoneStringList list = new UIPoseBoneStringList(null);
            list.marking("checked"::equals, bone -> {});
            list.fillFlat(List.of("unchecked", "checked"));
            list.background(0xFF000000);
            list.set(10, 10, 200, 100);
            menu.getRoot().add(list);
            menu.resize(800, 600);
            this.markRow = list.scroll.scrollItemSize;
            menu.renderMenu(rendering, -100, -100);
            rendering.executeRunnables();
        });
        target.apply();
        ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
        try (PixelReadScope read = new PixelReadScope())
        {
            GL11.glReadPixels(0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        }
        int y = 10 + (this.markRow - 16) / 2;
        int dim = this.brightness(pixels, width, height, scale, 14, y);
        int full = this.brightness(pixels, width, height, scale, 14, y + this.markRow);
        require(dim >= 60 && dim <= 90, "Unchecked mark must retain 30 percent alpha: " + dim);
        require(full >= 240, "Checked mark must retain full alpha: " + full);
        System.out.println("PASS: deferred GUI checkmark alpha unchecked=" + dim + " checked=" + full);
    }

    private int brightness(ByteBuffer pixels, int width, int height, double scale, int x, int y)
    {
        int max = 0;
        for (int dy = 0; dy < 16 * scale; dy++)
        {
            for (int dx = 0; dx < 16 * scale; dx++)
            {
                int index = ((height - 1 - (int) (y * scale) - dy) * width + (int) (x * scale) + dx) * 4;
                for (int c = 0; c < 3; c++) max = Math.max(max, Byte.toUnsignedInt(pixels.get(index + c)));
            }
        }
        return max;
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
        {
            if (this.tested || client.getOverlay() != null) return;
            this.tested = true;
            String language = BBSModClient.getLanguageKey();
            Framebuffer target = new Framebuffer().deleteTextures();
            Texture color = new Texture();
            int surfaceWidth = client.getWindow().getFramebufferWidth();
            int surfaceHeight = client.getWindow().getFramebufferHeight();
            double scale = client.getWindow().getScaleFactor();
            color.setSize(surfaceWidth, surfaceHeight);
            color.setFilter(GL11.GL_NEAREST);
            target.attach(color, GL30.GL_COLOR_ATTACHMENT0);
            try (HudRenderScope scope = new HudRenderScope())
            {
                snapshots();
                this.opacity(target, surfaceWidth, surfaceHeight, scale);
                FormRenderCommands.get().getHudGui().render(target, (float) (surfaceWidth / scale), (float) (surfaceHeight / scale), batcher ->
                {
                    UIRenderingContext rendering = new UIRenderingContext(batcher.getContext());
                    rendering.batcher = batcher;
                    try
                    {
                        this.boneState(rendering);
                        this.tracks(rendering);
                    }
                    catch (Exception error) { throw new RuntimeException(error); }
                });
                for (String locale : new String[] {"en_us", "es_es", "ar_ar", "az_az", "de_de", "fa_ir", "fr_fr", "he_il", "hu_hu", "id_id", "ko_kr", "pl_pl", "pt_br", "pt_pt", "ru_ru", "th_th", "tr_tr", "uk_ua", "ur_pk", "vi_vn", "zh_cn", "zh_tw"})
                {
                    BBSModClient.reloadLanguage(locale);
                    require(!UIKeys.POSE_BONES_FILTER_MARKED_TOOLTIP.get().startsWith("bbs."), "Missing filter translation: " + locale);
                    FormRenderCommands.get().getHudGui().render(target, (float) (surfaceWidth / scale), (float) (surfaceHeight / scale), batcher ->
                        batcher.text(UIKeys.POSE_BONES_FILTER_MARKED_TOOLTIP.get(), 10F, 10F));
                }
                System.out.println("PASS: modern merge UI undo, bone filters, nested channel folding, persistence and 22 rendered locales");
            }
            catch (Throwable error)
            {
                System.err.println("FAIL: modern merge UI contracts");
                error.printStackTrace();
            }
            finally
            {
                BBSModClient.reloadLanguage(language);
                target.delete();
                Framebuffer.bindMinecraft(client.getFramebuffer());
                client.scheduleStop();
            }
        }));
    }
}
