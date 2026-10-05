package example.bbs;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.api.BBSApi;
import mchorse.bbs_mod.api.EventBus;
import mchorse.bbs_mod.api.FormPropertyAliases;
import mchorse.bbs_mod.api.Subscribe;
import mchorse.bbs_mod.api.adapter.replays.ReplayTrackRegistry;
import mchorse.bbs_mod.api.compat.VanillaAccess;
import mchorse.bbs_mod.api.replays.ReplayTrack;
import mchorse.bbs_mod.api.replays.TrackPresentation;
import mchorse.bbs_mod.api.replays.TrackPresentationRegistry;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueOpaque;
import mchorse.bbs_mod.utils.factory.MapFactory;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Regression checks execute in the real Fabric classloader on common and dedicated server startup. */
@SuppressWarnings("unchecked")
public final class AddonChecks
{
    private final List<String> results = new ArrayList<>();

    public static void run()
    {
        AddonChecks checks = new AddonChecks();

        try
        {
            checks.registries();
            checks.events();
            checks.persistence();
            checks.tracks();
            checks.check(BBSApi.VERSION == 2, "API version 2");
            checks.check("CML".equals(BBSApi.getForkId()), "runtime fork identity CML");
            checks.check(BBSApi.getForkId().equals(ForkDetection.getForkId()), "portable fork detection matches API");
            try (InputStream resource = BBSMod.getProvider().getAsset(Link.create("bbs_example:proof.txt")))
            {
                checks.check(resource.readAllBytes().length > 0, "external JAR resource namespace");
            }
        }
        catch (Exception | AssertionError error)
        {
            checks.results.add("FAIL: " + error);
            error.printStackTrace();
        }

        checks.write("common-results.txt");
    }

    public void check(boolean condition, String description)
    {
        if (!condition)
        {
            throw new AssertionError(description);
        }

        this.results.add("PASS: " + description);
    }

    public void checkFailure(Throwable error)
    {
        this.results.add("FAIL: " + error);
        error.printStackTrace();
    }

    public void write(String name)
    {
        try
        {
            Path directory = Path.of(System.getProperty("bbs.example.reportDir", "../build/addon-example"));
            Files.createDirectories(directory);
            Files.write(directory.resolve(name), this.results);
        }
        catch (Exception error)
        {
            throw new IllegalStateException("Cannot write addon verification results", error);
        }
    }

    private void registries()
    {
        MapFactory<Object, String> factory = new MapFactory<>();
        Link id = Link.create("check:object");
        factory.register(id, Object.class, "metadata");
        this.check("metadata".equals(factory.copy().getData(id)), "registry copy preserves metadata");
        factory.register(id, StringBuilder.class, "replacement");
        this.check(factory.getTypeSilent(new Object()) == null, "replacement clears stale inverse ID");
        factory.register(Link.create("check:alias"), StringBuilder.class);
        factory.register(id, StringBuilder.class, "updated");
        this.check(id.equals(factory.copy().getType(new StringBuilder())), "registry copy preserves canonical alias selection");
        factory.unregister("check:alias");
        this.check(id.equals(factory.getType(new StringBuilder())), "removing alias preserves surviving canonical ID");
        factory.unregister(id);
        this.check(factory.getTypeClass(id) == null && factory.getData(id) == null, "unregister removes type and metadata");
    }

    private void events()
    {
        EventBus bus = new EventBus();
        List<String> calls = new ArrayList<>();
        Observer observer = new Observer(calls);
        bus.register(observer);
        bus.register(observer);
        bus.post(new ChildEvent());
        this.check(calls.equals(List.of("high", "child", "base", "contract")), "priority, inheritance and diamond interface dispatch once");
        bus.unregister(observer);
        bus.post(new ChildEvent());
        this.check(calls.size() == 4, "unsubscribe prevents further delivery");
        boolean invalid = false;

        try
        {
            bus.register(new InvalidSubscriber());
        }
        catch (IllegalArgumentException expected)
        {
            invalid = true;
        }

        this.check(invalid, "invalid subscriber signature rejected");
        boolean[] delivered = {false};
        bus.register(new Object()
        {
            @Subscribe(priority = 10)
            private void fail(ChildEvent event)
            {
                throw new AssertionError("Intentional verification failure");
            }

            @Subscribe
            private void continueAfterFailure(ChildEvent event)
            {
                delivered[0] = true;
            }
        });
        bus.post(new ChildEvent());
        this.check(delivered[0], "subscriber failure does not prevent later delivery");
    }

    private void persistence()
    {
        ExampleForm form = (ExampleForm) BBSMod.getForms().create(Link.create("bbs_example:model"));
        MapType data = new MapType();
        data.putFloat("example_strength", 7F);
        form.fromData(data);
        this.check(form.strength.get() == 7F, "form property alias migrates");
        data.putFloat("bbs_example:strength", 9F);
        form.fromData(data);
        this.check(form.strength.get() == 9F, "canonical property wins over legacy alias");
        ModelForm root = new ModelForm();
        BodyPart part = new BodyPart("0");
        part.setForm(form);
        root.parts.addBodyPart(part);
        this.check(FormUtils.getProperty(root, "0/example_strength") == form.strength, "bodypart property alias resolves");
        FormProperties properties = new FormProperties("properties");
        KeyframeChannel<Float> channel = properties.getOrCreate(root, "0/example_strength");
        channel.insert(0F, 4F);
        FormProperties restored = new FormProperties("properties");
        restored.fromData(properties.toData());
        restored.applyProperties(root, 0F);
        this.check(form.strength.get() == 4F, "bodypart channel save/load/playback");
        MapType legacyChannel = new MapType();
        legacyChannel.put("0/example_strength", channel.toData());
        restored.fromData(legacyChannel);
        this.check(restored.get("0/bbs_example:strength") instanceof KeyframeChannel, "saved bodypart channel alias migrates");
        MapType unknown = new MapType();
        unknown.putString("type", "missing_addon:factory");
        unknown.putString("payload", "keep me");
        MapType tracks = new MapType();
        tracks.put("missing_addon:channel", unknown);
        tracks.put("0/bbs_example:strength", unknown);
        restored.fromData(tracks);
        this.check(restored.getOrCreate(root, "0/bbs_example:strength") == null
            && restored.toData().asMap().has("0/bbs_example:strength"), "opening timeline preserves unavailable property factory");
        this.check(restored.get("missing_addon:channel") instanceof ValueOpaque
            && unknown.equals(restored.toData().asMap().get("missing_addon:channel")), "absent keyframe factory data survives save/load");
        data = new MapType();
        data.putString("missing_addon:property", "preserved");
        form.fromData(data);
        this.check("preserved".equals(form.toData().asMap().getString("missing_addon:property")), "absent form property survives save/load");
        form.fromData(new MapType());
        this.check(!form.toData().asMap().has("missing_addon:property"), "reloading form clears stale opaque data");
        boolean cycle = false;
        FormPropertyAliases.register("check:a", "check:b");

        try
        {
            FormPropertyAliases.register("check:b", "check:a");
        }
        catch (IllegalArgumentException expected)
        {
            cycle = true;
        }

        this.check(cycle && "check:b".equals(FormPropertyAliases.get("check:a")), "alias cycle rejected atomically");
    }

    private void tracks()
    {
        ReplayKeyframes keyframes = new ReplayKeyframes("keyframes");
        StubEntity entity = new StubEntity();
        entity.getExtraVariables()[9] = 3F;
        keyframes.record(0, entity, List.of("actions"));
        entity.getExtraVariables()[9] = 0F;
        keyframes.apply(0, entity);
        this.check(entity.getExtraVariables()[9] == 3F, "custom channel capture and playback");
        ReplayKeyframes restored = new ReplayKeyframes("keyframes");
        restored.fromData(keyframes.toData());
        entity.getExtraVariables()[9] = 0F;
        restored.apply(0, entity);
        this.check(entity.getExtraVariables()[9] == 3F, "custom replay channel save/load");
        MapType absent = new MapType();
        absent.put("missing_addon:channel", keyframes.get("bbs_example:signal").toData());
        restored.fromData(absent);
        this.check(restored.get("missing_addon:channel") instanceof ValueOpaque
            && restored.toData().asMap().has("missing_addon:channel"), "absent replay definition preserves channel");
        MapType incompatible = new MapType();
        MapType unavailable = new MapType();
        unavailable.putString("type", "missing_addon:factory");
        incompatible.put("bbs_example:signal", unavailable);
        restored.fromData(incompatible);
        this.check(restored.get("bbs_example:signal") instanceof ValueOpaque, "incompatible registered channel factory is preserved");
        restored.apply(0, entity);
        restored.fromData(keyframes.toData());
        this.check(restored.get("bbs_example:signal") instanceof KeyframeChannel, "registered channel restored after opaque reload");
        ReplayTrackRegistry local = new ReplayTrackRegistry();
        int[] attempts = {0};
        local.register(new ReplayTrack<>("check:failure", KeyframeFactories.FLOAT,
            ReplayTrack.Category.ACTIONS, "actions"), context ->
        {
            attempts[0]++;
            throw new AssertionError("Intentional callback failure");
        }, null);
        local.attach(restored);
        local.record(restored, 0, entity, null);
        local.record(restored, 1, entity, null);
        this.check(attempts[0] == 1, "failing capture callback disabled after first error");
        this.check(VanillaAccess.unwrap(entity).isEmpty(), "synthetic entity bridge has no fake vanilla entity");
        TrackPresentationRegistry registry = new TrackPresentationRegistry();
        registry.register(new TrackPresentation("check:child", "label", 1, "check:group", "group", "check:missing", 0));
        this.check(registry.freezeValid().containsKey("check:child") && registry.get("check:child") == null,
            "malformed hierarchy rejected without stopping other addons");
    }

    private interface Contract
    {}

    private interface Left extends Contract
    {}

    private interface Right extends Contract
    {}

    private static class BaseEvent
    {}

    private static final class ChildEvent extends BaseEvent implements Left, Right
    {}

    private static class ParentObserver
    {
        private final List<String> calls;

        private ParentObserver(List<String> calls)
        {
            this.calls = calls;
        }

        @Subscribe
        private void base(BaseEvent event)
        {
            this.calls.add("base");
        }
    }

    private static final class Observer extends ParentObserver
    {
        private final List<String> calls;

        private Observer(List<String> calls)
        {
            super(calls);
            this.calls = calls;
        }

        @Subscribe(priority = 10)
        private void high(ChildEvent event)
        {
            this.calls.add("high");
        }

        @Subscribe
        private void child(ChildEvent event)
        {
            this.calls.add("child");
        }

        @Subscribe
        private void contract(Contract event)
        {
            this.calls.add("contract");
        }
    }

    private static final class InvalidSubscriber
    {
        @Subscribe
        private void invalid()
        {}
    }
}
