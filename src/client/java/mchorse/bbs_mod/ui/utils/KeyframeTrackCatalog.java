package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.replays.TrackPresentation;

import java.util.Locale;
import java.util.Map;

/** Engine-independent semantic families and stable track colors. */
public final class KeyframeTrackCatalog
{
    public enum Family
    {
        POSITION(0xe77d73), ROTATION(0xe4c65b), VELOCITY(0x63b4e7), EQUIPMENT(0xe8a563),
        CONTROLS(0xc8a1e5), TRANSFORMS(0x64c78b), POSE(0xd786b9), APPEARANCE(0x7ccac7),
        LIGHTING(0xe0d48b), ANIMATION(0xb190e5), PARTICLES(0xeab879), TEXT(0x93cda6),
        AUDIO(0xb5ce77), PLAYBACK(0x89a7dd), LAYOUT(0x75bfb0), SAMPLING(0x95b9cc),
        PHYSICS(0xd49d82), ACTIONS(0xb58be5), CUSTOM(0xa9b5cf);

        public final int color;

        Family(int color)
        {
            this.color = color;
        }

        public String id()
        {
            return this.name().toLowerCase(Locale.ROOT);
        }
    }

    private static final Map<String, Family> EXACT = Map.ofEntries(
        Map.entry("x", Family.POSITION), Map.entry("y", Family.POSITION), Map.entry("z", Family.POSITION),
        Map.entry("yaw", Family.ROTATION), Map.entry("pitch", Family.ROTATION), Map.entry("roll", Family.ROTATION),
        Map.entry("headyaw", Family.ROTATION), Map.entry("bodyyaw", Family.ROTATION),
        Map.entry("vx", Family.VELOCITY), Map.entry("vy", Family.VELOCITY), Map.entry("vz", Family.VELOCITY),
        Map.entry("velocity", Family.VELOCITY), Map.entry("selectedslot", Family.EQUIPMENT),
        Map.entry("itemstack", Family.EQUIPMENT), Map.entry("visible", Family.APPEARANCE),
        Map.entry("texture", Family.APPEARANCE), Map.entry("texturetrack", Family.APPEARANCE),
        Map.entry("model", Family.APPEARANCE), Map.entry("slim", Family.APPEARANCE),
        Map.entry("blockstate", Family.APPEARANCE), Map.entry("biome", Family.APPEARANCE),
        Map.entry("structure", Family.APPEARANCE), Map.entry("mobid", Family.APPEARANCE),
        Map.entry("mobnbt", Family.APPEARANCE), Map.entry("renderfluid", Family.APPEARANCE),
        Map.entry("billboard", Family.TRANSFORMS), Map.entry("scale", Family.TRANSFORMS),
        Map.entry("anchor", Family.TRANSFORMS), Map.entry("wind", Family.ANIMATION),
        Map.entry("actions", Family.ANIMATION), Map.entry("effect", Family.PARTICLES),
        Map.entry("settings", Family.PARTICLES), Map.entry("count", Family.PARTICLES),
        Map.entry("frequency", Family.PARTICLES), Map.entry("max", Family.PARTICLES),
        Map.entry("length", Family.PARTICLES), Map.entry("local", Family.PARTICLES),
        Map.entry("paused", Family.PLAYBACK), Map.entry("loop", Family.PLAYBACK),
        Map.entry("offset", Family.PLAYBACK), Map.entry("global", Family.PLAYBACK),
        Map.entry("volume", Family.AUDIO), Map.entry("linear", Family.SAMPLING),
        Map.entry("mipmap", Family.SAMPLING), Map.entry("crop", Family.LAYOUT),
        Map.entry("resizecrop", Family.LAYOUT), Map.entry("width", Family.LAYOUT),
        Map.entry("depth", Family.LAYOUT), Map.entry("radius", Family.LAYOUT),
        Map.entry("height", Family.LAYOUT), Map.entry("uniformsize", Family.LAYOUT),
        Map.entry("fov", Family.LAYOUT), Map.entry("hp", Family.PHYSICS),
        Map.entry("movementspeed", Family.PHYSICS), Map.entry("stepheight", Family.PHYSICS),
        Map.entry("mode", Family.APPEARANCE), Map.entry("quality", Family.SAMPLING),
        Map.entry("seed", Family.SAMPLING), Map.entry("amplitude", Family.PHYSICS),
        Map.entry("flowspeed", Family.PHYSICS), Map.entry("turbulence", Family.PHYSICS),
        Map.entry("damping", Family.PHYSICS), Map.entry("tension", Family.PHYSICS),
        Map.entry("sensitivity", Family.PHYSICS), Map.entry("interactions", Family.PHYSICS));

    private KeyframeTrackCatalog()
    {}

    public static String leaf(String id)
    {
        return id.substring(id.lastIndexOf('/') + 1);
    }

    public static Family family(String id, boolean bone)
    {
        String key = leaf(id).replace("_", "").toLowerCase(Locale.ROOT);

        if (bone || key.startsWith("pose") || key.equals("shapekeys") || key.equals("bones") || key.equals("bonetracks"))
        {
            return Family.POSE;
        }
        if (id.startsWith("pov/"))
        {
            Family pov = povFamily(id, key);
            if (pov != null)
            {
                return pov;
            }
        }
        Family exact = EXACT.get(key);

        if (exact != null)
        {
            return exact;
        }

        if (key.startsWith("action") && !key.equals("actions") || key.startsWith("player") || key.equals("sneaking") || key.equals("sprinting") || key.equals("grounded") || key.equals("fall") || key.equals("damage"))
        {
            return Family.ACTIONS;
        }
        if (key.startsWith("item") && !key.equals("itemstack"))
        {
            return Family.EQUIPMENT;
        }
        if (key.startsWith("stick") || key.startsWith("trigger") || key.startsWith("extra") || key.equals("keybind"))
        {
            return Family.CONTROLS;
        }
        if (key.startsWith("transform") || key.equals("modeltransform"))
        {
            return Family.TRANSFORMS;
        }
        if (key.startsWith("hitbox") || key.equals("solidhitbox"))
        {
            return Family.PHYSICS;
        }
        if (key.startsWith("light") || key.equals("emitlight") || key.startsWith("shadow") || key.equals("shading"))
        {
            return Family.LIGHTING;
        }
        if (key.startsWith("color") || key.startsWith("outline") || key.equals("opacity") || key.equals("background") || key.equals("tintblockentities"))
        {
            return Family.APPEARANCE;
        }
        if (key.startsWith("user") || key.startsWith("scattering"))
        {
            return Family.PARTICLES;
        }
        if (key.startsWith("rotation"))
        {
            return Family.ROTATION;
        }
        if (key.startsWith("offset"))
        {
            return Family.POSITION;
        }
        if (key.startsWith("anchor") || key.startsWith("window"))
        {
            return Family.LAYOUT;
        }
        if (key.startsWith("text") || key.equals("name") || key.equals("trackname"))
        {
            return Family.TEXT;
        }

        return id.startsWith("pov/") ? Family.APPEARANCE : Family.CUSTOM;
    }

    /** POV paths keep their full replay identity; classify their native inputs and nested HUD values. */
    private static Family povFamily(String id, String key)
    {
        if (id.contains("/pose_tracks/")) return Family.POSE;
        if (id.contains("/inventory/")) return Family.EQUIPMENT;
        if (id.contains("/surface/") || id.contains("/inventory_surface/")
            || id.contains("/crosshair_surface/") || id.contains("/cursor_surface/")
            || id.contains("/boss_surface/") || id.contains("/effect_surface/")) return Family.LAYOUT;

        Family direct = switch (key)
        {
            case "rightpose", "leftpose", "itempose" -> Family.POSE;
            case "cameraoffset" -> Family.TRANSFORMS;
            case "rightswingprogress", "leftswingprogress", "mainequip", "offequip",
                 "usetime", "bobphase", "bobstrength", "heartflash", "absorptionflash" -> Family.ANIMATION;
            case "renderyaw", "renderpitch", "damageyaw" -> Family.ROTATION;
            case "hurttime", "maxhurttime", "deathtime", "duration" -> Family.PLAYBACK;
            case "mainitem", "offitem", "activeitem", "cursoritem", "offhand", "selectedslot" -> Family.EQUIPMENT;
            case "activehand", "leftmainarm", "rightoffhand" -> Family.CONTROLS;
            case "worldinteraction", "replayinteraction" -> Family.PHYSICS;
            case "layout", "slotslayout", "heartslayout", "foodlayout", "experiencelayout", "cursorlayout",
                 "cursorcrop", "cursorscale" -> Family.LAYOUT;
            case "cursorx", "cursory" -> Family.POSITION;
            case "cursortexture", "crosshair", "ambient", "icon", "palette", "style", "tint" -> Family.APPEARANCE;
            case "showuseparticles" -> Family.PARTICLES;
            case "amplifier", "progress" -> Family.ACTIONS;
            default -> null;
        };
        if (direct != null) return direct;
        if (key.endsWith("visible") || key.startsWith("show")) return Family.APPEARANCE;
        if (key.startsWith("slot")) return Family.EQUIPMENT;
        if (id.contains("/hud/content/")) return Family.PHYSICS;
        return null;
    }

    public static int color(String id)
    {
        TrackPresentation custom = BBSModClient.getTrackPresentations().get(id);

        if (custom != null)
        {
            return custom.color();
        }

        String key = leaf(id);
        Family family = family(id, false);
        String axis = key.replace("_", "").toLowerCase(Locale.ROOT);

        int semantic = switch (axis)
        {
            case "visible" -> 0xffffff;
            case "texture", "texturetrack" -> 0x55dce5;
            case "model", "mobid", "structure", "blockstate" -> 0x779bff;
            case "color" -> 0xff91c5;
            case "outlinecolor" -> 0xff8866;
            case "coloreffects" -> 0xb48cff;
            case "outline" -> 0xffab55;
            case "outlinethickness" -> 0xffda70;
            case "outlinerainbow" -> 0xf47bea;
            case "outlinerainbowscale" -> 0xb591ed;
            case "outlinerainbowspeed" -> 0x7bb9e9;
            case "opacity" -> 0xd3e6ed;
            case "transform", "modeltransform" -> 0x55cc77;
            case "pose" -> 0xf07575;
            case "poseoverlay" -> 0xffb45c;
            case "shapekeys" -> 0xef8dd6;
            case "yaw" -> 0xffdf55;
            case "pitch" -> 0x55dddd;
            case "headyaw" -> 0x6688ff;
            case "bodyyaw" -> 0xe778dc;
            case "lighting", "emitlight", "lightintensity" -> 0xffe185;
            default -> -1;
        };

        if (semantic != -1)
        {
            return semantic;
        }

        if (axis.startsWith("transformoverlay"))
        {
            return shade(0xbce65b, key);
        }

        if (axis.startsWith("poseoverlay"))
        {
            return shade(0xffb45c, key);
        }

        if (family == Family.POSITION || family == Family.VELOCITY || family == Family.CONTROLS || family == Family.LAYOUT)
        {
            if (axis.endsWith("x"))
            {
                return 0xff5555;
            }
            if (axis.endsWith("y"))
            {
                return 0x55dd77;
            }
            if (axis.endsWith("z"))
            {
                return 0x6688ff;
            }
        }

        return shade(family.color, key);
    }

    public static int shade(int color, String key)
    {
        int offset = Math.floorMod(key.hashCode(), 45) - 22;
        int red = Math.max(55, Math.min(255, ((color >> 16) & 255) + offset));
        int green = Math.max(55, Math.min(255, ((color >> 8) & 255) + offset));
        int blue = Math.max(55, Math.min(255, (color & 255) + offset));

        return (red << 16) | (green << 8) | blue;
    }
}
