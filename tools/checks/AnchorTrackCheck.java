import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.BBSAddonMod;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.client.events.BBSClientReadyEvent;
import mchorse.bbs_mod.camera.clips.modifiers.LookClip;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmAnchorResolver;
import mchorse.bbs_mod.film.FilmAnchorSampler;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.AnchorForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.AnchorKeyframeEdit;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIAnchorKeyframeFactory;
import mchorse.bbs_mod.ui.utils.bones.UIBonePickerContextMenu;
import mchorse.bbs_mod.utils.IOUtils;
import mchorse.bbs_mod.utils.ScreenshotRecorder;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import io.netty.util.collection.IntObjectHashMap;
import io.netty.util.collection.IntObjectMap;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Development-only anchor graph, persistence, reference and inspector regression checks. */
public class AnchorTrackCheck implements BBSAddonMod
{
    private boolean captured;

    private static class Source implements AnchorResolver.Source
    {
        final Map<Integer, AnchorResolver.Node> nodes = new HashMap<>();
        final Map<Integer, Matrix4f> bones = new HashMap<>();

        @Override
        public AnchorResolver.Node node(int index)
        {
            return this.nodes.get(index);
        }

        @Override
        public Matrix4f attachment(int index, String path)
        {
            return path.equals("missing") ? null : this.bones.get(index);
        }
    }

    public static void main(String[] args)
    {
        checkGraph();
        checkOffsets();
        checkFixedWorld();
        System.out.println("PASS: anchor chains, cycles, missing targets, scale, transitions and world offsets");
    }

    private static void checkGraph()
    {
        Source source = new Source();
        Matrix4f identity = new Matrix4f();
        for (int i = 12; i >= 0; i--)
        {
            source.nodes.put(i, new AnchorResolver.Node(new Matrix4f().translation(10F, 0F, 0F),
                i == 12 ? new Anchor() : new Anchor(i + 1, "", false, false)));
            source.bones.put(i, new Matrix4f().translation(1F, 0F, 0F));
        }
        Anchor anchor = new Anchor(0, "", false, false);
        AnchorResolver.Result result = AnchorResolver.resolve(source, anchor, identity);
        require(result.valid() && Math.abs(result.matrix().m30() - 23F) < 0.001F, "Long chain was truncated");
        require(source.bones.get(0).m30() == 1F && identity.m30() == 0F, "Resolution mutated its input matrices");
        source.nodes.put(12, new AnchorResolver.Node(identity, new Anchor(0, "", false, false)));
        require(AnchorResolver.resolve(source, anchor, identity).status() == AnchorResolver.Status.CYCLE, "Cycle was not detected");
        source.nodes.clear();
        require(AnchorResolver.resolve(source, anchor, identity).status() == AnchorResolver.Status.MISSING_ACTOR, "Missing actor was accepted");
        source.nodes.put(5, new AnchorResolver.Node(new Matrix4f(), new Anchor()));
        source.bones.put(5, new Matrix4f().translation(4F, 2F, 3F).rotateY(1F).scale(-2F, 3F, 4F));
        anchor.replay = 5;
        require(AnchorResolver.resolve(source, anchor, identity).valid(), "Sparse actor index was lost");
        anchor.attachment = "missing";
        require(AnchorResolver.resolve(source, anchor, identity).status() == AnchorResolver.Status.MISSING_ATTACHMENT, "Missing bone was accepted");
        anchor.attachment = "";
        anchor.scale = true;
        result = AnchorResolver.resolve(source, anchor, identity);
        require(result.matrix().getScale(new Vector3f()).distance(1F, 1F, 1F) < 0.001F, "Ignore scale retained scale");
        anchor.translate = true;
        result = AnchorResolver.resolve(source, anchor, identity);
        require(result.matrix().m00() == 1F && result.matrix().m30() == 4F, "Position-only inherited rotation");
        anchor.translate = false;
        source.bones.put(5, new Matrix4f().scale(0F));
        require(AnchorResolver.resolve(source, anchor, identity).status() == AnchorResolver.Status.SINGULAR, "Zero scale generated invalid axes");
        source.bones.put(5, new Matrix4f().translation(10F, 0F, 0F));
        anchor.scale = false;
        Anchor blended = KeyframeFactories.ANCHOR.interpolate(new Anchor(), new Anchor(), anchor, anchor,
            Interpolations.LINEAR, 0.5F);
        result = AnchorResolver.resolve(source, blended, identity);
        require(result.matrix().m30() == 5F && result.shadow() == 0.5F, "Attach transition was not interpolated");
        blended.x = 0F;
        require(AnchorResolver.resolve(source, blended, identity).matrix().equals(identity), "Transition start changed");
        blended.x = 1F;
        require(AnchorResolver.resolve(source, blended, identity).matrix().m30() == 10F, "Transition end changed");
    }

    private static void checkOffsets()
    {
        Matrix4f world = new Matrix4f().translation(13F, -2F, 7F).rotateXYZ(0.4F, 0.7F, -0.3F).scale(-2F, 1F, 3F);
        Matrix4f destination = new Matrix4f().translation(-3F, 2F, 1F).rotateY(-0.6F).scale(2F, 3F, 1F);
        Matrix4f offset = AnchorResolver.rebase(world, destination);
        require(offset != null && new Matrix4f(destination).mul(offset).equals(world, 0.0001F), "World rebase lost mirrored scale or rotation");
        require(AnchorResolver.rebase(world, new Matrix4f().scale(0F)) == null, "Singular target was inverted");
        Anchor value = new Anchor();
        value.offset.set(offset);
        Anchor restored = KeyframeFactories.ANCHOR.fromData(value.toData());
        require(restored.equals(value), "Offset did not survive save/load");
        require(KeyframeFactories.ANCHOR.copy(value).offset.equals(offset), "Offset did not survive keyframe copy");
        Anchor empty = new Anchor();
        empty.fromData(new MapType());
        require(empty.replay == -1 && empty.offset.equals(new Matrix4f()), "Old empty anchor bound actor zero");
        require(AnchorResolver.resolve(new Source(), restored, destination).matrix().equals(world, 0.0001F), "Detach did not preserve world transform");
    }

    private static void checkFixedWorld()
    {
        Anchor fixed = new Anchor();
        fixed.world = true;
        fixed.instant = true;
        fixed.offset.translation(14F, 2F, -7F).rotateY(0.7F).scale(-2F, 3F, 1F);
        Anchor restored = KeyframeFactories.ANCHOR.fromData(fixed.toData());
        require(restored.equals(fixed) && restored.world && restored.instant, "Fixed-world flags were not persisted");
        for (float position : new float[] {0F, 200F, -30F, 1F})
        {
            require(AnchorResolver.resolve(new Source(), restored, new Matrix4f().translation(position, 0F, 0F))
                .matrix().equals(fixed.offset), "Released object followed its position track");
        }
        Anchor before = new Anchor(5, "hand", false, false);
        for (float fraction : new float[] {0F, 0.5F, 0.999F})
        {
            require(KeyframeFactories.ANCHOR.interpolate(before, before, fixed, fixed, Interpolations.LINEAR, fraction)
                .equals(before), "Instant release started before its keyframe");
        }
        require(KeyframeFactories.ANCHOR.interpolate(before, before, fixed, fixed, Interpolations.LINEAR, 1F)
            .equals(fixed), "Instant release missed its keyframe");
    }

    private static void checkSampling()
    {
        Film film = new Film();
        Replay child = film.replays.addReplay();
        Replay parent = film.replays.addReplay();
        child.form.set(new AnchorForm());
        parent.form.set(new AnchorForm());
        parent.keyframes.x.insert(0F, 10D);
        parent.keyframes.x.insert(20F, 30D);
        child.keyframes.x.insert(0F, 3D);
        child.keyframes.x.insert(20F, 100D);
        Keyframe<Anchor> frame = new Keyframe<>("0", KeyframeFactories.ANCHOR, 20F, new Anchor(1, "", false, false));
        FilmAnchorSampler sample = new FilmAnchorSampler(film, 20F, null);
        Matrix4f expected = AnchorResolver.resolve(sample, frame.getValue(), sample.node(0).matrix(), 0).matrix();
        require(Math.abs(expected.m30() - 30F) < 0.001F, "Sampler used the current preview instead of the chosen frame");
        require(AnchorKeyframeEdit.release(frame, sample, 0), "Release failed at selected frame");
        Anchor saved = KeyframeFactories.ANCHOR.fromData(frame.getValue().toData());
        for (float tick : new float[] {40F, 0F, 20F, 3F})
        {
            FilmAnchorSampler seek = new FilmAnchorSampler(film, tick, null);
            require(AnchorResolver.resolve(seek, saved, seek.node(0).matrix(), 0).matrix().equals(expected, 0.001F),
                "Saved release moved while seeking backwards");
        }
        require(AnchorKeyframeEdit.change(frame, new FilmAnchorSampler(film, 0F, null), 0,
            new Anchor(1, "", false, false), true), "Transfer from fixed world failed");
        require(AnchorResolver.resolve(new FilmAnchorSampler(film, 0F, null), frame.getValue(), new Matrix4f(), 0)
            .matrix().equals(expected, 0.001F), "Transfer from fixed world jumped");
        FilmAnchorResolver camera = new FilmAnchorResolver(new IntObjectHashMap<>(), 5D, 2D, -1D, 0F);
        require(AnchorResolver.resolve(camera, saved, new Matrix4f()).matrix()
            .equals(new Matrix4f().translation(-5F, -2F, 1F).mul(expected), 0.001F), "Camera offset was applied incorrectly");
        System.out.println("PASS: selected-frame sampling, fixed release, reverse seek, transfer and camera offsets");
    }

    @Subscribe
    public void ready(BBSClientReadyEvent event)
    {
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> client.execute(() ->
        {
            try
            {
                main(new String[0]);
                checkReferences();
                checkInspector();
                checkSampling();
                checkLanguages();
                System.out.println("PASS: anchor client references, sparse picker, edit, detach and undo snapshots");
            }
            catch (Throwable error)
            {
                System.err.println("FAIL: anchor client regression");
                error.printStackTrace();
            }
        }));
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
            ScreenEvents.afterRender(screen).register((current, draw, mouseX, mouseY, delta) ->
            {
                if (!this.captured && client.getOverlay() == null)
                {
                    this.captured = true;
                    try
                    {
                        capture(client, draw);
                    }
                    catch (Throwable error)
                    {
                        System.err.println("FAIL: anchor inspector capture");
                        error.printStackTrace();
                    }
                }
            }));
    }

    private static void checkReferences()
    {
        Film film = new Film();
        Replay first = film.replays.addReplay();
        Replay removed = film.replays.addReplay();
        Replay last = film.replays.addReplay();
        AnchorForm form = new AnchorForm();
        form.anchor.get().replay = 2;
        first.form.set(form);
        AnchorForm nested = new AnchorForm();
        nested.anchor.get().replay = 1;
        BodyPart part = new BodyPart("0");
        part.setForm(nested);
        form.parts.add(part);
        KeyframeChannel<Anchor> channel = first.properties.getOrCreate(form, "anchor");
        channel.insert(0F, new Anchor(2, "bone", false, false));
        LookClip look = new LookClip();
        look.selector.set(1);
        film.camera.add(look);
        MapType snapshot = film.toData().asMap();
        String before = snapshot.toString();
        film.replays.move(2, 0);
        require(form.anchor.get().replay == 0 && nested.anchor.get().replay == 2 && channel.get(0).getValue().replay == 0,
            "Reorder did not remap defaults, nested forms and keyframes together");
        require(look.selector.get() == 2, "Camera reference did not move with its actor");
        film.replays.remove(removed);
        require(nested.anchor.get().replay == -1 && form.anchor.get().replay == 0, "Removal redirected an anchor to another actor");
        require(look.selector.get() == -1, "Deleted camera target was redirected");
        Film restored = new Film();
        restored.fromData(snapshot);
        require(restored.replays.getList().get(0).form.get().anchor.get().replay == 2, "Undo film snapshot lost anchor references");
        require(film.replays.getList().get(0) == last, "Reorder moved the wrong actor");
        require(!film.toData().toString().equals(before), "Reference transaction was not serializable");
    }

    private static void checkInspector()
    {
        IntObjectMap<IEntity> entities = new IntObjectHashMap<>();
        StubEntity child = new StubEntity();
        child.setForm(new AnchorForm());
        child.setPosition(3D, 4D, 5D);
        child.setPrevX(3D);
        child.setPrevY(4D);
        child.setPrevZ(5D);
        StubEntity parent = new StubEntity();
        parent.setForm(new AnchorForm());
        parent.setPosition(20D, 2D, -4D);
        parent.setPrevX(20D);
        parent.setPrevY(2D);
        parent.setPrevZ(-4D);
        entities.put(0, child);
        entities.put(5, parent);
        Keyframe<Anchor> frame = new Keyframe<>("0", KeyframeFactories.ANCHOR, 0F, new Anchor());
        MapType before = frame.toData().asMap();
        require(AnchorKeyframeEdit.change(frame, entities, 0, new Anchor(5, "", false, false), true), "World-preserving edit failed");
        Matrix4f expected = new Matrix4f().translation(3F, 4F, 5F);
        Matrix4f actual = AnchorResolver.resolve(new FilmAnchorResolver(entities, 0D, 0D, 0D, 0F), frame.getValue(), expected, 0).matrix();
        require(actual.equals(expected, 0.001F), "Attach moved the child");
        require(!AnchorKeyframeEdit.change(frame, entities, 0, new Anchor(0, "", false, false), true), "Self anchor was allowed");
        require(AnchorKeyframeEdit.change(frame, entities, 0, new Anchor(), true), "Detach failed");
        frame.fromData(before);
        require(frame.getValue().replay == -1 && frame.getValue().offset.equals(new Matrix4f()), "Undo snapshot lost the original anchor");
        require(BaseFilmController.getTotalMatrix(entities, new Anchor(), expected, 0D, 0D, 0D, 0F, 0).a == null,
            "Legacy unanchored matrix contract changed");
        UIKeyframes view = new UIKeyframes(null);
        UIAnchorKeyframeFactory inspector = new UIAnchorKeyframeFactory(frame, view);
        UIToggle keepWorld = inspector.getChildren(UIToggle.class).stream()
            .filter(toggle -> toggle.label == UIKeys.ANCHOR_KEEP_WORLD).findFirst().orElseThrow();
        require(keepWorld.getValue(), "Keep-world preference did not default to enabled");
        keepWorld.setValue(false);
        keepWorld.callback.accept(keepWorld);
        UIAnchorKeyframeFactory rebuilt = new UIAnchorKeyframeFactory(frame, view);
        UIToggle restored = rebuilt.getChildren(UIToggle.class).stream()
            .filter(toggle -> toggle.label == UIKeys.ANCHOR_KEEP_WORLD).findFirst().orElseThrow();
        require(!restored.getValue(), "Rebuilding the inspector re-enabled keep-world mode");
        restored.setValue(true);
        restored.callback.accept(restored);
        require(view.anchorKeepWorld, "Keep-world preference could not be re-enabled");
        UIBaseMenu menu = new UIBaseMenu() {};
        menu.resize(640, 360);
        UIAnchorKeyframeFactory.displayActors(menu.context, entities, 5, value -> {});
        UIBonePickerContextMenu picker = menu.overlay.getChildren(UIBonePickerContextMenu.class).get(0);
        require(picker.bones.getList().stream().anyMatch(label -> label.startsWith("5 - ")), "Sparse actor did not appear in picker");
    }

    private static void checkLanguages() throws IOException
    {
        L10n localization = BBSModClient.getL10n();
        String[] locales = {"ar_ar", "az_az", "de_de", "en_us", "es_es", "fa_ir", "fr_fr", "he_il", "hu_hu", "id_id", "ko_kr",
            "pl_pl", "pt_br", "pt_pt", "ru_ru", "th_th", "tr_tr", "uk_ua", "ur_pk", "vi_vn", "zh_cn", "zh_tw"};
        try
        {
            for (String locale : locales)
            {
                localization.reload(locale, BBSMod.getProvider());
                try (InputStream stream = BBSMod.getProvider().getAsset(Link.assets("strings/" + locale + ".json")))
                {
                    MapType strings = DataToString.mapFromString(IOUtils.readText(stream));
                    IKey[] labels = {UIKeys.ANCHOR_KEEP_WORLD, UIKeys.ANCHOR_POSITION_ONLY,
                        UIKeys.ANCHOR_IGNORE_SCALE, UIKeys.ANCHOR_INVALID, UIKeys.ANCHOR_ROOT, UIKeys.ANCHOR_SNAP,
                        UIKeys.ANCHOR_GRAB, UIKeys.ANCHOR_TRANSFER, UIKeys.ANCHOR_RELEASE, UIKeys.ANCHOR_WORLD_FIXED,
                        UIKeys.ANCHOR_FOLLOW_TRACK, UIKeys.ANCHOR_INSTANT};
                    String[] keys = {"keep_world", "position_only", "ignore_scale", "invalid", "root", "snap",
                        "grab", "transfer", "release", "world_fixed", "follow_track", "instant"};
                    for (int index = 0; index < labels.length; index++)
                    {
                        String translated = strings.getString("bbs.ui.generic_keyframes.anchor." + keys[index]);
                        require(!translated.contains("?") && !translated.contains("\uFFFD"),
                            "Corrupted Unicode in anchor label: " + locale + "/" + keys[index]);
                        require(labels[index].get().equals(strings.getString("bbs.ui.generic_keyframes.anchor." + keys[index])),
                            "Anchor label did not switch to " + locale);
                    }
                }
            }
        }
        finally
        {
            localization.reload(BBSSettings.language.get(), BBSMod.getProvider());
        }
        System.out.println("PASS: anchor labels switch in all 22 languages");
    }

    private static void capture(MinecraftClient client, DrawContext draw)
    {
        UIBaseMenu menu = new UIBaseMenu() {};
        UIElement background = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                UIHomeBackground.renderAuroraSurface(context, this.area);
                super.render(context);
            }
        };
        background.full(menu.main);
        menu.main.add(background);
        Keyframe<Anchor> frame = new Keyframe<>("0", KeyframeFactories.ANCHOR, 0F, new Anchor());
        UIAnchorKeyframeFactory inspector = new UIAnchorKeyframeFactory(frame, null);
        inspector.relative(background).xy(12, 12).wh(290, 370);
        background.add(inspector);
        UIRenderingContext rendering = new UIRenderingContext(draw);
        menu.context.setup(rendering);
        double scale = client.getWindow().getScaleFactor();
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorter sorting = RenderSystem.getVertexSorting();
        client.getWindow().setScaleFactor(1D);
        int width = client.getWindow().getFramebufferWidth();
        int height = client.getWindow().getFramebufferHeight();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0F, width, height, 0F, 1000F, 21000F), VertexSorter.BY_Z);
        menu.resize(width, height);
        SimpleFramebuffer framebuffer = new SimpleFramebuffer(width, height, true, false);
        try
        {
            framebuffer.beginWrite(true);
            framebuffer.setClearColor(0F, 0F, 0F, 1F);
            framebuffer.clear(false);
            draw.getMatrices().push();
            try
            {
                menu.renderMenu(rendering, -100, -100);
                rendering.executeRunnables();
                draw.draw();
            }
            finally
            {
                draw.getMatrices().pop();
            }
            File output = new File("../build/AnchorTrackCheck/inspector.png");
            new ScreenshotRecorder(output.getParentFile()).takeScreenshot(output, width, height);
            System.out.println("PASS: anchor inspector rendered to " + output.getAbsolutePath());
        }
        finally
        {
            client.getWindow().setScaleFactor(scale);
            RenderSystem.setProjectionMatrix(projection, sorting);
            framebuffer.delete();
            client.getFramebuffer().beginWrite(true);
        }
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
