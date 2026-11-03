import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.value.ValueKeyCombo;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.keys.KeyAction;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;
import mchorse.bbs_mod.ui.utils.keys.Keybind;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** Run with check_java_fixture.run_fixture(client=True); no user files or worlds are modified. */
public final class UnboundKeybindCheck implements BBSAddonMod
{
    private boolean tested;

    private static final class DashboardHost extends UIDashboard
    {
        private int opened;

        @Override
        protected void registerPanels()
        {}

        @Override
        public void openWelcomeWizard()
        {}

        @Override
        public void openAsset()
        {
            this.opened += 1;
        }
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    private static void checkBindings()
    {
        KeyCombo combo = new KeyCombo(IKey.EMPTY, GLFW.GLFW_KEY_N);
        Keybind binding = new Keybind(combo, () -> {});
        require(binding.check(GLFW.GLFW_KEY_N, KeyAction.PRESSED, true), "Keyboard binding stopped working");
        new ValueKeyCombo("fixture", combo).fromData(new ListType());
        for (int button = 0; button <= GLFW.GLFW_MOUSE_BUTTON_LAST; button++)
        {
            require(!binding.checkMouse(button, true), "Cleared binding matched mouse button " + button);
        }
        require(!binding.check(GLFW.GLFW_KEY_UNKNOWN, KeyAction.PRESSED, true), "Cleared binding matched an unknown key");
        require(!binding.check(GLFW.GLFW_KEY_N, KeyAction.PRESSED, true), "Cleared binding retained its old key");
        combo.keys.add(-GLFW.GLFW_MOUSE_BUTTON_RIGHT);
        require(binding.checkMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT, true), "Explicit RMB binding was disabled");
        require(!binding.checkMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT, true), "RMB binding matched LMB");
        binding.inside();
        require(!binding.checkMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT, false), "Inside-only binding fired outside");
        combo.keys.clear();
        combo.keys.add(-GLFW.GLFW_MOUSE_BUTTON_LEFT);
        require(binding.checkMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT, true), "Explicit LMB binding was disabled");
        System.out.println("PASS: cleared serialized bindings ignore all mouse buttons and unknown keys; explicit RMB/LMB and inside restrictions work");
    }

    private static void checkFilmShortcut()
    {
        DashboardHost dashboard = new DashboardHost();
        UIFilmPanel panel = new UIFilmPanel(dashboard);
        UIContext context = dashboard.context;
        List<Integer> original = new ArrayList<>(Keys.OPEN_DATA_MANAGER.keys);
        try
        {
            Keys.OPEN_DATA_MANAGER.keys.clear();
            context.setMouse(10, 10, GLFW.GLFW_MOUSE_BUTTON_RIGHT);
            require(!panel.keys().checkMouse(context, true) && dashboard.opened == 0,
                "Unassigned film shortcut opened Assets Manager on RMB");
            Keys.OPEN_DATA_MANAGER.keys.add(GLFW.GLFW_KEY_N);
            require(!panel.keys().checkMouse(context, true), "N binding responded to RMB");
            context.setKeyEvent(GLFW.GLFW_KEY_N, 0, GLFW.GLFW_PRESS);
            require(panel.keys().check(context, true) && dashboard.opened == 1,
                "Default N shortcut no longer opens Assets Manager");
            Keys.OPEN_DATA_MANAGER.keys.clear();
            Keys.OPEN_DATA_MANAGER.keys.add(-GLFW.GLFW_MOUSE_BUTTON_RIGHT);
            require(panel.keys().checkMouse(context, true) && dashboard.opened == 2,
                "Explicit film RMB shortcut no longer opens Assets Manager");
            System.out.println("PASS: actual film shortcut ignores unassigned RMB and preserves default N and intentional RMB assignments");
        }
        finally
        {
            Keys.OPEN_DATA_MANAGER.keys.clear();
            Keys.OPEN_DATA_MANAGER.keys.addAll(original);
        }
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterRender(screen).register((current, draw, x, y, delta) ->
            {
                if (this.tested || client.getOverlay() != null)
                {
                    return;
                }
                this.tested = true;
                try
                {
                    checkBindings();
                    checkFilmShortcut();
                    client.scheduleStop();
                }
                catch (Throwable error)
                {
                    error.printStackTrace();
                    System.exit(1);
                }
            }));
    }
}
