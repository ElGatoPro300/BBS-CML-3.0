import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.views.FreeViewInteraction;
import mchorse.bbs_mod.ui.film.views.GizmoViewState;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Detect even a single input-time gizmo draw into another view's framebuffer. */
public final class PovClientCheckSecondaryPicking
{
    private static final class DashboardHost extends UIDashboard
    {
        @Override
        protected void registerPanels()
        {}

        @Override
        public void openWelcomeWizard()
        {}
    }

    private static final class FilmHost extends UIFilmPanel
    {
        FilmHost()
        {
            super(new DashboardHost());
        }

        @Override
        public void fill(Film film)
        {
            this.data = film;
        }
    }

    public static void verify(SceneContext scene, Position pose) throws Exception
    {
        MinecraftClient client = MinecraftClient.getInstance();
        int width = client.getWindow().getFramebufferWidth();
        int height = client.getWindow().getFramebufferHeight();
        GizmoViewState previous = Gizmo.INSTANCE.captureView();
        boolean axes = UIBaseMenu.renderAxes;
        try (RenderPassState state = new RenderPassState())
        {
            SimpleFramebuffer primary = new SimpleFramebuffer(width, height, true, false);
            Constructor<FreeViewInteraction> constructor = FreeViewInteraction.class.getDeclaredConstructor(UIFilmPanel.class, Area.class);
            constructor.setAccessible(true);
            FilmHost film = new FilmHost();
            film.fill(new Film());
            Area area = new Area(0, 0, width, height);
            FreeViewInteraction interaction = constructor.newInstance(film, area);
            try
            {
                UIBaseMenu menu = new UIBaseMenu() {};
                menu.main.add(film);
                menu.width = width;
                menu.height = height;
                menu.context.setup(new UIRenderingContext(new DrawContext(client, client.getBufferBuilders().getEntityVertexConsumers())));
                menu.context.mouseX = width / 2;
                menu.context.mouseY = height / 2;
                menu.context.mouseButton = 0;
                Method capture = FreeViewInteraction.class.getDeclaredMethod("capture", SceneContext.class, Position.class, int.class, int.class);
                capture.setAccessible(true);
                capture.invoke(interaction, scene, pose, width, height);
                MatrixStack placement = new MatrixStack();
                placement.translate(0D, 0D, -3D);
                Gizmo.INSTANCE.captureVisual(placement);
                UIBaseMenu.renderAxes = true;
                primary.setClearColor(0.12F, 0.18F, 0.24F, 1F);
                RenderSystem.disableScissor();
                RenderSystem.colorMask(true, true, true, true);
                primary.clear(false);
                primary.beginWrite(true);
                try (NativeImage before = ScreenshotRecorder.takeScreenshot(primary))
                {
                    Method click = FreeViewInteraction.class.getDeclaredMethod("mouseClicked", UIContext.class);
                    click.setAccessible(true);
                    if (!(boolean) click.invoke(interaction, menu.context)) throw new AssertionError("Secondary click was not processed");
                    menu.context.batcher.flush();
                    try (NativeImage after = ScreenshotRecorder.takeScreenshot(primary))
                    {
                        if (differentPixels(before, after) != 0) throw new AssertionError("Secondary picking painted into the primary framebuffer");
                    }
                    /* Positive control: a visible gizmo must change this same target. */
                    primary.beginWrite(true);
                    Gizmo.INSTANCE.renderInterface(menu.context,
                        new Matrix4f().perspective((float) Math.toRadians(70D), width / (float) height, 0.05F, 100F), area);
                    menu.context.batcher.flush();
                    try (NativeImage drawn = ScreenshotRecorder.takeScreenshot(primary))
                    {
                        if (differentPixels(before, drawn) == 0) throw new AssertionError("Gizmo regression check had no visible positive control");
                    }

                    /* A deselected view must discard its old placement without clearing the primary view. */
                    Field localPlacement = FreeViewInteraction.class.getDeclaredField("gizmoState");
                    localPlacement.setAccessible(true);
                    localPlacement.set(interaction, Gizmo.INSTANCE.captureView());
                    Method render = FreeViewInteraction.class.getDeclaredMethod("render", UIContext.class);
                    render.setAccessible(true);
                    render.invoke(interaction, menu.context);
                    GizmoViewState deselected = (GizmoViewState) localPlacement.get(interaction);
                    if (deselected.hasLastRenderMatrix() || deselected.hasLastSphereMatrix())
                    {
                        throw new AssertionError("Deselected secondary view retained its previous gizmo placement");
                    }
                    if (!Gizmo.INSTANCE.captureView().hasLastRenderMatrix())
                    {
                        throw new AssertionError("Secondary deselection cleared the primary gizmo placement");
                    }
                }
            }
            finally
            {
                interaction.close();
                primary.delete();
            }
        }
        finally
        {
            Gizmo.INSTANCE.restoreView(previous);
            UIBaseMenu.renderAxes = axes;
        }
        System.out.println("PASS: secondary click isolation, visible gizmo control and stale placement removal after deselection");
    }

    private static int differentPixels(NativeImage before, NativeImage after)
    {
        int changed = 0;
        for (int y = 0; y < before.getHeight(); y++)
        {
            for (int x = 0; x < before.getWidth(); x++)
            {
                if (before.getColor(x, y) != after.getColor(x, y)) changed++;
            }
        }
        return changed;
    }
}
