import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.Film2To3Converter;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Checks the conversion of CML 2 films with data in the shapes CML 2 saves. */
public final class Cml2ConversionCheck
{
    private static final double EPSILON = 1.0E-3D;

    private static int failures;

    private final MapType film;
    private final MigrationContext context = new MigrationContext();

    public static void main(String[] args)
    {
        KeyframeFactories.setup();
        structures();
        blocks();
        visibility();
        materials();
        colors();
        solvers();
        otherForms();
        nested();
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
        this.film = new Film2To3Converter().convert(DataToString.mapFromString("{schema_version:2," + film + "}"), this.context);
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
}
