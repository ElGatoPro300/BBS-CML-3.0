package mchorse.bbs_mod.ui.utils;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.replays.TrackPresentation;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackId;

import java.util.Locale;
import java.util.Map;

/** Engine-independent semantic families and stable track colors. */
public final class KeyframeTrackCatalog
{
    public enum Family
    {
        POSITION(0xe77d73), ROTATION(0xe4c65b), VELOCITY(0x63b4e7), EQUIPMENT(0xe8a563),
        CONTROLS(0xc8a1e5), TRANSFORMS(0x64c78b), POSE(0xd786b9), APPEARANCE(0x7ccac7),
        OUTLINE(0xffab55), LIGHTING(0xe0d48b), SHADOW(0x9d9fc4), ANIMATION(0xb190e5), PARTICLES(0xeab879),
        TEXT(0x93cda6), AUDIO(0xb5ce77), PLAYBACK(0x89a7dd), LAYOUT(0x75bfb0),
        SAMPLING(0x95b9cc), PHYSICS(0xd49d82), ACTIONS(0xb58be5), NBT(0x7fc4a0), CUSTOM(0xa9b5cf);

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
        Map.entry("videotrack", Family.APPEARANCE),
        Map.entry("model", Family.APPEARANCE), Map.entry("slim", Family.APPEARANCE),
        Map.entry("blockstate", Family.APPEARANCE), Map.entry("biome", Family.APPEARANCE),
        Map.entry("structure", Family.APPEARANCE), Map.entry("mobid", Family.APPEARANCE),
        Map.entry("mobnbt", Family.APPEARANCE), Map.entry("mobdyecolor", Family.APPEARANCE),
        Map.entry("renderfluid", Family.APPEARANCE), Map.entry("destroystage", Family.APPEARANCE),
        Map.entry("paletteindex", Family.APPEARANCE), Map.entry("cameracontent", Family.APPEARANCE),
        Map.entry("custommodeldata", Family.APPEARANCE), Map.entry("glint", Family.APPEARANCE),
        Map.entry("startcolor", Family.APPEARANCE), Map.entry("endcolor", Family.APPEARANCE),
        Map.entry("cursorvisible", Family.APPEARANCE), Map.entry("shade", Family.APPEARANCE),
        Map.entry("tint", Family.APPEARANCE), Map.entry("intensity", Family.APPEARANCE),
        Map.entry("block", Family.APPEARANCE), Map.entry("progressvisible", Family.APPEARANCE),
        Map.entry("headingcolor", Family.APPEARANCE),
        Map.entry("billboard", Family.TRANSFORMS), Map.entry("scale", Family.TRANSFORMS),
        Map.entry("anchor", Family.TRANSFORMS), Map.entry("pathprogress", Family.TRANSFORMS),
        Map.entry("points", Family.TRANSFORMS), Map.entry("closed", Family.TRANSFORMS),
        Map.entry("smooth", Family.TRANSFORMS), Map.entry("target", Family.TRANSFORMS),
        Map.entry("attachment", Family.TRANSFORMS),
        Map.entry("wind", Family.ANIMATION), Map.entry("actions", Family.ANIMATION),
        Map.entry("ageoffset", Family.ANIMATION), Map.entry("animationspeed", Family.ANIMATION),
        Map.entry("openprogress", Family.ANIMATION), Map.entry("using", Family.ANIMATION),
        Map.entry("useprogress", Family.ANIMATION), Map.entry("phase", Family.ANIMATION),
        Map.entry("progress", Family.ANIMATION),
        Map.entry("effect", Family.PARTICLES), Map.entry("settings", Family.PARTICLES),
        Map.entry("count", Family.PARTICLES), Map.entry("frequency", Family.PARTICLES),
        Map.entry("max", Family.PARTICLES), Map.entry("length", Family.PARTICLES),
        Map.entry("local", Family.PARTICLES), Map.entry("shaperadius", Family.PARTICLES),
        Map.entry("spread", Family.PARTICLES), Map.entry("lifetime", Family.PARTICLES),
        Map.entry("paused", Family.PLAYBACK), Map.entry("loop", Family.PLAYBACK),
        Map.entry("offset", Family.PLAYBACK), Map.entry("global", Family.PLAYBACK),
        Map.entry("playing", Family.PLAYBACK), Map.entry("playbackspeed", Family.PLAYBACK),
        Map.entry("videooffset", Family.PLAYBACK),
        Map.entry("volume", Family.AUDIO), Map.entry("linear", Family.SAMPLING),
        Map.entry("mipmap", Family.SAMPLING), Map.entry("crop", Family.LAYOUT),
        Map.entry("resizecrop", Family.LAYOUT), Map.entry("width", Family.LAYOUT),
        Map.entry("depth", Family.LAYOUT), Map.entry("radius", Family.LAYOUT),
        Map.entry("height", Family.LAYOUT), Map.entry("uniformsize", Family.LAYOUT),
        Map.entry("fov", Family.LAYOUT), Map.entry("kffov", Family.LAYOUT),
        Map.entry("curve", Family.LAYOUT), Map.entry("resolution", Family.LAYOUT),
        Map.entry("viewextent", Family.LAYOUT), Map.entry("startwidth", Family.LAYOUT),
        Map.entry("endwidth", Family.LAYOUT), Map.entry("size", Family.LAYOUT),
        Map.entry("bbs:hud", Family.LAYOUT),
        Map.entry("hp", Family.PHYSICS), Map.entry("physics", Family.PHYSICS),
        Map.entry("movementspeed", Family.PHYSICS), Map.entry("stepheight", Family.PHYSICS),
        Map.entry("mode", Family.APPEARANCE), Map.entry("quality", Family.SAMPLING),
        Map.entry("seed", Family.SAMPLING), Map.entry("amplitude", Family.PHYSICS),
        Map.entry("flowspeed", Family.PHYSICS), Map.entry("turbulence", Family.PHYSICS),
        Map.entry("damping", Family.PHYSICS), Map.entry("tension", Family.PHYSICS),
        Map.entry("sensitivity", Family.PHYSICS), Map.entry("interactions", Family.PHYSICS),
        Map.entry("ik", Family.POSE), Map.entry("ikreach", Family.POSE),
        Map.entry("constraints", Family.POSE),
        Map.entry("enabled", Family.LIGHTING), Map.entry("level", Family.LIGHTING),
        Map.entry("font", Family.TEXT), Map.entry("nametag", Family.TEXT),
        Map.entry("history", Family.TEXT), Map.entry("input", Family.TEXT),
        Map.entry("formattedinput", Family.TEXT), Map.entry("suggestions", Family.TEXT),
        Map.entry("heading", Family.TEXT), Map.entry("message", Family.TEXT),
        Map.entry("score", Family.TEXT),
        Map.entry("focused", Family.CONTROLS), Map.entry("cursor", Family.CONTROLS),
        Map.entry("selection", Family.CONTROLS), Map.entry("scroll", Family.CONTROLS),
        Map.entry("carried", Family.EQUIPMENT), Map.entry("mainhand", Family.EQUIPMENT),
        Map.entry("offhand", Family.EQUIPMENT),
        Map.entry("cursorx", Family.POSITION), Map.entry("cursory", Family.POSITION),
        Map.entry("bbs:ridden", Family.ACTIONS), Map.entry("bbs:mount", Family.ACTIONS),
        Map.entry("bbs:invulnerable", Family.ACTIONS));

    private KeyframeTrackCatalog()
    {}

    public static String leaf(String id)
    {
        return id.substring(id.lastIndexOf('/') + 1);
    }

    public static Family family(String id, boolean bone)
    {
        /* The tracks of the NBT keys and of the data tracker of a mob are not properties of a form: the name of the key says nothing of the group */
        if (NbtTrackId.isAnyTrack(id))
        {
            return Family.NBT;
        }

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
        Family povVisual = povVisualClipFamily(id, key);

        if (povVisual != null)
        {
            return povVisual;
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
        if ((key.startsWith("item") && !key.equals("itemstack")) || key.startsWith("armor"))
        {
            return Family.EQUIPMENT;
        }
        if (key.startsWith("stick") || key.startsWith("trigger") || key.startsWith("extra") || key.equals("keybind"))
        {
            return Family.CONTROLS;
        }
        if (key.startsWith("transform") || key.equals("modeltransform") || key.startsWith("link"))
        {
            return Family.TRANSFORMS;
        }
        if (key.startsWith("vel"))
        {
            return Family.VELOCITY;
        }
        if (key.startsWith("hitbox") || key.equals("solidhitbox"))
        {
            return Family.PHYSICS;
        }
        if (key.startsWith("shadow"))
        {
            return Family.SHADOW;
        }
        if (key.startsWith("light") || key.equals("emitlight") || key.equals("shading") || key.startsWith("pbr"))
        {
            return Family.LIGHTING;
        }
        if (key.startsWith("outline"))
        {
            return Family.OUTLINE;
        }
        if (key.startsWith("color") || key.equals("opacity") || key.equals("background") || key.equals("tintblockentities"))
        {
            return Family.APPEARANCE;
        }
        if (key.startsWith("mob"))
        {
            return Family.ANIMATION;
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
        if (key.startsWith("anchor") || key.startsWith("window") || key.startsWith("repeat") || key.startsWith("reveal") || key.startsWith("clip"))
        {
            return Family.LAYOUT;
        }
        if (key.startsWith("text") || key.equals("name") || key.equals("trackname"))
        {
            return Family.TEXT;
        }

        return id.startsWith("pov/") ? Family.APPEARANCE : Family.CUSTOM;
    }

    /** Path-scoped tracks of standalone POV visual clips (books, inventory slots, menu buttons, container properties). */
    private static Family povVisualClipFamily(String id, String key)
    {
        if (id.startsWith("slots/"))
        {
            return Family.EQUIPMENT;
        }
        if (id.startsWith("properties/"))
        {
            return Family.CONTROLS;
        }
        if (id.startsWith("buttons/") && key.equals("active"))
        {
            return Family.CONTROLS;
        }
        if (id.startsWith("book/"))
        {
            if (id.startsWith("book/pages/") || key.equals("title") || key.equals("signedby"))
            {
                return Family.TEXT;
            }

            return Family.CONTROLS;
        }

        return null;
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

    /**
     * Derives a distinct, harmonious tonal variation of a category color for nested subcategories.
     */
    public static int subcategoryTone(int baseColor, int index)
    {
        float r = ((baseColor >> 16) & 255) / 255F;
        float g = ((baseColor >> 8) & 255) / 255F;
        float b = (baseColor & 255) / 255F;

        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;
        float h = 0F;

        if (delta > 1E-5F)
        {
            if (max == r)
            {
                h = ((g - b) / delta) % 6F;
            }
            else if (max == g)
            {
                h = ((b - r) / delta) + 2F;
            }
            else
            {
                h = ((r - g) / delta) + 4F;
            }

            h /= 6F;

            if (h < 0F)
            {
                h += 1F;
            }
        }

        float s = max > 1E-5F ? delta / max : 0F;
        float v = max;

        float[] hueShifts = new float[] {0F, -0.045F, 0.045F, 0.085F, -0.08F};
        float[] satScales = new float[] {1F, 0.82F, 0.94F, 0.72F, 1.05F};
        float[] valScales = new float[] {1F, 1.06F, 0.96F, 1.12F, 0.88F};

        int slot = Math.floorMod(index, hueShifts.length);
        float nh = (h + hueShifts[slot] + 1F) % 1F;
        float ns = Math.max(0.18F, Math.min(1F, s * satScales[slot]));
        float nv = Math.max(0.35F, Math.min(1F, v * valScales[slot]));

        float c = nv * ns;
        float x = c * (1F - Math.abs((nh * 6F) % 2F - 1F));
        float m = nv - c;
        float rr;
        float gg;
        float bb;

        if (nh < 1F / 6F)
        {
            rr = c;
            gg = x;
            bb = 0F;
        }
        else if (nh < 2F / 6F)
        {
            rr = x;
            gg = c;
            bb = 0F;
        }
        else if (nh < 3F / 6F)
        {
            rr = 0F;
            gg = c;
            bb = x;
        }
        else if (nh < 4F / 6F)
        {
            rr = 0F;
            gg = x;
            bb = c;
        }
        else if (nh < 5F / 6F)
        {
            rr = x;
            gg = 0F;
            bb = c;
        }
        else
        {
            rr = c;
            gg = 0F;
            bb = x;
        }

        int ri = Math.max(0, Math.min(255, Math.round((rr + m) * 255F)));
        int gi = Math.max(0, Math.min(255, Math.round((gg + m) * 255F)));
        int bi = Math.max(0, Math.min(255, Math.round((bb + m) * 255F)));

        return (ri << 16) | (gi << 8) | bi;
    }
}
