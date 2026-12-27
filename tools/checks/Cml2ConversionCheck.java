import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.film.replays.PlayerAnimationChannels;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.Film2To3Converter;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.modifiers.array.ArrayModifier;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.formula.MathModifier;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;
import mchorse.bbs_mod.modifiers.trail.CopyInstance;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;
import mchorse.bbs_mod.utils.pose.Transform;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import org.joml.Matrix4f;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;

/** Checks the conversion of CML 2 films with data in the shapes CML 2 saves. */
public final class Cml2ConversionCheck
{
    private static final double EPSILON = 1.0E-3D;

    private static int failures;

    private final MapType film;
    private final MigrationContext context;

    public static void main(String[] args)
    {
        KeyframeFactories.setup();
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);
        structures();
        blocks();
        visibility();
        materials();
        colors();
        solvers();
        otherForms();
        nested();
        shake();
        illusion();
        colorWheels();
        states();
        screenEffects();
        cameraClips();
        customCurves();
        losses();
        actions();

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("Cml2ConversionCheck passed");
    }

    private static void structures()
    {
        Cml2ConversionCheck check = form("id:\"bbs:structure\",structure_file:\"structures/house/a.nbt\",biome_id:\"minecraft:desert\","
            + "structure_light:{enabled:1b,intensity:9},scale_x:2.0f,scale_y:1.0f,scale_z:1.0f,transform:{s:[3.0f,1.0f,1.0f]}",
            track("structure_file", "string", "{tick:0.0f,value:\"world:b.nbt\"}")
                + "," + track("structure_light", "structure_light_settings", "{tick:5.0f,value:{enabled:1b,intensity:4}}")
                + "," + track("transform", "transform", "{tick:0.0f,value:{}}"));
        MapType form = check.form();

        expect("a structure is found by its id", form.getString("structure").equals("assets:house/a"));
        expect("the biome of a structure is kept", form.getString("biome").equals("minecraft:desert"));
        expect("the light of a structure is kept", form.getBool("emit_light") && form.getInt("light_intensity") == 9);
        expect("the own scale goes to the transform", near(form.getMap("transform").getList("s").getFloat(0), 6D));
        expect("a saved structure is found", check.value("structure", 0).asString().equals("minecraft:b"));
        expect("the track of the light is two", check.value("light_intensity", 0).asNumeric().intValue() == 4 && check.has("emit_light"));
        expect("the scale goes to the track of the transform", near(((MapType) check.value("transform", 0)).getList("s").getFloat(0), 2D));
        expect("nothing old is left", !form.has("structure_file") && !form.has("scale_x") && !check.has("structure_light"));
        expect("no structure stays without one", form("id:\"bbs:structure\"", "").form().getString("structure", "none").isEmpty());
        expect("a file out of the folder is reported", form("id:\"bbs:structure\",structure_file:\"x/a.nbt\"", "").reported("x/a.nbt"));
    }

    private static void blocks()
    {
        Cml2ConversionCheck check = form("id:\"bbs:block\",breaking:5", track("breaking", "integer", "{tick:0.0f,value:7}"));

        expect("the crack of a block is kept", near(check.form().getFloat("destroy_stage"), 5D));
        expect("the crack is animated", near(check.value("destroy_stage", 0).asNumeric().doubleValue(), 7D));
    }

    private static void visibility()
    {
        Cml2ConversionCheck check = form("id:\"bbs:model\",render:0b", "");

        expect("a form that is not drawn is hidden", !check.form().getBool("visible", true) && !check.form().has("render"));

        check = form("id:\"bbs:model\"", track("render", "boolean", "{tick:0.0f,value:1b},{tick:10.0f,value:0b}")
            + "," + track("visible", "boolean", "{tick:0.0f,value:0b},{tick:5.0f,value:1b}"));
        expect("a form shows while both switches are on", !check.on("visible", 0) && check.on("visible", 1) && !check.on("visible", 2));
        expect("the second switch is gone", !check.has("render"));
    }

    private static void materials()
    {
        Cml2ConversionCheck check = form("id:\"bbs:model\",material_textures:{skin:\"assets:a.png\"}", track("texture.materials.skin", "link", "{tick:0.0f,value:\"assets:b.png\"}"));

        expect("the texture of a material is kept", check.form().getMap("materials").getMap(ValueMaterials.key("skin")).getString("texture").equals("assets:a.png"));
        expect("the texture of a material is animated", check.has("materials/" + ValueMaterials.key("skin") + "/texture"));
    }

    private static void colors()
    {
        Cml2ConversionCheck check = form("id:\"bbs:model\",color:{color:-65536,contrast:0.5f}",
            track("color", "color", "{tick:0.0f,value:-1},{tick:4.0f,value:{color:-16711936,brightness:0.25f}}"));
        MapType grade = check.form().getList("modifiers").getMap(0);
        String id = grade.getString("instance_id");

        expect("the color is a number", check.form().getInt("color") == -65536);
        expect("the grade of the color is a modifier", grade.getString("type").equals("bbs:color_grade") && near(grade.getFloat("contrast"), 1.5D));
        expect("the keys of the color are numbers", check.value("color", 1).asNumeric().intValue() == -16711936);
        expect("the grade is animated", near(check.modifierValue(id, "brightness", 1), 0.25D) && near(check.modifierValue(id, "contrast", 1), 1D));
    }

    private static void solvers()
    {
        MapType form = form("id:\"bbs:model\",ik:{hand:{controller:\"target\",depth:3,bend_offset:1.5707963d,pole_bone:\"elbow\"}},"
            + "springs:{chains:{tail:{end_bone:\"tip\",pull_strength:2.0f}},wind:{power:3.0f}},"
            + "constraints:{joints:{hand:{active:1b,lower:[-10.0f,-20.0f,-30.0f],upper:[10.0f,20.0f,30.0f]}}}", "").form();
        String bones = form.getMap("bones").toString();

        expect("the chain has its target", bones.contains("target") && bones.contains("elbow"));
        expect("the pole turns in degrees", bones.contains("90.0"));
        expect("the spring is kept", form.getMap("bones").has("tail") && bones.contains("tip"));
        expect("the limits are kept", bones.contains("-30.0"));
        expect("the wind is kept", form.getMap("wind").toString().contains("3.0"));
        expect("the old solvers are gone", !form.has("ik") && !form.has("springs") && !form.has("constraints"));
    }

    private static void otherForms()
    {
        MapType trail = form("id:\"bbs:trail\",color:-65536", "").form();
        MapType fluid = form("id:\"bbs:fluid\",mode:\"PROCEDURAL\",sizeX:3.0f", "").form();
        Cml2ConversionCheck particles = form("id:\"bbs:vanilla_particles\",color:-1,color_mode:1,color2:-1", track("color", "color", "{tick:0.0f,value:-65536}"));
        Cml2ConversionCheck item = form("id:\"bbs:item\",using_item:1.0d,item_use_time:10.0d,stack:{id:\"minecraft:bow\"}",
            track("using_item", "double", "{tick:0.0f,value:0.0d},{tick:4.0f,value:0.0d,interp:\"constant\"},{tick:8.0f,value:1.0d}"));

        expect("a trail has its color at both ends", trail.getInt("start_color") == -65536 && trail.getInt("end_color") == -65536 && !trail.has("color"));
        expect("a fluid keeps its mode and size", fluid.getInt("mode") == 1 && near(fluid.getFloat("width"), 3D));
        expect("the particles are tinted", particles.form().getBool("colored") && particles.has("colored") && particles.reported("color_mode"));
        expect("a bow is half drawn", item.form().getBool("using") && near(item.form().getFloat("use_progress"), 0.5D));
        expect("an item is used from its key on", !item.on("using", 0) && item.on("using", 1) && near(item.keys("using").getMap(1).getFloat("tick"), 8D));
        expect("a label reports what it loses", form("id:\"bbs:label\",underline:1b,fontWeight:400", "").reported("underline"));
    }

    private static void nested()
    {
        Cml2ConversionCheck check = form("id:\"bbs:model\",bodyParts:{parts:[{form:{id:\"bbs:block\",breaking:3,color:{color:-1,hue:90.0f}}}]},"
            + "states:[{id:\"a\",properties:{" + track("0/breaking", "integer", "{tick:0.0f,value:2}") + "}}]", track("0/render", "boolean", "{tick:0.0f,value:0b}"));
        MapType part = check.form().getList("parts").getMap(0).getMap("form");

        expect("a body part is converted", near(part.getFloat("destroy_stage"), 3D) && part.getList("modifiers").size() == 1);
        expect("the track of a body part is converted", check.has("0/visible"));
        expect("an animation state is converted", check.form().getList("states").getMap(0).getMap("properties").has("0/destroy_stage"));
    }

    /** The formulas against the ones of CML 2. */
    private static void shake()
    {
        for (int active : new int[] {0b0011000, 0b0111111, 0b0000010, 0b0010100})
        {
            Cml2ConversionCheck check = form("id:\"bbs:model\",shake:{shake:3.0f,shake_amount:5.0f,active:" + active + "}", "");

            for (float tick : new float[] {0F, 7F, 31.5F})
            {
                expect("the shake " + active + " is the same at " + tick, same(check.playback().transform(tick, InstanceContext.ROOT), shaken(tick, 3F, 5F, active)));
            }
        }

        Cml2ConversionCheck keyed = form("id:\"bbs:model\"", track("shake", "shake_settings",
            "{tick:0.0f,value:{shake:2.0f,shake_amount:0.0f,active:1}},{tick:10.0f,value:{shake:4.0f,shake_amount:8.0f,active:2}}"));

        expect("the shake grows between its keys", same(keyed.playback().transform(5F, InstanceContext.ROOT), shaken(5F, 3F, 4F, 1)));
        expect("the axes of the shake change at a key", same(keyed.playback().transform(12F, InstanceContext.ROOT), shaken(12F, 4F, 8F, 2)));

        Cml2ConversionCheck old = form("id:\"bbs:model\"", track("shake", "float", "{tick:0.0f,value:2.0f}") + "," + track("shake_amount", "float", "{tick:0.0f,value:0.0f},{tick:10.0f,value:10.0f}"));

        expect("the older tracks of the shake are joined", same(old.playback().transform(5F, InstanceContext.ROOT), shaken(5F, 2F, 5F, 0b0011000)));
        expect("a still form has no modifiers", !form("id:\"bbs:model\",shake:{shake:3.0f,shake_amount:0.0f}", "").form().has("modifiers"));
    }

    private static Transform shaken(float time, float shake, float amount, int active)
    {
        Transform transform = new Transform();
        double x = time / shake;
        double sin = Math.sin(x);
        double cos = Math.cos(x);

        if (active == 0b0011000)
        {
            transform.rotate.y = (float) Math.toRadians(sin * sin * cos * Math.cos(x / 2D) * amount);
            transform.rotate.x = (float) Math.toRadians(cos * sin * sin * amount);

            return transform;
        }

        transform.translate.x = (active & 1) == 0 ? 0F : (float) (sin * amount);
        transform.translate.y = (active & 2) == 0 ? 0F : (float) (-sin * amount);
        transform.translate.z = (active & 4) == 0 ? 0F : (float) (cos * amount);
        transform.rotate.y = (active & 8) == 0 ? 0F : (float) Math.toRadians(sin * amount);
        transform.rotate.x = (active & 16) == 0 ? 0F : (float) Math.toRadians(cos * amount);
        transform.rotate.z = (active & 32) == 0 ? 0F : (float) Math.toRadians(sin * amount);

        return transform;
    }

    private static boolean same(Transform a, Transform b)
    {
        return a.createMatrix().equals(new Matrix4f(b.createMatrix()), 1.0E-3F);
    }

    /** The place and the opacity of every copy against the ones of CML 2. */
    private static void illusion()
    {
        copies("count:7,spread:2.0f,offset:0.5f,opacity:0.8f", 7, 4, false, false, false);
        copies("count:5,directions:21,uniform:1b,spacing:1.5f,offset:0.25f,opacity:0.6f,invert:1b", 5, 3, true, true, false);
        copies("count:3,directions:8,uniform:1b,spacing:2.0f,opacity:0.3f,opacity_uniform:1b", 3, 1, true, false, true);

        Cml2ConversionCheck check = form("id:\"bbs:model\",illusion:{count:2,directions:1,uniform:1b,spacing:1.0f,delay:3.0f,gradual:1b,"
            + "transform:{s:[3.0f,1.0f,1.0f],r:[0.0f,1.5707964f,0.0f]},glow:1.0f}", track("illusion", "illusion",
            "{tick:0.0f,value:{count:2,directions:1,uniform:1b,spacing:1.0f}},{tick:10.0f,value:{count:4,directions:1,uniform:1b,spacing:3.0f}}"));
        Playback playback = check.playback();
        List<CopyInstance> copies = playback.copies(5F);

        expect("the count of the copies is animated", copies.size() == 4);
        expect("the space between the copies is animated", near(playback.transform(5F, copies.get(2).context()).translate.z, 4D));
        expect("what an illusion cannot keep is reported", form("id:\"bbs:model\",illusion:{count:1,glow:1.0f,real:1b}", "").reported("illusion.glow"));

        check = form("id:\"bbs:model\",illusion:{count:2,delay:3.0f,gradual:1b,transform:{s:[3.0f,1.0f,1.0f],r:[0.0f,1.5707964f,0.0f]}}", "");
        copies = check.playback().copies(20F);
        expect("the copies grow little by little", near(copies.get(1).scaleX(), 2D) && near(copies.get(2).scaleX(), 3D));
        expect("the copies turn little by little", near(copies.get(1).rotation().y(), 45D) && near(copies.get(2).rotation().y(), 90D));
        expect("the copies are late", near(copies.get(2).context().getTimeOffset(), 6D));
        expect("a second layer is reported", form("id:\"bbs:model\",illusion:{count:1},illusion_overlay:{count:1}", "").reported("illusion_overlay"));
    }

    private static void copies(String settings, int count, int sides, boolean uniform, boolean invert, boolean flat)
    {
        MapType data = DataToString.mapFromString("{" + settings + "}");
        Playback playback = form("id:\"bbs:model\",illusion:{" + settings + "}", "").playback();
        List<CopyInstance> copies = playback.copies(20F);
        float[][] all = {{0F, 0F, 1F}, {1F, 0F, 0F}, {-1F, 0F, 0F}, {0F, 0F, -1F}, {0F, 1F, 0F}};
        int[] used = sides == 4 ? new int[] {0, 1, 2, 3} : sides == 3 ? new int[] {0, 1, 4} : new int[] {2};
        int last = (count + sides - 1) / sides;

        expect("there are as many copies as illusions", copies.size() == count + 1);
        expect("the form itself stays", playback.transform(20F, copies.get(0).context()).isDefault());

        for (int i = 0; i < count; i++)
        {
            CopyInstance copy = copies.get(i + 1);
            float[] side = all[used[i % sides]];
            int rank = i / sides + 1;
            float distance = uniform ? data.getFloat("spacing") * rank + data.getFloat("offset")
                : data.getFloat("spread") * (rank * last - rank * (rank - 1) / 2F) / last + data.getFloat("offset");
            float fade = (rank - 0.5F) / last;
            float opacity = 1F - data.getFloat("opacity") * (flat ? 1F : invert ? 1F - fade : fade);
            Transform transform = playback.transform(20F, copy.context());

            expect("the illusion " + i + " is in its place", near(transform.translate.x, side[0] * distance)
                && near(transform.translate.y, side[1] * distance) && near(transform.translate.z, side[2] * distance));
            expect("the illusion " + i + " has its opacity", near(copy.alpha(), opacity));
        }
    }

    private static void colorWheels()
    {
        Cml2ConversionCheck check = new Cml2ConversionCheck("camera:[{type:\"bbs:color\",duration:20,"
            + numbers("liftR", "{tick:0.0f,value:-0.4d}") + "," + numbers("liftG", "{tick:0.0f,value:0.8d}") + "," + numbers("brightness", "{tick:0.0f,value:0.4d}") + ","
            + numbers("gainB", "{tick:0.0f,value:0.0d},{tick:10.0f,value:2.0d}") + "," + numbers("gammaR", "{tick:0.0f,value:-2.0d}") + "}]");
        MapType channels = check.camera().getMap("channels");
        Color lift = FsChannels.read(channels.getMap("grade.lift"), KeyframeFactories.COLOR).interpolate(0F, null).copy();
        Color gain = FsChannels.read(channels.getMap("grade.gain"), KeyframeFactories.COLOR).interpolate(5F, null).copy();
        double brightness = FsChannels.numbers(channels.getMap("grade.brightness")).interpolate(0F, 0D);

        expect("a lift below 0 goes to the brightness", close(lift.r + brightness, 0F) && close(lift.g + brightness, 0.3F) && close(lift.b + brightness, 0.1F));
        expect("the gain is animated", close(gain.b, 0.25F) && close(gain.r, 0F));
        expect("a gamma below 0 is reported", check.reported("grade.gamma") && !check.reported("grade.gain") && !check.reported("grade.lift"));
        expect("the numbers of the wheels are gone", !check.camera().has("liftR"));
    }

    private static void states()
    {
        Cml2ConversionCheck check = states("", numbers("using_item", "{tick:0.0f,value:0.0d,interp:\"constant\"},{tick:5.0f,value:1.0d}") + ","
            + numbers("item_use_time", "{tick:5.0f,value:0.0d},{tick:15.0f,value:10.0d}") + "," + numbers("blocking", "{tick:0.0f,value:0.0d}") + ","
            + numbers("death_time", "{tick:20.0f,value:0.0d},{tick:30.0f,value:10.0d}"));
        PlayerAnimationState state = check.player(10);

        expect("an item is used", state.has(PlayerAnimationState.USING_ITEM) && state.useTicks() == 5);
        expect("an item is not used before", !check.player(3).has(PlayerAnimationState.USING_ITEM));
        expect("a death is played", check.player(25).isDead() && check.player(25).deathTicks() == 5 && !state.isDead());
        expect("the arm still swings", check.player(3).swingProgress() > 0F && check.player(12).swingProgress() == 0F);
        expect("a rider swings the arm too", states("", numbers("riding", "{tick:0.0f,value:1.0d}")).player(3).swingProgress() > 0F);
        expect("a trident spins the body", states("", numbers("riptide", "{tick:0.0f,value:1.0d}")).player(3).pose().equals("SPIN_ATTACK"));
        expect("a recording with no state keeps its animation", !states("", numbers("riding", "{tick:0.0f,value:0.0d}")).replay().getMap("keyframes").has("action_riding"));
        expect("an actor dies from its health", states("actor:1b,", numbers("death_time", "{tick:0.0f,value:3.0d}")).reported("death_time"));
    }

    private static Cml2ConversionCheck states(String replay, String tracks)
    {
        return new Cml2ConversionCheck("replays:[{" + replay + "keyframes:{" + tracks + "},actions:[{type:\"bbs:swipe\",tick:2,duration:1}]}]");
    }

    /** The state of the player at a tick, as it is played. */
    private PlayerAnimationState player(int tick)
    {
        MapType tracks = this.replay().getMap("keyframes");
        PlayerAnimationChannels channels = new PlayerAnimationChannels();
        PlayerAnimationState[] state = new PlayerAnimationState[1];
        IEntity entity = (IEntity) Proxy.newProxyInstance(IEntity.class.getClassLoader(), new Class<?>[] {IEntity.class}, (proxy, method, arguments) ->
        {
            if (method.getName().equals("setPlayerAnimationState"))
            {
                state[0] = (PlayerAnimationState) arguments[0];
            }

            return method.getReturnType() == boolean.class ? false : null;
        });

        for (KeyframeChannel<?> channel : channels.getChannels())
        {
            if (tracks.has(channel.getId()))
            {
                channel.fromData(tracks.get(channel.getId()));
            }
        }

        channels.apply(tick, entity);

        return state[0];
    }

    private static String numbers(String id, String keys)
    {
        return id + ":{type:\"double\",keyframes:[" + keys + "]}";
    }

    private static boolean close(double a, double b)
    {
        return Math.abs(a - b) < 0.005D;
    }

    /** The values of the effects against the ones CML 2 read. */
    private static void screenEffects()
    {
        Cml2ConversionCheck eye = clip("eye", numbers("size", "{tick:0.0f,value:1.0d}") + "," + numbers("height", "{tick:0.0f,value:0.0d},{tick:10.0f,value:1.0d}") + ","
            + numbers("color_opacity", "{tick:0.0f,value:0.5d}"));

        expect("the eyelids close by their height", near(eye.effect("eye.size", 5F), 0.5D));
        expect("the edge of the eyelids is hard by default", near(eye.effect("eye.smoothness", 0F), 0D));
        expect("the eyelids keep their opacity", Math.abs((eye.color("eye.color") >>> 24) - 128) <= 1);

        Cml2ConversionCheck bars = clip("letterbox", "use_keyframes:1b," + numbers("size", "{tick:0.0f,value:4.0d}") + "," + numbers("height", "{tick:0.0f,value:0.8d}") + ",color:255");

        expect("the height of the bars goes before the size", near(bars.effect("letterbox.size", 0F), 0.2D));
        expect("the bars are opaque", bars.color("letterbox.color") == 0xFF0000FF);
        expect("bars with nothing written have a height", near(clip("letterbox", "use_keyframes:1b").effect("letterbox.size", 0F), 0.1D));
        expect("the bars without keyframes keep their fields", near(clip("letterbox", "use_keyframes:0b,uniform:{height:0.4d,rotation:15.0d}").effect("letterbox.rotation", 0F), 15D));
        expect("bars that do not fill the picture are reported", clip("letterbox", "use_keyframes:0b,uniform:{width:0.5d}").reported("letterbox.width"));

        Cml2ConversionCheck cinematic = clip("cinematic", numbers("heat_strength", "{tick:0.0f,value:0.4d}") + "," + numbers("heat_scale", "{tick:0.0f,value:20.0d}") + ","
            + numbers("lensDistortion", "{tick:0.0f,value:2.0d}") + ",lens_radius:{type:\"lens_radius_settings\",keyframes:[{tick:0.0f,value:{x:0.5f,y:0.75f}}]}");

        expect("the heat has its speed and its scale", near(cinematic.effect("heat.speed", 0F), 0.25D) && near(cinematic.effect("heat.scale", 0F), 5D));
        expect("the lens is sharpened by default", near(cinematic.effect("lens.sharpen", 0F), 1D));
        expect("the lens has its two sides", near(cinematic.effect("lens.radius_x", 0F), 0.5D) && near(cinematic.effect("lens.radius_y", 0F), 0.75D));
        expect("an effect that is the same is not reported", cinematic.context.getIssues().isEmpty() && eye.context.getIssues().isEmpty());
        expect("a moved aberration is reported", clip("cinematic", numbers("aberration_center_x", "{tick:0.0f,value:0.2d}")).reported("aberration_center_x"));
        expect("an effect that fades with its shape is reported", clip("letterbox", "use_keyframes:0b,uniform:{rotation:15.0d},envelope:{enabled:1b}").reported("letterbox.envelope"));
    }

    private static void cameraClips()
    {
        MapType video = clip("video", "video:\"assets:video/a.mp4\",x:10,y:-5,width:50,height:40,opacity:0.5f,volume:50").camera();

        expect("a video is where it was", near(video.getMap("uniform").getDouble("x"), 10D) && near(video.getMap("uniform").getDouble("width"), 50D)
            && near(video.getMap("uniform").getDouble("opacity"), 0.5D) && !video.has("width"));
        expect("a loud sound stays loud", near(clip("audio", "volume:250").camera().getDouble("volume"), 2.5D));
        expect("an image fills the picture by default", near(clip("image", "texture:\"assets:a.png\"").camera().getMap("uniform").getDouble("width"), 100D));
        expect("the color of an old image is a track", clip("image", "color:255").camera().getMap("color").getList("keyframes").getMap(0).getInt("value") == 255);
        expect("the sky of a curve is found", clip("curve", "chroma_sky:{type:\"chroma_sky_settings\",keyframes:[{tick:0.0f,value:{enabled:1b,color:255}}]}")
            .camera().getMap("channels").has("chroma_sky_enabled"));

        MapType point = clip("path", "points:[{point:{x:1.0d,y:2.0d,z:3.0d},angle:{yaw:0.0f,pitch:0.0f,roll:0.0f,fov:70.0f,distance:4.0f}}]").camera().getList("points").getMap(0).getMap("point");

        expect("the point of a path is ahead", near(point.getDouble("x"), 1D) && near(Math.abs(point.getDouble("z") - 3D), 4D));
    }

    /** A curve that goes to the double and comes back. */
    private static void customCurves()
    {
        MigrationContext context = new MigrationContext();
        MapType curve = DataToString.mapFromString("{channel:{type:\"double\",keyframes:[{tick:0.0f,value:0.0d},{tick:0.5f,value:2.0d},{tick:1.0f,value:1.0d}]}}");

        context.curves(Map.of("mine", curve));

        Cml2ConversionCheck check = new Cml2ConversionCheck("camera:[{type:\"bbs:keyframe\",x:{type:\"double\",keyframes:[{tick:0.0f,value:10.0d,interp:\"mine\"},{tick:20.0f,value:20.0d}]}}],"
            + "replays:[{form:{id:\"bbs:model\"},properties:{" + track("color", "color", "{tick:0.0f,value:-16777216,interp:\"mine\"},{tick:10.0f,value:-1}") + ","
            + track("transform", "transform", "{tick:0.0f,value:{},interp:\"mine\"},{tick:10.0f,value:{s:[3.0f,1.0f,1.0f],t:[4.0f,0.0f,0.0f]}}") + "}}]", context);
        KeyframeChannel<Double> x = FsChannels.numbers(check.camera().getMap("x"));
        Transform transform = FsChannels.read(check.replay().getMap("properties").getMap("transform"), KeyframeFactories.TRANSFORM).interpolate(5F, new Transform());

        expect("a drawn curve goes over its values", near(x.interpolate(10F, 0D), 30D) && near(x.interpolate(5F, 0D), 20D) && near(x.interpolate(20F, 0D), 20D));
        expect("a drawn curve moves a form", near(transform.translate.x, 8D) && near(transform.scale.x, 5D));
        expect("a drawn curve is not reported", !check.reported("interp.mine"));
        expect("a curve that is not found is reported", new Cml2ConversionCheck("camera:[{type:\"bbs:keyframe\",x:{type:\"double\",keyframes:[{tick:0.0f,value:1.0d,interp:\"mine\"}]}}]").reported("interp.mine"));
        expect("the curve of a path is checked too", clip("path", "interpPoint:\"mine\"").reported("interp.mine"));
    }

    private static Cml2ConversionCheck clip(String type, String fields)
    {
        return new Cml2ConversionCheck("camera:[{type:\"bbs:" + type + "\",duration:20," + fields + "}]");
    }

    private double effect(String id, float tick)
    {
        return FsChannels.numbers(this.camera().getMap("channels").getMap(id)).interpolate(tick, Double.NaN);
    }

    private int color(String id)
    {
        return this.camera().getMap("channels").getMap(id).getList("keyframes").getMap(0).getInt("value");
    }

    private static void losses()
    {
        expect("a missing form is reported", form("id:\"bbs:shape\"", "").reported("bbs:shape"));
        expect("a track of an unknown type is reported", form("id:\"bbs:model\"", track("glass", "glass_settings", "{tick:0.0f,value:{}}")).reported("track.glass"));
        expect("an ordinary film reports nothing", form("id:\"bbs:model\",render:1b,visible:1b,color:-1",
            track("transform", "transform", "{tick:0.0f,value:{}}")).context.getIssues().isEmpty());
        expect("a graph of nodes is reported", new Cml2ConversionCheck("screen:[{type:\"bbs:screen_node\"}]").reported("bbs:screen_node"));
    }

    private static void actions()
    {
        Cml2ConversionCheck check = new Cml2ConversionCheck("replays:[{actions:[{type:\"bbs:projectile_attack\",damage:3.0f,target:\"2\"},{type:\"bbs:use_item\",use_ticks:9}]}]");
        MapType attack = check.replay().getList("actions").getMap(0);

        expect("a hit of a projectile is an attack", attack.getString("type").equals("bbs:attack") && attack.getMap("target").getString("replay").equals("2"));
        expect("the time of a use is reported", check.reported("use_ticks"));
    }

    private static Cml2ConversionCheck form(String form, String tracks)
    {
        return new Cml2ConversionCheck("replays:[{form:{" + form + "},properties:{" + tracks + "}}]");
    }

    private static String track(String id, String type, String keys)
    {
        return "\"" + id + "\":{type:\"" + type + "\",keyframes:[" + keys + "]}";
    }

    private static boolean near(double a, double b)
    {
        return Math.abs(a - b) < EPSILON;
    }

    private static void expect(String label, boolean condition)
    {
        if (!condition)
        {
            System.err.println("FAIL: " + label);
            failures++;
        }
    }

    private Cml2ConversionCheck(String film)
    {
        this(film, new MigrationContext());
    }

    private Cml2ConversionCheck(String film, MigrationContext context)
    {
        this.context = context;
        this.film = new Film2To3Converter().convert(DataToString.mapFromString("{schema_version:2," + film + "}"), this.context);
    }

    private Playback playback()
    {
        return new Playback(this.form(), this.replay().getMap("modifier_keyframes"));
    }

    private MapType camera()
    {
        return this.film.getList("camera").getMap(0);
    }

    private MapType replay()
    {
        return this.film.getList("replays").getMap(0);
    }

    private MapType form()
    {
        return this.replay().getMap("form");
    }

    private boolean has(String track)
    {
        return this.replay().getMap("properties").has(track);
    }

    private ListType keys(String track)
    {
        return this.replay().getMap("properties").getMap(track).getList("keyframes");
    }

    private BaseType value(String track, int key)
    {
        return this.keys(track).getMap(key).get("value");
    }

    private boolean on(String track, int key)
    {
        return this.keys(track).getMap(key).getBool("value");
    }

    private double modifierValue(String id, String parameter, int key)
    {
        return this.replay().getMap("modifier_keyframes").getMap(ModifierKeyframePaths.path(id, parameter)).getList("keyframes").getMap(key).getDouble("value");
    }

    private boolean reported(String detail)
    {
        return this.context.getIssues().stream().anyMatch((issue) -> issue.detail().equals(detail));
    }

    /** The converted modifiers of a form, evaluated by the code that plays them. */
    private static final class Playback
    {
        private final ModifierStack stack = new ModifierStack("modifiers", ModifierStackKind.FORM);
        private final ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        private final List<Modifier> ordered;

        private Playback(MapType form, MapType tracks)
        {
            this.stack.fromData(form.getList("modifiers"));
            this.maps.fromData(tracks);
            this.ordered = ModifierEvaluationOrder.merge(this.stack, null);
        }

        private Transform transform(float tick, InstanceContext instance)
        {
            Transform transform = new Transform();

            ModifierRuleHost.prepareAtPresent(this.maps, ModifierKeyframeContext.FILM_REPLAY, tick, this.ordered, instance);

            for (Modifier modifier : this.ordered)
            {
                if (modifier instanceof MathModifier math)
                {
                    math.applyPose(new PoseTarget(null, transform, null, null, null, "", ""), new ModifierEnv(tick, ModifierKeyframeContext.FILM_REPLAY, this.maps, instance));
                }
            }

            return transform;
        }

        private List<CopyInstance> copies(float tick)
        {
            for (Modifier modifier : this.ordered)
            {
                if (modifier instanceof ArrayModifier array)
                {
                    return array.level(this.ordered, ModifierKeyframeContext.FILM_REPLAY, this.maps, 0D, tick, true, null).planner().plan(tick, InstanceContext.ROOT);
                }
            }

            return List.of();
        }
    }
}
