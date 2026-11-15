import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.window.NativeWindowSurface;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;
import mchorse.bbs_mod.ui.windows.DetachedWindow;
import mchorse.bbs_mod.ui.windows.DetachedWindowManager;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;

import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;

/** Paint and route real native-window input on a hidden shared GLFW context. */
public final class PovClientCheckBonusWindows
{
    public static void verify(String suffix) throws Exception
    {
        MinecraftClient client = MinecraftClient.getInstance();
        DetachedWindowManager manager = BBSModClient.getWindows();
        long primaryContext = GLFW.glfwGetCurrentContext();
        int primaryWidth = client.getWindow().getWidth();
        Constructor<DetachedWindow> constructor = DetachedWindow.class.getDeclaredConstructor(DetachedWindowManager.class, String.class);
        constructor.setAccessible(true);
        DetachedWindow window = constructor.newInstance(manager, UIKeys.WINDOWS_TITLE.get());
        boolean[] modifiers = {false};
        try
        {
            UIElement content = new UIElement()
            {
                @Override
                public void render(UIContext context)
                {
                    this.area.render(context.batcher, 0xff228844);
                    super.render(context);
                }
            };
            content.keys().register(new KeyCombo(UIKeys.WINDOWS_TITLE, GLFW.GLFW_KEY_F10), () ->
                modifiers[0] = Screen.hasShiftDown() && Screen.hasControlDown());
            Method install = DetachedWindow.class.getDeclaredMethod("installPanel", UIElement.class, UIFilmPanel.class, String.class);
            install.setAccessible(true);
            install.invoke(window, content, null, "editArea");
            Field input = DetachedWindow.class.getDeclaredField("input");
            input.setAccessible(true);
            NativeWindowSurface.Listener listener = (NativeWindowSurface.Listener) input.get(window);
            listener.key(GLFW.GLFW_KEY_LEFT_SHIFT, 0, GLFW.GLFW_PRESS, 0);
            listener.key(GLFW.GLFW_KEY_LEFT_CONTROL, 0, GLFW.GLFW_PRESS, 0);
            listener.key(GLFW.GLFW_KEY_F10, 0, GLFW.GLFW_PRESS, 0);
            listener.key(GLFW.GLFW_KEY_F10, 0, GLFW.GLFW_RELEASE, 0);
            listener.key(GLFW.GLFW_KEY_LEFT_CONTROL, 0, GLFW.GLFW_RELEASE, 0);
            listener.key(GLFW.GLFW_KEY_LEFT_SHIFT, 0, GLFW.GLFW_RELEASE, 0);
            window.render();
            require(modifiers[0], "Detached modifier queries did not reach the native input window");
            require(GLFW.glfwGetCurrentContext() == primaryContext, "Detached presentation retained its GL context");
            require(client.getWindow().getWidth() == primaryWidth, "Detached rendering leaked its logical window size");
            try (DetachedWindowManager.Scope scope = manager.scope(window, true))
            {
                require(client.getFramebuffer() == window.getRenderer().getFramebuffer(), "Native framebuffer hook did not select the detached target");
                require(client.getWindow().getWidth() == window.getNativeWidth(), "Native window-size hook did not select the detached viewport");
            }
            try (NativeImage image = ScreenshotRecorder.takeScreenshot(window.getRenderer().getFramebuffer()))
            {
                int pixel = image.getColor(image.getWidth() / 2, image.getHeight() / 2);
                require(((pixel >> 8) & 255) > 100, "Detached window failed to paint its native panel");
                image.writeTo(Path.of(System.getenv("BBS_POV_CHECK_RESULT")).getParent().resolve("bonus-window-" + suffix + ".png"));
            }
        }
        finally
        {
            Method destroy = DetachedWindow.class.getDeclaredMethod("destroy");
            destroy.setAccessible(true);
            destroy.invoke(window);
        }
        require(GLFW.glfwGetCurrentContext() == primaryContext && manager.getActive() == null,
            "Closing the native window leaked the scoped context");
        PovClientCheckWindowPresentation.verify();
        System.out.println("PASS: native shared GLFW window, framebuffer/size hooks, modifier input, panel paint and context cleanup; " + suffix);
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
