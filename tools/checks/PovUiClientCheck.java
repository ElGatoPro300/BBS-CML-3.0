import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.types.chat.ChatActionClip;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.clips.misc.PovCameraClientClip;
import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.pov.PovClientBlocks;
import mchorse.bbs_mod.film.pov.PovMenuPresets;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovChatHistory;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovMenuClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovParticleClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovScreenEffectClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.film.replays.pov.actions.PovToastClip;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.film.clips.UIPovCameraClip;
import mchorse.bbs_mod.ui.film.pov.PovHeldItemEditor;
import mchorse.bbs_mod.ui.film.pov.PovHeldItemPalette;
import mchorse.bbs_mod.ui.film.pov.PovKeyframeInsertion;
import mchorse.bbs_mod.ui.film.pov.PovTimelineSheets;
import mchorse.bbs_mod.ui.film.pov.UIPovChatClip;
import mchorse.bbs_mod.ui.film.pov.UIPovGuiClip;
import mchorse.bbs_mod.ui.film.pov.UIPovMenuClip;
import mchorse.bbs_mod.ui.film.pov.UIPovReplaySection;
import mchorse.bbs_mod.ui.film.pov.UIPovToastClip;
import mchorse.bbs_mod.ui.film.pov.UIPovVisualKeyframes;
import mchorse.bbs_mod.ui.film.replays.UIReplayList;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor.ReplayCategory;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIBlockSnapshotKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIItemSnapshotKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIParticleSnapshotKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPovChatHistoryKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPovTextKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.overlay.UILabelListOverlayPanel;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;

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
        private int cursor;
        private UIElement embedded;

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
            this.embedded = element;
        }

        @Override
        public void markLastUndoNoMerging()
        {
        }

        @Override
        public int getCursor()
        {
            return this.cursor;
        }

        @Override
        public void setCursor(int tick)
        {
            this.cursor = tick;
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

    private static final class VisualKeys extends UIPovVisualKeyframes
    {
        private VisualKeys(PovChatClip clip, Delegate delegate)
        {
            super(clip, delegate, key -> {});
        }

        private void next()
        {
            this.selectNextKeyframe(1);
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
        selection.openPovHandEditor(first, false, chosen -> {});
        UIFormPalette palette = menu.getRoot().getChildren(UIFormPalette.class).getFirst();
        if (!palette.editor.renderer.hasPreviewScene()) throw new AssertionError("POV hand palette did not install its native first-person preview");
        palette.callback.accept(new BlockForm());
        if (first.form.get() != firstBody || second.form.get() != secondBody
            || !(first.pov.hand.baseForm.get() instanceof BlockForm) || !(second.pov.hand.baseForm.get() instanceof BlockForm)
            || first.pov.hand.baseForm.get() == second.pov.hand.baseForm.get())
        {
            throw new AssertionError("The actual hand palette must preserve body forms and copy hands independently across selection");
        }
        palette.removeFromParent();
        first.looping.set(7);
        second.looping.set(11);
        host.getRunner().ticks = 25;
        for (Replay replay : List.of(first, second))
        {
            Pose pose = new Pose();
            PoseTransform off = new PoseTransform();
            off.translate.y = 0.4F;
            pose.transforms.put("off", off);
            replay.pov.hand.itemPose.insert(0F, pose);
        }
        PovHeldItemPalette held = PovHeldItemEditor.open(menu.main, host, first, List.of(first, second), Hand.MAIN_HAND, () -> {});
        if (first.pov.hand.itemPose.getKeyframes().size() != 1 || second.pov.hand.itemPose.getKeyframes().size() != 1)
            throw new AssertionError("Opening held-item editing mutated replay data");
        ItemForm item = (ItemForm) held.editor.form;
        item.transform.get().translate.y = 0.3F;
        item.stack.set(new ItemStack(Items.SHIELD));
        host.getRunner().ticks = 30;
        held.exit();
        Pose firstPose = first.pov.hand.itemPose.interpolate(4F);
        Pose secondPose = second.pov.hand.itemPose.interpolate(3F);
        if (firstPose == secondPose || firstPose.transforms.get("main").translate.y != 0.3F
            || secondPose.transforms.get("main").translate.y != 0.3F || firstPose.transforms.get("off").translate.y != 0.4F
            || secondPose.transforms.get("off").translate.y != 0.4F
            || !HotbarClientItems.decode(first.pov.hand.mainItem.interpolate(4F)).isOf(Items.SHIELD)
            || !HotbarClientItems.decode(second.pov.hand.mainItem.interpolate(3F)).isOf(Items.SHIELD))
            throw new AssertionError("Held-item completion lost source-local ticks, independent copies, the other hand or item data");
        firstPose.transforms.get("main").translate.x = 1F;
        if (secondPose.transforms.get("main").translate.x != 0F) throw new AssertionError("Selected replay item poses share mutable state");
        System.out.println("PASS: actual POV hand palette targets independent hand forms across selected replays");
    }

    private static void verifyPovSections()
    {
        PovChatClip chat = new PovChatClip();
        chat.tick.set(100);
        chat.sourceOffset.set(30);
        Delegate delegate = new Delegate();
        VisualKeys chatKeys = new VisualKeys(chat, delegate);
        if (chatKeys.getClipOffset() != 70 || chatKeys.getOffset() != -70
            || !(UIClip.createPanel(chat, delegate) instanceof UIPovChatClip)
            || !(UIClip.createPanel(new PovToastClip(), delegate) instanceof UIPovToastClip)
            || !(UIClip.createPanel(new PovMenuClip(), delegate) instanceof UIPovMenuClip)
            || !(UIClip.createPanel(new PovGuiClip(), delegate) instanceof UIPovGuiClip))
        {
            throw new AssertionError("Trimmed chat clips must keep source-local editing and a registered native inspector");
        }
        chat.focused.insert(30F, true);
        chat.focused.insert(40F, false);
        chatKeys.addSheet(new UIKeyframeSheet("focused", UIKeys.POV.get("chat_open"), 0x55CCFF, false, chat.focused, null));
        chatKeys.getGraph().selectKeyframe(chat.focused.get(0));
        chatKeys.next();
        if (delegate.getCursor() != 110 || chatKeys.getOffset() != 40)
        {
            throw new AssertionError("Next-keyframe navigation must map source-local keys back to replay time after a trim");
        }
        Keyframe<PovChatHistory> history = new Keyframe<>("0", KeyframeFactories.POV_CHAT_HISTORY, 0F, new PovChatHistory(List.of()));
        Keyframe<PovText> rich = new Keyframe<>("0", KeyframeFactories.POV_TEXT, 0F, PovText.empty());
        if (!(UIKeyframeFactory.createPanel(rich, null) instanceof UIPovTextKeyframeFactory))
        {
            throw new AssertionError("Rich menu text must open a readable native text editor");
        }
        if (!(UIKeyframeFactory.createPanel(history, null) instanceof UIPovChatHistoryKeyframeFactory))
        {
            throw new AssertionError("Chat history must open a normal message editor rather than expose serialized JSON");
        }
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
            || sheets.stream().noneMatch(sheet -> sheet.channel == replay.pov.hud.cursorTexture)
            || sheets.stream().noneMatch(sheet -> sheet.channel == replay.pov.hud.cursorCrop)
            || sheets.stream().noneMatch(sheet -> sheet.channel == replay.pov.hud.cursorScale)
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

    private static void verifyVisualTimeline() throws Exception
    {
        FilmHost host = new FilmHost();
        Film film = new Film();
        host.fill(film);
        Replay replay = film.replays.addReplay();
        UIBaseMenu menu = new UIBaseMenu() {};
        MinecraftClient client = MinecraftClient.getInstance();
        menu.context.setup(new UIRenderingContext(new DrawContext(client, client.getBufferBuilders().getEntityVertexConsumers())));
        menu.main.add(host);
        PovUiClientCheckPresentation.verifyShortcuts(host, replay, menu.context);
        PovUiClientCheckPresentation.verifyTracks();
        host.actionEditor.setClips(replay.actions);
        ChatActionClip action = new ChatActionClip();
        replay.actions.addClip(action);
        host.actionEditor.pickClip(action);
        if (host.actionEditor.getClip() != action)
        {
            throw new AssertionError("The live native action inspector did not open");
        }
        host.actionEditor.setClips(replay.pov.actions);
        if (host.actionEditor.getClip() != null || host.actionEditor.clips.getFactory() != BBSMod.getFactoryPovClips())
        {
            throw new AssertionError("Switching action families must clear the old inspector and replace the add-menu factory");
        }
        PovToastClip toast = new PovToastClip();
        replay.pov.actions.addClip(toast);
        host.actionEditor.pickClip(toast);
        if (host.actionEditor.getClip() != toast)
        {
            throw new AssertionError("The live POV notification inspector did not open in the shared action dock");
        }
        PovUiClientCheckMaster.verify(host.actionEditor.clips, toast);
        host.actionEditor.setClips(replay.actions);
        if (host.actionEditor.clips.getFactory() != BBSMod.getFactoryActionClips() || host.actionEditor.getClip() != null)
        {
            throw new AssertionError("Returning to gameplay actions retained the visual action factory or inspector");
        }
        System.out.println("PASS: actual shared action dock switches factories and clears stale gameplay/visual inspectors");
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
        Keyframe<String> blockFrame = new Keyframe<>("0", KeyframeFactories.BLOCK_SNAPSHOT, 0F, PovClientBlocks.capture(Blocks.OAK_STAIRS.getDefaultState()));
        if (!(UIKeyframeFactory.createPanel(blockFrame, null) instanceof UIBlockSnapshotKeyframeFactory))
        {
            throw new AssertionError("Block snapshots must open the native block-state editor");
        }
        Keyframe<String> particleFrame = new Keyframe<>("0", KeyframeFactories.PARTICLE_SNAPSHOT, 0F, PovParticleClip.DEFAULT_SETTINGS);
        if (!(UIKeyframeFactory.createPanel(particleFrame, null) instanceof UIParticleSnapshotKeyframeFactory))
        {
            throw new AssertionError("Particle snapshots must open the native effect picker");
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
        PovUiClientCheckCapture.verify(menu, section, replay);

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

            renderLocalized(menu, rendering, draw, framebuffer, output, "", width, height);
            section.setVisible(false);
            clip.setVisible(false);
            itemEditor.setVisible(false);
            PovClientCheckHands.verify(menu, rendering, draw, framebuffer, output, width, height);
            PovClientCheckHeldItems.verify(menu, rendering, draw, framebuffer, output, width, height);
            UIElement handTracks = PovUiClientCheckHandTracks.prepare(menu);
            handTracks.relative(menu.main).xy(20, 20).wh(width - 40, height - 40);
            renderLocalized(menu, rendering, draw, framebuffer, output, "hand-tracks-", width, height);
            handTracks.removeFromParent();
            UIElement overlays = PovUiClientCheckOverlays.prepare(menu);
            overlays.relative(menu.main).xy(20, 20).wh(width - 40, height - 40);
            renderLocalized(menu, rendering, draw, framebuffer, output, "authored-overlays-", width, height);
            overlays.removeFromParent();
            UIElement chatAssistance = PovUiClientCheckChat.prepare(menu);
            chatAssistance.relative(menu.main).xy(20, 20).wh(width - 40, height - 40);
            renderLocalized(menu, rendering, draw, framebuffer, output, "chat-assistance-", width, height);
            chatAssistance.removeFromParent();
            UIElement pointer = PovUiClientCheckPointer.prepare(menu);
            pointer.relative(menu.main).xy(20, 20).wh(width - 40, height - 40);
            renderLocalized(menu, rendering, draw, framebuffer, output, "cursor-", width, height);
            pointer.removeFromParent();
            UIPovToastClip toastPresets = PovUiClientCheckToasts.prepare(menu, delegate);
            toastPresets.relative(menu.main).xy(20, 20).wh(width - 40, height - 40);
            renderLocalized(menu, rendering, draw, framebuffer, output, "toast-presets-", width, height);
            UIButton toastGallery = toastPresets.getChildren(UIButton.class).stream()
                .filter(button -> button.label.get().equals(UIKeys.GENERAL_PRESETS.get())).findFirst().orElseThrow();
            toastGallery.callback.accept(toastGallery);
            renderLocalized(menu, rendering, draw, framebuffer, output, "toast-gallery-", width, height);
            menu.getRoot().getChildren(UILabelListOverlayPanel.class)
                .getFirst().getParent().removeFromParent();
            toastPresets.removeFromParent();
            PovMenuClip menuClip = new PovMenuClip();
            PovMenuPresets.apply(menuClip, "death", 320, 240);
            if (menuClip.button(0).text.interpolate(0F).rich().isEmpty())
            {
                throw new AssertionError("Exportable menu presets must retain native translation components even without a world");
            }
            PovGuiClip guiClip = new PovGuiClip();
            guiClip.slot(0).item.insert(0F, HotbarClientItems.encode(new ItemStack(Items.DIAMOND)));
            guiClip.property(0).value.insert(0F, 50);
            PovGuiClip bookClip = new PovGuiClip();
            bookClip.type.set("minecraft:book_edit");
            bookClip.book.page(0).text.insert(0F, new PovText("", "Saved page"));
            bookClip.book.count.insert(0F, 1);
            PovScreenEffectClip effectClip = new PovScreenEffectClip();
            effectClip.intensity.insert(0F, 1F);
            effectClip.block.insert(0F, PovClientBlocks.capture(Blocks.STONE.getDefaultState()));
            PovParticleClip particleClip = new PovParticleClip();
            particleClip.settings.insert(0F, PovParticleClip.DEFAULT_SETTINGS);
            for (Clip visual : List.of(new PovChatClip(), new PovToastClip(), menuClip, guiClip, bookClip, effectClip, particleClip))
            {
                UIClip<?> inspector = UIClip.createPanel(visual, delegate);
                inspector.fillData();
                if (visual == bookClip)
                {
                    UIButton addPage = inspector.getChildren(UIButton.class).stream()
                        .filter(button -> button.label.get().equals(UIKeys.POV.get("book_add_page").get())).findFirst().orElseThrow();
                    addPage.callback.accept(addPage);
                    if (bookClip.book.pages.getList().size() != 2 || bookClip.book.state(0F).pages().size() != 2)
                    {
                        throw new AssertionError("Native add-page binding failed to create an editable typed page/count");
                    }
                }
                UIButton edit = inspector.getChildren(UIButton.class).stream()
                    .filter(button -> button.label.get().equals(UIKeys.CAMERA_PANELS_EDIT_KEYFRAMES.get())).findFirst().orElseThrow();
                edit.callback.accept(edit);
                UIElement view = delegate.embedded;
                view.relative(menu.main).xy(20, 20).wh(width - 40, height - 40);
                menu.main.add(view);
                renderLocalized(menu, rendering, draw, framebuffer, output,
                    visual == particleClip ? "particle-" : visual == effectClip ? "effect-" : visual == bookClip ? "book-" : visual instanceof PovChatClip ? "chat-" : visual instanceof PovMenuClip ? "menu-" : visual instanceof PovGuiClip ? "gui-" : "toast-", width, height);
                view.removeFromParent();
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

    private static void renderLocalized(UIBaseMenu menu, UIRenderingContext rendering, DrawContext draw,
        SimpleFramebuffer framebuffer, Path output, String prefix, int width, int height) throws Exception
    {
        for (String locale : new String[] {"en_us", "es_es", "zh_cn"})
        {
            BBSModClient.reloadLanguage(locale);
            menu.resize(width, height);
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
                    throw new AssertionError("POV UI screenshot is blank: " + prefix + locale);
                }
                image.writeTo(output.resolve(prefix + locale + ".png"));
            }
        }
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
            if (BBSModClient.getModels().getModel("player/steve") == null || BBSModClient.getModels().getModel("emoticons/steve") == null) return;
            this.tested = true;
            String result = "PASS";
            try
            {
                renderControls();
                verifyHandPalette();
                verifyPovSections();
                verifyVisualTimeline();
                PovClientCheckDockPanels.verify();
                PovClientCheckCollab.verify();
                PovClientCheckBonusCache.verify();
                PovClientCheckBonusWindows.verify("ui");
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
