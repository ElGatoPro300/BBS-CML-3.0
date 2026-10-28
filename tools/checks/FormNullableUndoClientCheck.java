import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.core.ValueForm;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.forms.editors.UIFormUndoHandler;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.utils.undo.UndoManager;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

import java.util.Objects;

/** Nullable snapshots must be real undo operations, including the editor's render-time flush. */
public final class FormNullableUndoClientCheck implements BBSAddonMod
{
    private static final Link TEXTURE = Link.assets("textures/pixel.png");
    private boolean tested;

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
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

    private static void render(UIBaseMenu menu, DrawContext draw, SimpleFramebuffer target)
    {
        target.clear();
        target.beginWrite(true);
        UIRenderingContext rendering = new UIRenderingContext(draw);
        menu.context.setup(rendering);
        menu.renderMenu(rendering, -100, -100);
        rendering.executeRunnables();
        draw.draw();
    }

    private static void editor(DrawContext draw)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        ProjectionType sorter = RenderSystem.getProjectionType();
        double scale = client.getWindow().getScaleFactor();
        int width = client.getWindow().getFramebufferWidth();
        int height = client.getWindow().getFramebufferHeight();
        SimpleFramebuffer target = new SimpleFramebuffer(width, height, true);
        UIBaseMenu menu = new UIBaseMenu() {};
        menu.context.setup(new UIRenderingContext(draw));
        UIFormPalette palette = new UIFormPalette(ignored -> {});
        menu.getRoot().add(palette.full(menu.getRoot()));
        menu.resize(width, height);
        ModelForm source = new ModelForm();
        source.texture.set(TEXTURE);
        require(palette.editor.edit(source), "Unable to open real model form editor");
        palette.list.setVisible(false);
        palette.editor.setVisible(true);
        ModelForm edited = (ModelForm) palette.editor.form;
        try
        {
            draw.draw();
            client.getWindow().setScaleFactor(1D);
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0F, width, height, 0F, 1000F, 21000F), ProjectionType.ORTHOGRAPHIC);
            edited.texture.set(null, IValueListener.FLAG_UNMERGEABLE);
            render(menu, draw, target);
            require(edited.texture.get() == null, "Render reverted the clear");
            palette.editor.undo();
            render(menu, draw, target);
            require(TEXTURE.equals(edited.texture.get()), "Editor undo did not restore the texture");
            palette.editor.redo();
            render(menu, draw, target);
            require(edited.texture.get() == null, "Editor redo did not clear the texture");
            edited.texture.set(null);
            render(menu, draw, target);
            require(TEXTURE.equals(source.texture.get()), "Editor changed the source form");
            System.out.println("PASS: real UIFormEditor render after clearing texture, undo, redo and repeated null assignment");
        }
        finally
        {
            target.delete();
            RenderSystem.setProjectionMatrix(projection, sorter);
            client.getWindow().setScaleFactor(scale);
            client.getFramebuffer().beginWrite(true);
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
        {
            if (this.tested || client.getOverlay() != null) return;
            this.tested = true;
            try
            {
                snapshots();
                editor(draw);
            }
            catch (Throwable error)
            {
                System.err.println("FAIL: nullable form undo regression");
                error.printStackTrace();
            }
            finally
            {
                client.scheduleStop();
            }
        }));
    }
}
