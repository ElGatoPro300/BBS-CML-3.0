import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.modifiers.OutlineMigration;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.outline.OutlineModifier;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;

/** Checks the migration of the old outline properties and tracks into the Outline modifier, with the old data as fixtures. */
public class OutlineMigrationCheck
{
    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static boolean near(float a, float b)
    {
        return Math.abs(a - b) < 0.0001F;
    }

    public static void main(String[] args)
    {
        /* An old form: the static values */
        MapType legacy = new MapType();
        ValueColor color = new ValueColor("outline_color", Color.white());

        color.set(new Color(1F, 0.5F, 0F, 0.8F));
        legacy.put("outline_color", color.toData());
        legacy.putBool("outline", true);
        legacy.putFloat("outline_thickness", 6F);
        legacy.putBool("outline_rainbow", true);
        legacy.putFloat("outline_rainbow_speed", 3F);
        legacy.putFloat("outline_rainbow_scale", 2F);

        OutlineModifier modifier = OutlineMigration.fromLegacy(legacy, true);

        check(OutlineMigration.LEGACY_ID.equals(modifier.instanceId.get()) && modifier.enabled.get(), "the modifier has the fixed id of the migration and is enabled");
        check(near(modifier.thickness.get(), 6F) && modifier.rainbow.get() && near(modifier.rainbowSpeed.get(), 3F) && near(modifier.rainbowScale.get(), 2F), "the numbers of the old properties are kept");
        check(Math.abs(modifier.colorR.get() - 1F) < 0.01F && Math.abs(modifier.colorG.get() - 0.5F) < 0.01F && modifier.colorB.get() < 0.01F && Math.abs(modifier.colorA.get() - 0.8F) < 0.01F, "the color of the old property is kept (to the 8 bits of a packed color)");

        /* An old form with only some keys, and the off toggle */
        MapType few = new MapType();

        few.putFloat("outline_thickness", 4F);

        OutlineModifier partial = OutlineMigration.fromLegacy(few, false);

        check(!partial.enabled.get() && near(partial.thickness.get(), 4F) && near(partial.rainbowSpeed.get(), 1F) && near(partial.colorA.get(), 1F), "what was not saved takes the old default, and the toggle can be off");

        /* The paths of the old tracks */
        check(OutlineMigration.prefixOf("outline_color").isEmpty() && OutlineMigration.prefixOf("2/0/outline").equals("2/0/") && OutlineMigration.leafOf("2/0/outline").equals("outline"), "a track path splits into the body part chain and the property");
        check(OutlineMigration.indicesOf("2/0/").equals(List.of(2, 0)) && OutlineMigration.indicesOf("").isEmpty() && OutlineMigration.indicesOf("a/1/") == null, "the chain is a list of indices, or nothing when it is not numeric");
        check(OutlineMigration.isLegacyKey("outline_rainbow_speed") && !OutlineMigration.isLegacyKey("outline_x") && !OutlineMigration.isLegacyKey("lighting"), "only the six old properties are legacy");

        /* The old tracks */
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        String id = modifier.instanceId.get();

        KeyframeChannel<Float> thickness = new KeyframeChannel<>("outline_thickness", KeyframeFactories.FLOAT);

        thickness.insert(0F, 1F);
        thickness.insert(10F, 5F);
        OutlineMigration.copyTrack(thickness, "outline_thickness", modifier, maps);

        KeyframeChannel<?> moved = maps.get(ModifierKeyframePaths.path(id, maps.getActiveBank(id), "thickness"));

        check(moved != null && moved.getKeyframes().size() == 2 && near((Float) moved.getKeyframes().get(1).getValue(), 5F) && near(moved.getKeyframes().get(1).getTick(), 10F), "a float track keeps its ticks and values on the keyed parameter");

        KeyframeChannel<Boolean> toggle = new KeyframeChannel<>("outline", KeyframeFactories.BOOLEAN);

        toggle.insert(0F, false);
        toggle.insert(20F, true);
        OutlineMigration.copyTrack(toggle, "outline", modifier, maps);

        KeyframeChannel<?> enabled = maps.get(ModifierKeyframePaths.path(id, maps.getActiveBank(id), "enabled"));

        check(enabled != null && enabled.getKeyframes().size() == 2 && Boolean.TRUE.equals(enabled.getKeyframes().get(1).getValue()), "the old toggle track becomes the keyed enabled");

        KeyframeChannel<Color> colors = new KeyframeChannel<>("outline_color", KeyframeFactories.COLOR);

        colors.insert(0F, new Color(1F, 0F, 0F, 1F));
        colors.insert(5F, new Color(0F, 0.25F, 1F, 0.5F));
        OutlineMigration.copyTrack(colors, "outline_color", modifier, maps);

        KeyframeChannel<?> red = maps.get(ModifierKeyframePaths.path(id, maps.getActiveBank(id), "color_r"));
        KeyframeChannel<?> green = maps.get(ModifierKeyframePaths.path(id, maps.getActiveBank(id), "color_g"));
        KeyframeChannel<?> alpha = maps.get(ModifierKeyframePaths.path(id, maps.getActiveBank(id), "color_a"));

        check(red != null && green != null && alpha != null && red.getKeyframes().size() == 2 && near((Float) green.getKeyframes().get(1).getValue(), 0.25F) && near((Float) alpha.getKeyframes().get(1).getValue(), 0.5F) && near((Float) red.getKeyframes().get(0).getValue(), 1F), "a color track becomes four keyed channels");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("OutlineMigrationCheck OK");
    }
}
