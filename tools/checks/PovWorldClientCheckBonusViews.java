import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.ui.film.views.SceneViewContext;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.ui.film.views.SecondarySceneView;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pathways.HandRenderer;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;

import java.lang.reflect.Method;
import java.nio.file.Path;

/** Exercise the real before-primary secondary world pass with and without shader pipelines. */
public final class PovWorldClientCheckBonusViews
{
    private SecondarySceneView view;
    private WorldRenderingPipeline primary;
    private int captures;
    private SceneContext frame;
    private Position pose;

    public void steps(int tick) throws Exception
    {
        if (tick == 94 || tick == 224)
        {
            Camera camera = MinecraftClient.getInstance().gameRenderer.getCamera();
            Position pose = new Position();
            pose.point.set(camera.getPos().x, camera.getPos().y, camera.getPos().z);
            pose.angle.yaw = camera.getYaw() + 180F;
            pose.angle.pitch = camera.getPitch();
            this.pose = pose;
            this.primary = Iris.getPipelineManager().getPipelineNullable();
            this.view = SecondarySceneRenderer.get().openSecondaryView();
            this.view.requestFrame(pose, 160, 90, 60, context ->
            {
                this.captures++;
                this.frame = SceneViewContext.wrap((WorldRenderContext) context.nativeContext());
                try
                {
                    if (canRenderHands()) throw new AssertionError("The secondary world pass allowed primary POV hands");
                }
                catch (ReflectiveOperationException error)
                {
                    throw new IllegalStateException(error);
                }
            });
        }
        if (tick == 98 || tick == 228)
        {
            try
            {
                if (this.view.getStatus() != SecondarySceneView.Status.READY || this.view.getFrames() == 0 || this.captures == 0)
                    throw new AssertionError("The real secondary world pass did not complete: " + this.view.getStatus());
                if (Iris.getPipelineManager().getPipelineNullable() != this.primary)
                    throw new AssertionError("The secondary view replaced the primary shader pipeline");
                PovClientCheckSecondaryPicking.verify(this.frame, this.pose);
                try (NativeImage image = ScreenshotRecorder.takeScreenshot(this.view.getLastImage()))
                {
                    image.writeTo(Path.of(System.getenv("BBS_POV_CHECK_RESULT")).getParent()
                        .resolve(tick == 98 ? "bonus-secondary-vanilla.png" : "bonus-secondary-iris.png"));
                }
            }
            finally
            {
                this.view.close();
                this.view = null;
                this.captures = 0;
            }
            PovPlaybackFrame frame = PovPlaybackFrame.current(0F);
            if (frame != null && canRenderHands() != (frame.hands() && frame.replay().pov.hand.visible.interpolate(frame.tick(), true)))
                throw new AssertionError("Secondary hand suppression leaked into the primary POV");
            System.out.println("PASS: actual secondary world/camera adapter and primary pipeline restoration; shaders=" + (tick == 228));
        }
    }

    private static boolean canRenderHands() throws ReflectiveOperationException
    {
        Method method = HandRenderer.class.getDeclaredMethod("canRender", Camera.class, GameRenderer.class);
        method.setAccessible(true);
        GameRenderer renderer = MinecraftClient.getInstance().gameRenderer;
        return (boolean) method.invoke(HandRenderer.INSTANCE, renderer.getCamera(), renderer);
    }
}
