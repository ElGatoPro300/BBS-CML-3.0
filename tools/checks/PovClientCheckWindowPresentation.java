import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.window.NativeWindowSurface;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.windows.DetachedWindow;
import mchorse.bbs_mod.ui.windows.DetachedWindowManager;

import org.lwjgl.BufferUtils;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** A blocked native swap must not stop client frames, input, resize or bounded frame publication. */
public final class PovClientCheckWindowPresentation
{
    public static void verify() throws Exception
    {
        long clientThread = Thread.currentThread().threadId();
        long primaryContext = GLFW.glfwGetCurrentContext();
        Constructor<DetachedWindow> constructor = DetachedWindow.class.getDeclaredConstructor(DetachedWindowManager.class, String.class);
        constructor.setAccessible(true);
        DetachedWindow window = constructor.newInstance(BBSModClient.getWindows(), "presentation-fixture");
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicLong swapThread = new AtomicLong();
        AtomicInteger painted = new AtomicInteger();
        AtomicInteger presentedRed = new AtomicInteger();
        AtomicInteger swaps = new AtomicInteger();
        Object presenter = field(window.getRenderer(), "presenter").get(window.getRenderer());
        Thread worker = (Thread) field(presenter, "thread").get(presenter);
        try
        {
            NativeWindowSurface original = window.getSurface();
            NativeWindowSurface proxy = (NativeWindowSurface) Proxy.newProxyInstance(NativeWindowSurface.class.getClassLoader(),
                new Class<?>[] {NativeWindowSurface.class}, (object, method, args) ->
                {
                    if (method.getName().equals("swap"))
                    {
                        swapThread.set(Thread.currentThread().threadId());
                        entered.countDown();
                        if (!release.await(3L, TimeUnit.SECONDS)) throw new AssertionError("The client never released the blocked swap");
                        ByteBuffer pixel = BufferUtils.createByteBuffer(4);
                        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, 0);
                        GL11.glReadPixels(10, 10, 1, 1, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixel);
                        swaps.incrementAndGet();
                        presentedRed.set(Byte.toUnsignedInt(pixel.get(0)));
                    }
                    return method.invoke(original, args);
                });
            field(presenter, "surface").set(presenter, proxy);
            UIElement content = new UIElement()
            {
                @Override
                public void render(UIContext context)
                {
                    int red = 40 + painted.incrementAndGet();
                    this.area.render(context.batcher, 0xff008844 | red << 16);
                    super.render(context);
                }
            };
            Method install = DetachedWindow.class.getDeclaredMethod("installPanel", UIElement.class, UIFilmPanel.class, String.class);
            install.setAccessible(true);
            install.invoke(window, content, null, "editArea");
            window.render();
            require(entered.await(3L, TimeUnit.SECONDS), "The presentation worker did not reach swap");
            require(swapThread.get() != clientThread, "Native swap ran on the client thread");
            GLFW.glfwSetWindowSize(window.getHandle(), 400, 240);
            long start = System.nanoTime();
            for (int i = 0; i < 12; i++)
            {
                field(window.getRenderer(), "nextFrame").setLong(window.getRenderer(), 0L);
                window.render();
            }
            require(System.nanoTime() - start < 1000000000L, "Publishing frames waited for a blocked native swap");
            require(painted.get() > 1 && painted.get() <= 4, "Detached frame backlog was not bounded to three copies");
            require(window.getRenderer().getFramebuffer().textureWidth == 400, "Resize was blocked by native presentation");
            require(GLFW.glfwGetCurrentContext() == primaryContext, "Worker presentation changed the client's GL context");
            int expectedRed = 40 + painted.get();
            release.countDown();
            long deadline = System.nanoTime() + 3000000000L;
            while (presentedRed.get() != expectedRed && System.nanoTime() < deadline)
            {
                Thread.sleep(2L);
            }
            require(presentedRed.get() == expectedRed && swaps.get() >= 2,
                "The worker did not present the latest complete resized texture");
        }
        finally
        {
            release.countDown();
            Method destroy = DetachedWindow.class.getDeclaredMethod("destroy");
            destroy.setAccessible(true);
            destroy.invoke(window);
        }
        require(!worker.isAlive(), "Destroying the native window left its presentation thread alive");
        require(GLFW.glfwGetCurrentContext() == primaryContext, "Native window shutdown changed the client context");
        System.out.println("PASS: blocked worker swap, bounded latest-frame copies, responsive client/resize, shared GPU pixels and joined shutdown");
    }

    private static Field field(Object target, String name) throws Exception
    {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
