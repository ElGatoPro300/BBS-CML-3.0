import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.clips.misc.PovCameraClientClip;
import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.clips.UIPovCameraClip;
import mchorse.bbs_mod.ui.film.pov.PovKeyframeInsertion;
import mchorse.bbs_mod.ui.film.pov.PovTimelineSheets;
import mchorse.bbs_mod.ui.film.pov.UIPovReplaySection;
import mchorse.bbs_mod.ui.film.replays.UIReplayList;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor.ReplayCategory;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIItemSnapshotKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Native widgets and bindings, rendered after actual client startup resource loading. */
public final class PovUiClientCheck implements BBSAddonMod
{
    private boolean tested;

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
        private FilmHost()
        {
            super(new DashboardHost());
        }

        @Override
        public void fill(Film film)
        {
            this.data = film;
        }
    }

    private static final class Delegate implements IUIClipsDelegate
    {
        private final Film film = new Film();
        private final PovCameraClientClip clip = new PovCameraClientClip();

        @Override
        public Film getFilm()
        {
            return this.film;
        }

        @Override
        public Camera getCamera()
        {
            return new Camera();
        }

        @Override
        public Clip getClip()
        {
            return this.clip;
        }

        @Override
        public void pickClip(Clip clip)
        {
        }

        @Override
        public void setFlight(boolean flight)
        {
        }

        @Override
        public boolean isFlying()
        {
            return false;
        }

        @Override
        public boolean isRunning()
        {
            return false;
        }

        @Override
        public void togglePlayback()
        {
        }

        @Override
        public boolean canUseKeybinds()
        {
            return true;
        }

        @Override
        public void fillData()
        {
        }

        @Override
        public void embedView(UIElement element)
        {
        }

        @Override
        public void markLastUndoNoMerging()
        {
        }

        @Override
        public int getCursor()
        {
            return 0;
        }

        @Override
        public void setCursor(int tick)
        {
        }

        @Override
        public void editMultiple(ValueInt value, int number)
        {
            value.set(number);
        }

        @Override
        public <T extends BaseValue> void editMultiple(T value, Consumer<T> edit)
        {
            BaseValue.edit(value, edit);
        }

    }

    private static void verifyShakeControls(UIPovCameraClip clip, UIPovReplaySection section, PovCameraClientClip data, Replay replay)
    {
        UIToggle shake = clip.getChildren(UIToggle.class).stream()
            .filter(toggle -> toggle.label.get().equals(UIKeys.POV.get("camera_shake").get())).findFirst().orElseThrow();
        shake.setValue(false);
        shake.callback.accept(shake);
        UIToggle replayShake = section.getChildren(UIToggle.class).stream()
            .filter(toggle -> toggle.label.get().equals(UIKeys.POV.get("camera_shake").get())).findFirst().orElseThrow();
        replayShake.setValue(false);
        replayShake.callback.accept(replayShake);
        if (data.cameraShake.get() || replay.pov.cameraShake.get())
        {
            throw new AssertionError("Camera shake controls did not edit their clip/replay values");
        }
        UIToggle head = section.getChildren(UIToggle.class).stream()
            .filter(toggle -> toggle.label.get().equals(UIKeys.POV.get("head_bone").get())).findFirst().orElseThrow();
        head.setValue(true);
        head.callback.accept(head);
        if (!replay.pov.hardcoreLook.get())
        {
            throw new AssertionError("Head-bone control did not edit the replay");
        }
    }

    private static void verifyHandPalette()
    {
        MinecraftClient client = MinecraftClient.getInstance();
        Film film = new Film();
        Replay first = film.replays.addReplay();
        Replay second = film.replays.addReplay();
        Form firstBody = new ModelForm();
        Form secondBody = new ModelForm();
        first.form.set(firstBody);
        second.form.set(secondBody);
        FilmHost host = new FilmHost();
        host.fill(film);
        UIBaseMenu menu = new UIBaseMenu() {};
        menu.context.setup(new UIRenderingContext(new DrawContext(client, client.getBufferBuilders().getEntityVertexConsumers())));
        UIReplayList selection = new UIReplayList(selected -> {}, chosen -> {}, host)
        {
            @Override
            public List<Replay> getSelectedReplays()
            {
                return List.of(first, second);
            }
        };
        menu.main.add(selection);
        menu.resize(1000, 700);
        selection.openFormEditor(first.pov.hand.baseForm, false, chosen -> {}, replay -> replay.pov.hand.baseForm);
        UIFormPalette palette = menu.getRoot().getChildren(UIFormPalette.class).getFirst();
        palette.callback.accept(new BlockForm());
        if (first.form.get() != firstBody || second.form.get() != secondBody
            || !(first.pov.hand.baseForm.get() instanceof BlockForm) || !(second.pov.hand.baseForm.get() instanceof BlockForm)
            || first.pov.hand.baseForm.get() == second.pov.hand.baseForm.get())
        {
            throw new AssertionError("The actual hand palette must preserve body forms and copy hands independently across selection");
        }
        palette.removeFromParent();
        System.out.println("PASS: actual POV hand palette targets independent hand forms across selected replays");
    }

    private static void verifyPovSections()
    {
        Replay replay = new Replay("sections");
        ModelForm hand = new ModelForm();
        BodyPart part = new BodyPart("0");
        BlockForm child = new BlockForm();
        part.setForm(child);
        hand.parts.add(part);
        BodyPart modelPart = new BodyPart("1");
        modelPart.setForm(new ModelForm());
        hand.parts.add(modelPart);
        replay.pov.hand.baseForm.set(hand);
        replay.pov.hand.bodyPartTracks.registerChannel("1/pose.bones.head", KeyframeFactories.POSE_TRANSFORM);
        replay.pov.overlays.bosses.getOrCreate("fixture-boss").visible.insert(0F, true);
        List<UIKeyframeSheet> sheets = new ArrayList<>();
        PovTimelineSheets.add(replay, sheets, ReplayCategory.POV_HAND);
        if (sheets.stream().noneMatch(sheet -> sheet.channel == replay.pov.hand.mainItem)
            || sheets.stream().anyMatch(sheet -> sheet.channel == replay.pov.hud.cursorX))
        {
            throw new AssertionError("The hands section mixed HUD tracks into its native timeline");
        }
        sheets.clear();
        PovTimelineSheets.add(replay, sheets, ReplayCategory.POV_BODY_PARTS);
        if (sheets.stream().noneMatch(sheet -> sheet.property == child.transform))
        {
            throw new AssertionError("Bodypart channels did not retain their native transform editor binding");
        }
        child.transform.get().translate.x = 0.25F;
        PovKeyframeInsertion.insert(replay, ReplayCategory.POV_BODY_PARTS, 7);
        if (sheets.stream().filter(sheet -> sheet.property == child.transform)
            .noneMatch(sheet -> sheet.channel.get(0).getTick() == 7F) || !replay.keyframes.x.isEmpty())
        {
            throw new AssertionError("Bodypart frame insertion fell through to player movement recording");
        }
        sheets.clear();
        PovTimelineSheets.add(replay, sheets, ReplayCategory.POV_HUD);
        if (sheets.stream().noneMatch(sheet -> sheet.channel == replay.pov.hud.cursorX)
            || sheets.stream().anyMatch(sheet -> sheet.channel == replay.pov.camera.hurtTime))
        {
            throw new AssertionError("The HUD section did not isolate its native presentation channels");
        }
        sheets.clear();
        PovTimelineSheets.add(replay, sheets, ReplayCategory.POV_ACTIONS);
        if (sheets.stream().noneMatch(sheet -> sheet.channel == replay.pov.camera.hurtTime)
            || sheets.stream().noneMatch(sheet -> sheet.channel == replay.pov.overlays.bosses.getList().getFirst().content.progress.track)
            || sheets.stream().anyMatch(sheet -> sheet.title.get().contains("bbs.ui.")))
        {
            throw new AssertionError("The actions section did not expose localized native overlay and camera tracks");
        }
        System.out.println("PASS: native POV hands, HUD, bodyparts and actions sections");
    }

    private static void renderControls() throws Exception
    {
        MinecraftClient client = MinecraftClient.getInstance();
        Delegate delegate = new Delegate();
        Replay replay = delegate.film.replays.addReplay();
        UIBaseMenu menu = new UIBaseMenu() {};
        UIPovReplaySection section = new UIPovReplaySection(() -> {}, edit -> edit.accept(replay), editing -> {});
        section.relative(menu.main).xy(20, 20).wh(270, 400);
        section.fill(replay);
        UIPovCameraClip clip = new UIPovCameraClip(delegate.clip, delegate);
        clip.relative(menu.main).xy(310, 20).wh(640, 650);
        clip.fillData();
        menu.main.add(section, clip);
        Keyframe<String> itemFrame = new Keyframe<>("0",
            KeyframeFactories.ITEM_SNAPSHOT, 0F,
            HotbarClientItems.encode(new ItemStack(Items.STONE)));
        UIKeyframeFactory<?> itemEditor =
            UIKeyframeFactory.createPanel(itemFrame, null);

        if (!(itemEditor instanceof UIItemSnapshotKeyframeFactory))
        {
            throw new AssertionError("Encoded items must open an item picker instead of a raw text editor");
        }

        itemEditor.relative(menu.main).xy(20, 220).wh(270, 230);
        menu.main.add(itemEditor);
        UIToggle recording = section.getChildren(UIToggle.class).getFirst();
        recording.setValue(true);
        recording.callback.accept(recording);

        if (!replay.pov.enabled.get())
        {
            throw new AssertionError("Recording control did not edit the replay");
        }

        UIToggle follow = clip.getChildren(UIToggle.class).stream()
            .filter(toggle -> toggle.label.get().equals(UIKeys.POV.get("head_look").get())).findFirst().orElseThrow();
        follow.setValue(false);
        follow.callback.accept(follow);

        if (delegate.clip.headLook.get())
        {
            throw new AssertionError("Clip control did not use the native edit binding");
        }

        verifyShakeControls(clip, section, delegate.clip, replay);

        int width = client.getWindow().getFramebufferWidth();
        int height = client.getWindow().getFramebufferHeight();
        clip.relative(menu.main).xy(310, 20).wh(width - 330, height - 40);
        double scale = client.getWindow().getScaleFactor();
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorter sorter = RenderSystem.getVertexSorting();
        String language = BBSSettings.language.get();
        Boolean animations = BBSSettings.uiAnimations.getRuntimeValue();
        SimpleFramebuffer framebuffer = new SimpleFramebuffer(width, height, true, false);
        DrawContext draw = new DrawContext(client, client.getBufferBuilders().getEntityVertexConsumers());
        UIRenderingContext rendering = new UIRenderingContext(draw);
        menu.context.setup(rendering);
        Path output = Path.of(System.getenv("BBS_POV_CHECK_RESULT")).getParent();

        try
        {
            BBSSettings.uiAnimations.setRuntimeValue(false);
            client.getWindow().setScaleFactor(1D);
            RenderSystem.getModelViewStack().pushMatrix().identity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0F, width, height, 0F, -1000F, 1000F), VertexSorter.BY_Z);

            for (String locale : new String[] {"en_us", "es_es", "zh_cn"})
            {
                BBSModClient.reloadLanguage(locale);
                menu.resize(width, height);
                framebuffer.beginWrite(true);
                framebuffer.setClearColor(0.05F, 0.07F, 0.1F, 1F);
                framebuffer.clear(false);
                framebuffer.beginWrite(true);
                RenderSystem.disableScissor();
                RenderSystem.disableDepthTest();
                RenderSystem.colorMask(true, true, true, true);
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                menu.renderMenu(rendering, -100, -100);
                rendering.executeRunnables();
                draw.draw();
                try (NativeImage image = ScreenshotRecorder.takeScreenshot(framebuffer))
                {
                    image.writeTo(output.resolve(locale + ".png"));
                    int changed = 0;
                    int background = image.getColor(0, 0);
                    for (int y = 0; y < height; y += 8)
                    {
                        for (int x = 0; x < width; x += 8)
                        {
                            if (image.getColor(x, y) != background)
                            {
                                changed++;
                            }
                        }
                    }
                    if (changed < 20)
                    {
                        throw new AssertionError("POV UI screenshot is blank: " + locale + "; root=" + menu.getRoot().area
                            + "; section=" + section.area + "; clip=" + clip.area);
                    }
                    image.writeTo(output.resolve(locale + ".png"));
                }
            }
        }
        finally
        {
            BBSModClient.reloadLanguage(language);
            BBSSettings.uiAnimations.setRuntimeValue(animations);
            client.getWindow().setScaleFactor(scale);
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(projection, sorter);
            framebuffer.delete();
            client.getFramebuffer().beginWrite(true);
        }
        System.out.println("PASS: native POV control bindings and English/Spanish/Chinese UI rendering");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientTickEvents.END_CLIENT_TICK.register(client ->
        {
            if (this.tested || client.getOverlay() != null)
            {
                return;
            }
            this.tested = true;
            String result = "PASS";
            try
            {
                renderControls();
                verifyHandPalette();
                verifyPovSections();
            }
            catch (Throwable error)
            {
                result = "FAIL";
                error.printStackTrace();
            }
            try
            {
                Files.writeString(Path.of(System.getenv("BBS_POV_CHECK_RESULT")), result);
            }
            catch (Exception error)
            {
                throw new IllegalStateException(error);
            }
            client.scheduleStop();
        });
    }
}
