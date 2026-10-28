import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPoseKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.gui.DrawContext;

/** Real client layout transitions with isolated pose data and no user document writes. */
public final class PoseEditorLayoutCheck implements BBSAddonMod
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
                try
                {
                    this.check(draw);
                    System.out.println("PASS: pose bone list fills tall/wide panels, resizes repeatedly, scrolls and filters, and retains compact layout");
                }
                catch (Throwable error)
                {
                    System.err.println("FAIL: pose editor layout");
                    error.printStackTrace();
                }
                client.scheduleStop();
            }));
    }

    private void check(DrawContext draw)
    {
        UIBaseMenu menu = new UIBaseMenu() {};
        menu.context.setup(new UIRenderingContext(draw));
        menu.resize(1000, 800);
        Pose pose = new Pose();
        for (int i = 0; i < 80; i++) pose.get("bone_" + i);
        Keyframe<Pose> keyframe = new Keyframe<>("0", KeyframeFactories.POSE, 0F, pose);
        UIPoseKeyframeFactory factory = new UIPoseKeyframeFactory(keyframe, new UIKeyframes(null));
        menu.getRoot().add(factory);
        for (int[] size : new int[][] {{500, 650}, {500, 180}, {500, 110}, {500, 400}, {220, 650}, {700, 700}, {220, 400}, {500, 650}})
        {
            factory.set(10, 10, size[0], size[1]);
            menu.getRoot().resize();
            int bottom = factory.poseEditor.groupsSearch.area.ey();
            if (size[0] > 240)
            {
                require(bottom >= factory.area.ey() - 6 && bottom <= factory.area.ey(), "Bone list did not fill panel: " + size[0] + "x" + size[1] + " bottom=" + bottom + " panel=" + factory.area.ey());
                require(factory.poseEditor.groupsSearch.area.x > factory.poseEditor.fix.area.x, "Wide list did not stay beside controls");
                require(factory.scroll.scroll.scrollSize <= factory.scroll.area.h, "Outer scroll moves the bone list in a short panel");
                UIScrollView controls = factory.poseEditor.getChildren(UIScrollView.class).getFirst();
                int listY = factory.poseEditor.groupsSearch.area.y;
                controls.scroll.setScroll(10000);
                controls.scroll.clamp();
                require(factory.poseEditor.groupsSearch.area.y == listY, "Control scrolling moved the bone list");
                if (size[1] < 200)
                {
                    require(controls.scroll.scrollSize > controls.area.h && controls.scroll.getScroll() > 0, "Clipped controls cannot scroll independently");
                }
            }
            else
            {
                require(factory.poseEditor.groupsSearch.area.ey() <= factory.poseEditor.fix.area.y, "Compact controls overlap bone list");
                require(factory.poseEditor.groupsSearch.area.h < 200, "Wide height leaked into compact layout");
            }
            require(factory.poseEditor.groups.scroll.scrollSize > factory.poseEditor.groups.area.h, "Long bone list cannot scroll");
        }
        factory.poseEditor.groupsSearch.filter("bone_79", false);
        require(factory.poseEditor.groups.getVisibleList().size() == 1, "Bone search stopped filtering");
        menu.context.pushViewport(menu.viewport);
        factory.render(menu.context);
        menu.context.popViewport();
    }
}
