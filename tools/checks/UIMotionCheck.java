import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.animation.Easing;
import mchorse.bbs_mod.ui.utils.animation.UIAnimatedValue;
import mchorse.bbs_mod.ui.utils.animation.UIAnimation;
import mchorse.bbs_mod.utils.VideoRecorder;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.gui.DrawContext;

import org.joml.Matrix3x2f;

import org.lwjgl.openal.AL10;

import java.lang.reflect.Method;

/** Development regression for motion policy, opacity scopes and deferred close ownership. */
public final class UIMotionCheck implements BBSAddonMod
{
    private boolean tested;

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) throws Exception
    {
        ValueBoolean original = BBSSettings.uiAnimations;
        try
        {
            BBSSettings.uiAnimations = new ValueBoolean("motion_check", true);
            int[] finished = {0};
            UIAnimation animation = new UIAnimation(40F, Easing.LINEAR).onFinish(forward -> finished[0]++);
            animation.forward();
            Thread.sleep(80L);
            require(animation.update() == 1F, "A slow frame stretched a transition beyond its duration");
            animation.update();
            require(finished[0] == 1, "Completion fired more than once");
            animation.backward();
            BBSSettings.uiAnimations.set(false);
            require(animation.getValue() == 0F && animation.isClosed() && !animation.isAnimating(),
                "Immediate mode retained an intermediate state");
            animation.update();
            animation.update();
            require(finished[0] == 2, "Disabling motion lost or repeated completion");
            BBSSettings.uiAnimations.set(true);
            require(animation.update() == 0F, "Re-enabling motion resumed a completed transition");
            UIAnimatedValue position = new UIAnimatedValue();
            require(position.update(10F) == 10F, "Initial position moved unexpectedly");
            require(position.update(50F) < 50F, "Position change did not animate");
            BBSSettings.uiAnimations.set(false);
            require(position.update(50F) == 50F, "Immediate mode left a notification moving");
            System.out.println("PASS: elapsed-time animation, single completion, immediate mode and retargeted positions");
        }
        finally
        {
            BBSSettings.uiAnimations = original;
        }
    }

    private static void renderChecks(DrawContext draw)
    {
        Boolean original = BBSSettings.uiAnimations.getRuntimeValue();
        try
        {
            BBSSettings.uiAnimations.setRuntimeValue(true);
            UIBaseMenu menu = new UIBaseMenu() {};
            menu.context.setup(new UIRenderingContext(draw));
            menu.resize(800, 600);
            UIContext context = menu.context;
            context.setMouse(75, 85);
            context.pushViewport(menu.viewport);
            Matrix3x2f matrix = new Matrix3x2f(draw.getMatrices());
            float[] observed = {1F};
            UIElement element = new UIElement()
            {
                @Override
                public void render(UIContext frame)
                {
                    observed[0] = frame.batcher.getOpacity();
                }
            };
            element.renderAnimated(context);
            require(observed[0] < 1F && context.batcher.getOpacity() == 1F, "Entrance opacity leaked");
            context.batcher.setOpacity(0.5F);
            element.restartAppearance();
            element.renderAnimated(context);
            require(observed[0] == 0.5F, "Nested entrances multiplied opacity");
            context.batcher.setOpacity(1F);
            UIElement throwing = new UIElement()
            {
                @Override
                public void render(UIContext frame)
                {
                    throw new IllegalStateException("Expected fixture exception");
                }
            };
            try
            {
                throwing.renderAnimated(context);
            }
            catch (IllegalStateException expected)
            {}
            require(context.batcher.getOpacity() == 1F && context.mouseX == 75 && context.mouseY == 85
                && matrix.equals(draw.getMatrices(), 0.00001F),
                "Motion changed input coordinates, matrices or opacity after an exception");

            int[] closed = {0};
            UIOverlayPanel panel = new UIOverlayPanel(UIKeys.CONFIG_TITLE);
            panel.onClose(event -> closed[0]++);
            UIOverlay overlay = UIOverlay.addOverlay(context, panel, 300, 200);
            panel.close();
            panel.close();
            BBSSettings.uiAnimations.setRuntimeValue(false);
            panel.render(context);
            context.runDeferred();
            overlay.closeItself();
            require(closed[0] == 1 && !overlay.hasParent(), "Closing an overlay ran callbacks twice");

            UIContextMenu popup = new UIContextMenu()
            {
                @Override
                public boolean isEmpty()
                {
                    return false;
                }

                @Override
                public void setMouse(UIContext frame)
                {}
            };
            BBSSettings.uiAnimations.setRuntimeValue(true);
            menu.overlay.add(popup);
            popup.removeFromParent();
            require(!popup.isEnabled() && popup.hasParent(), "Closing popup still accepts input");
            BBSSettings.uiAnimations.setRuntimeValue(false);
            popup.render(context);
            menu.overlay.remove(popup);
            menu.overlay.add(popup);
            context.runDeferred();
            require(popup.hasParent() && popup.isEnabled(), "Old deferred close removed a reopened popup");
            popup.removeFromParent();
            require(!popup.hasParent(), "Immediate popup close was deferred");
            context.popViewport();
            System.out.println("PASS: opacity restoration, stable input/matrices, single overlay close and popup reuse");
        }
        finally
        {
            BBSSettings.uiAnimations.setRuntimeValue(original);
        }
    }

    private static void audioChecks() throws ReflectiveOperationException
    {
        VideoRecorder recorder = BBSModClient.getVideoRecorder();
        Method mute = VideoRecorder.class.getDeclaredMethod("setPlaybackMuted", boolean.class);
        mute.setAccessible(true);
        boolean previous = recorder.isPlaybackMuted();
        float gain = AL10.alGetListenerf(AL10.AL_GAIN);
        try
        {
            mute.invoke(recorder, true);
            require(recorder.isPlaybackMuted() && AL10.alGetListenerf(AL10.AL_GAIN) == 0F,
                "Export playback was not muted");
            mute.invoke(recorder, false);
            require(!recorder.isPlaybackMuted() && AL10.alGetListenerf(AL10.AL_GAIN) == 1F,
                "Export playback volume was not restored");
            System.out.println("PASS: export playback mute and volume restoration");
        }
        finally
        {
            mute.invoke(recorder, previous);
            AL10.alListenerf(AL10.AL_GAIN, gain);
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
            {
                if (!this.tested && client.getOverlay() == null)
                {
                    this.tested = true;
                    try
                    {
                        renderChecks(draw);
                        audioChecks();
                    }
                    catch (Throwable error)
                    {
                        System.err.println("FAIL: interface motion regression");
                        error.printStackTrace();
                        System.exit(1);
                    }
                    finally
                    {
                        client.scheduleStop();
                    }
                }
            }));
    }
}
