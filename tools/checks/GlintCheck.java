import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.modifiers.effects.GlintTarget;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.glint.GlintBlend;
import mchorse.bbs_mod.modifiers.glint.GlintClock;
import mchorse.bbs_mod.modifiers.glint.GlintColor;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintMapping;
import mchorse.bbs_mod.modifiers.glint.GlintModifier;
import mchorse.bbs_mod.modifiers.glint.GlintModifierType;
import mchorse.bbs_mod.modifiers.glint.GlintStyle;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierLinks;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.OverrideOp;
import mchorse.bbs_mod.resources.Link;

import java.util.List;
import java.util.Set;

/** Checks the data of the Glint modifier: styles, the clock, the table that stacks several modifiers, and the modifier itself. */
public class GlintCheck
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

    private static GlintStyle style(float intensity, int color)
    {
        return GlintStyle.of(intensity, 1F, 1F, 10F, 0F, color, 0F, false, 1F, false, 0F, 1F, GlintBlend.VANILLA, GlintMapping.FORM, null);
    }

    private static boolean everythingStyles()
    {
        GlintTable mixed = new GlintTable();
        GlintStyle one = style(1F, 0xFFFF0000);
        GlintStyle two = style(2F, 0xFF00FF00);

        mixed.contribute(one, List.of(), true, true);
        mixed.contribute(two, List.of(), true, false);
        mixed.contribute(one, List.of("limb/head"), false, false);

        return mixed.equipmentStyles().equals(List.of(two));
    }

    public static void main(String[] args)
    {
        /* Styles */
        GlintStyle clamped = GlintStyle.of(99F, -99F, 1000F, 999F, 1E9F, 0xFFFFFFFF, 0F, false, 1F, false, 0F, 5F, null, null, null);

        check(clamped.intensity() == 99F && clamped.speed() == -99F && clamped.scale() == 1000F && clamped.angle() == 999F && clamped.phase() == GlintStyle.MAX_PHASE && clamped.darkness() == 1F, "intensity, speed, scale and angle have no limit, the phase and the darkness do");
        check(GlintStyle.of(-3F, 1F, 0F, 10F, 0F, 0xFFFFFFFF, 0F, false, 1F, false, 0F, 1F, GlintBlend.VANILLA, GlintMapping.FORM, null).intensity() == 0F && GlintStyle.of(1F, 1F, 0F, 10F, 0F, 0xFFFFFFFF, 0F, false, 1F, false, 0F, 1F, GlintBlend.VANILLA, GlintMapping.FORM, null).scale() == GlintStyle.MIN_SCALE, "the glint is never negative and the scale is never zero");
        check(clamped.blend() == GlintBlend.VANILLA, "no blend falls back to the vanilla one");
        check(GlintStyle.of(Float.NaN, Float.POSITIVE_INFINITY, Float.NaN, Float.NaN, Float.NaN, 0xFFFFFFFF, 0F, false, Float.NaN, false, Float.NaN, Float.NaN, GlintBlend.VANILLA, GlintMapping.FORM, null).equals(GlintStyle.DEFAULT), "a non-finite number falls back to its default");
        GlintStyle lagging = GlintStyle.DEFAULT.delayed(0.5F);
        GlintStyle fixed = GlintStyle.of(1F, 1F, 1F, 10F, 0F, 0xFFFFFFFF, 0F, false, 1F, true, 3F, 1F, GlintBlend.VANILLA, GlintMapping.FORM, null);

        check(lagging.phase() == -0.5F && GlintClock.timeMs(lagging, 10000L) == 9500L && fixed.delayed(0.5F) == fixed && GlintStyle.DEFAULT.delayed(0F) == GlintStyle.DEFAULT, "a Trail copy puts the wall clock of the glint back, a deterministic glint is left as it is");
        check(GlintStyle.DEFAULT.isVisible() && !style(0F, 0xFFFFFFFF).isVisible() && !style(1F, 0x00FFFFFF).isVisible(), "no strength or a transparent color draws nothing");
        check(GlintStyle.DEFAULT.intensity() == 1F && GlintStyle.DEFAULT.speed() == 1F && GlintStyle.DEFAULT.scale() == 1F && GlintStyle.DEFAULT.angle() == 10F && GlintStyle.DEFAULT.phase() == 0F && GlintStyle.DEFAULT.color() == 0xFFFFFFFF && !GlintStyle.DEFAULT.deterministic() && GlintStyle.DEFAULT.darkness() == 1F && GlintStyle.DEFAULT.blend() == GlintBlend.VANILLA && GlintStyle.DEFAULT.texture() == null, "the default style is the glint of an enchanted item");
        check(GlintStyle.DEFAULT.faded(1F) == GlintStyle.DEFAULT && GlintStyle.DEFAULT.faded(0.25F).intensity() == 0.5F && !GlintStyle.DEFAULT.faded(0.01F).isVisible() && GlintStyle.DEFAULT.faded(0.25F).speed() == 1F, "a fading form scales the intensity like soft armor does, and a nearly hidden one has no glint");

        /* The tint: the hue turns the color, the rainbow replaces it, and a hue is circular */
        GlintStyle red = GlintStyle.of(1F, 1F, 1F, 10F, 0F, 0xFFFF0000, 120F, false, 0.25F, false, 0F, 1F, GlintBlend.VANILLA, GlintMapping.FORM, null);
        GlintStyle plainRed = GlintStyle.of(1F, 1F, 1F, 10F, 0F, 0x80FF0000, 0F, false, 0.25F, false, 0F, 1F, GlintBlend.VANILLA, GlintMapping.FORM, null);
        GlintStyle grey = GlintStyle.of(1F, 1F, 1F, 10F, 0F, 0xFF808080, 90F, false, 0.25F, false, 0F, 1F, GlintBlend.VANILLA, GlintMapping.FORM, null);
        GlintStyle rainbow = GlintStyle.of(1F, 1F, 1F, 10F, 0F, 0x80FFFFFF, 0F, true, 0.25F, false, 0F, 1F, GlintBlend.VANILLA, GlintMapping.FORM, null);

        check(GlintColor.tint(red, 0D) == 0xFF00FF00 && GlintColor.tint(plainRed, 0D) == 0x80FF0000, "a hue of 120 degrees turns red into green and a hue of 0 changes nothing");
        check(GlintColor.tint(grey, 0D) == 0xFF808080 && GlintColor.tint(GlintStyle.DEFAULT, 5D) == 0xFFFFFFFF, "a grey or a white has no hue to turn");
        check(GlintColor.tint(red, 0D) == GlintColor.tint(GlintStyle.of(1F, 1F, 1F, 10F, 0F, 0xFFFF0000, 480F, false, 0.25F, false, 0F, 1F, GlintBlend.VANILLA, GlintMapping.FORM, null), 0D), "a hue is circular: 480 degrees is 120");
        check(GlintColor.tint(rainbow, 0D) == 0x80FF0000 && GlintColor.tint(rainbow, 4D / 3D) == 0x8000FF00 && GlintColor.tint(rainbow, 8D / 3D) == 0x800000FF && GlintColor.tint(rainbow, 4D) == 0x80FF0000, "the rainbow goes through the spectrum at its speed, keeps the alpha of the color and ignores its channels");

        /* The key that takes an image off */
        check(ModifierLinks.normalize(ModifierLinks.NONE) == null && Link.bbs("glint_test").equals(ModifierLinks.normalize(Link.bbs("glint_test"))) && ModifierLinks.normalize(null) == null, "the key with no image resolves to the default image and any other image stays");

        /* The enum and the families */
        check(GlintBlend.fromId("screen") == GlintBlend.SCREEN && GlintBlend.fromId("additive") == GlintBlend.ADDITIVE && GlintBlend.fromId("nonsense") == GlintBlend.VANILLA && GlintBlend.fromId(null) == GlintBlend.VANILLA, "blends are read by id and an unknown one is the vanilla blend");
        check(GlintBlend.fromId("alpha") == GlintBlend.ALPHA && GlintBlend.fromId("multiply") == GlintBlend.MULTIPLY && GlintBlend.fromId("subtract") == GlintBlend.SUBTRACT && GlintBlend.fromId("maximum") == GlintBlend.MAXIMUM && GlintBlend.fromId("minimum") == GlintBlend.MINIMUM && GlintBlend.values()[0] == GlintBlend.VANILLA && GlintBlend.values()[2] == GlintBlend.SCREEN, "the new blends are read by id and the first three keep their place (the panel uses the order)");
        check(GlintMapping.fromId("uv") == GlintMapping.UV && GlintMapping.fromId("form") == GlintMapping.FORM && GlintMapping.fromId(null) == GlintMapping.FORM && GlintStyle.DEFAULT.mapping() == GlintMapping.FORM && new GlintModifier().style(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F).mapping() == GlintMapping.FORM, "the glint reads the space of the whole form unless the modifier says the UV");
        check(GlintFamily.ITEM.scale(1F) == 8F && GlintFamily.ENTITY.scale(1F) == 0.16F && GlintFamily.ENTITY.scale(2F) == 0.32F, "the family gives the base scale of vanilla and the parameter multiplies it");

        /* The clock: the arithmetic of RenderPhase#setupGlintTexturing */
        long wall = 123456789L;
        double option = 0.5D;
        long vanilla = (long) (wall * option * 8.0D);

        check(GlintClock.cycle(wall, GlintClock.speedFactor(true, option, 1F)) == vanilla, "the default cycle is the one vanilla computes");
        check(GlintClock.offsetU(vanilla) == (float) (vanilla % 110000L) / 110000.0F && GlintClock.offsetV(vanilla) == (float) (vanilla % 30000L) / 30000.0F, "the offsets are the ones of vanilla");
        check(GlintClock.rotation(10F) == 0.17453292F, "10 degrees is exactly the rotation of vanilla");
        check(GlintClock.speedFactor(true, 0.8D, 2F) == 1.6D && GlintClock.speedFactor(false, 0.8D, 2F) == 1D && GlintClock.speedFactor(false, 0.8D, 1F) == 0.5D, "the speed follows the option of the player, or the vanilla default when not following");
        check(GlintClock.strength(true, 0.4D, 1F) == 0.4F && GlintClock.strength(false, 0.4D, 1F) == 0.75F && GlintClock.strength(true, 0.5D, 2F) == 1F, "the strength follows the option of the player, or the vanilla default when not following");

        GlintStyle wallStyle = GlintStyle.of(1F, 1F, 1F, 10F, 2F, 0xFFFFFFFF, 0F, false, 1F, false, 40F, 1F, GlintBlend.VANILLA, GlintMapping.FORM, null);
        GlintStyle tickStyle = GlintStyle.of(1F, 1F, 1F, 10F, 2F, 0xFFFFFFFF, 0F, false, 1F, true, 40F, 1F, GlintBlend.VANILLA, GlintMapping.FORM, null);

        check(GlintClock.timeMs(wallStyle, 1000L) == 3000L && GlintClock.timeMs(tickStyle, 1000L) == 2000L + 2000L, "the wall clock or the tick of the modifier (50 ms a tick) plus the phase in seconds");
        check(GlintClock.timeMs(tickStyle, 1000L) == GlintClock.timeMs(tickStyle, 999999L), "a deterministic glint does not depend on the wall clock");

        /* Table: the glints stack, there is no limit, the order is the stack order */
        GlintStyle a = style(1F, 0xFFFF0000);
        GlintStyle b = style(2F, 0xFF00FF00);
        GlintStyle c = style(3F, 0xFF0000FF);
        GlintTable table = new GlintTable();

        check(table.isEmpty() && !table.coversForm() && table.stylesOf("limb/head", true).isEmpty(), "an empty table draws nothing");

        table.contribute(a, List.of(), true, true);
        table.contribute(b, List.of("limb/head", "limb/arm"), false, false);
        table.contribute(c, List.of("limb/head"), false, false);

        check(table.layers().size() == 3 && table.coversForm() && table.limbs().equals(Set.of("limb/head", "limb/arm")), "every contribution is a layer, the form and the limbs");
        check(table.stylesOf("limb/head", true).equals(List.of(a, b, c)), "a limb gets the glints of every layer that reaches it, in stack order");
        check(table.stylesOf("limb/arm", true).equals(List.of(a, b)) && table.stylesOf("limb/leg", true).equals(List.of(a)), "a limb the later layers do not name only gets the ones that do");
        check(table.formStyles().equals(List.of(a)), "the styles of the whole form are listed apart");

        check(table.stylesOf("limb/holder", false).equals(List.of()), "a limb without geometry gets no whole-form glint while geometry only is on");

        GlintTable all = new GlintTable();

        all.contribute(a, List.of(), true, false);
        all.contribute(b, List.of("limb/holder"), false, false);

        check(all.stylesOf("limb/holder", false).equals(List.of(a, b)), "with geometry only off the whole-form glint reaches the limbs without geometry, and a named limb always gets its own");

        check(all.equipmentStyles().equals(List.of(a)) && table.equipmentStyles().equals(List.of()) && everythingStyles(), "only the whole-form layers with geometry only off cover what the limbs without geometry carry");

        GlintTable many = new GlintTable();

        for (int i = 0; i < 200; i++)
        {
            many.contribute(a, List.of(), true, false);
        }

        check(many.layers().size() == 200 && many.stylesOf("limb/head", true).size() == 200, "there is no limit of stacked glints");

        GlintTable ignored = new GlintTable();

        ignored.contribute(style(0F, 0xFFFFFFFF), List.of(), true, false);
        ignored.contribute(null, List.of(), true, false);
        ignored.contribute(a, List.of(), false, false);

        check(ignored.isEmpty(), "a style that draws nothing, no style, or a limb scope with no limbs contribute nothing");

        table.clear();

        check(table.isEmpty(), "clear empties the table for the next frame");

        /* The modifier */
        GlintModifierType type = new GlintModifierType();
        GlintModifier modifier = (GlintModifier) type.create();

        check(type.getId().equals(modifier.getType()) && type.supportsScope(ModifierScope.FORM) && type.supportsScope(ModifierScope.LIMB) && !type.supportsScope(ModifierScope.REPLAY), "the type creates the modifier and supports form and limb scope");
        check(modifier.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 0F).equals(GlintStyle.DEFAULT), "a new modifier has the style of an enchanted item");
        check(modifier.geometryOnly.get() && !modifier.deterministic.get(), "geometry only is on and the clock is the wall clock by default");

        List<String> animatable = type.getAnimatableParams();

        check(animatable.containsAll(List.of("intensity", "speed", "scale", "angle", "phase", "color_r", "color_g", "color_b", "color_a", "deterministic", "darkness", "texture", "enabled")) && !animatable.contains("blend") && !animatable.contains("mapping") && !animatable.contains("geometry_only"), "the numbers, the clock switch and the image are keyed; the blend and geometry only are not");
        check(!type.getDopeTrackParams().contains("enabled") && type.getDopeTrackParams().contains("texture"), "enabled is the package row, the rest are child rows");

        boolean imageIsVariable = false;

        for (var variable : type.getExposedVariables())
        {
            imageIsVariable |= variable.id().equals("texture");
        }

        check(!imageIsVariable && type.getExposedVariables().size() == animatable.size() - 1, "every keyed parameter but the image is a declared variable");

        modifier.setColor(0x80FF0000);
        modifier.intensity.set(2F);
        modifier.speed.set(-1.5F);
        modifier.scale.set(3F);
        modifier.angle.set(45F);
        modifier.phase.set(4F);
        modifier.deterministic.set(true);
        modifier.darkness.set(0.25F);
        modifier.blend.set(GlintBlend.SCREEN.id);
        modifier.mapping.set(GlintMapping.UV.id);
        modifier.texture.set(Link.bbs("glint_test"));
        modifier.geometryOnly.set(false);

        BaseType data = modifier.toData();
        GlintModifier loaded = new GlintModifier();

        loaded.fromData(data);

        GlintStyle loadedStyle = loaded.style(ModifierKeyframeContext.FORM_DEFAULTS, null, 7F);

        check(loadedStyle.intensity() == 2F && loadedStyle.speed() == -1.5F && loadedStyle.scale() == 3F && loadedStyle.angle() == 45F && loadedStyle.phase() == 4F && loadedStyle.deterministic() && loadedStyle.tick() == 7F && loadedStyle.darkness() == 0.25F && loadedStyle.blend() == GlintBlend.SCREEN && loadedStyle.mapping() == GlintMapping.UV && Link.bbs("glint_test").equals(loadedStyle.texture()) && Math.abs((loadedStyle.color() >>> 24) - 128) <= 1 && ((loadedStyle.color() >> 16) & 255) == 255 && !loaded.geometryOnly.get(), "the parameters survive saving and loading");

        /* What a modifier contributes by scope, for the form being drawn and for the one it is nested in */
        ModifierEnv env = new ModifierEnv(0F, ModifierKeyframeContext.FORM_DEFAULTS, null, InstanceContext.ROOT);
        GlintModifier byForm = new GlintModifier();
        GlintTable owned = new GlintTable();
        GlintTable nested = new GlintTable();

        byForm.contributeGlint(new GlintTarget(null, owned, ""), env);
        byForm.contributeGlint(new GlintTarget(null, nested, "bp/3/"), env);

        check(owned.coversForm() && nested.coversForm(), "a form scope modifier covers its own form and, by default, what hangs from it");
        byForm.targetFilter.includeBodyParts.set(false);
        GlintTable excluded = new GlintTable();
        byForm.contributeGlint(new GlintTarget(null, excluded, "bp/3/"), env);
        check(excluded.isEmpty(), "without Include body parts, what hangs from the form follows the group of the owner");
        byForm.targetFilter.includeBodyParts.set(true);
        check(owned.layers().get(0).geometryOnly() && owned.stylesOf("limb/holder", false).isEmpty() && owned.stylesOf("limb/head", true).size() == 1, "a form scope modifier leaves out the limbs without geometry by default");

        byForm.geometryOnly.set(false);

        GlintTable everything = new GlintTable();

        byForm.contributeGlint(new GlintTarget(null, everything, ""), env);

        check(everything.stylesOf("limb/holder", false).size() == 1, "turning geometry only off propagates the glint to the limbs without geometry");

        GlintModifier byLimb = new GlintModifier();
        GlintTable limbs = new GlintTable();
        GlintTable inside = new GlintTable();

        byLimb.targetFilter.scope.set(ModifierScope.LIMB.id);
        byLimb.targetFilter.targets.set(new java.util.HashSet<>(List.of("limb/head", "bp/3/limb/arm", "bp/3/bp/5/limb/hand")));
        byLimb.contributeGlint(new GlintTarget(null, limbs, ""), env);
        byLimb.contributeGlint(new GlintTarget(null, inside, "bp/3/"), env);

        check(limbs.limbs().equals(Set.of("limb/head")) && !limbs.coversForm(), "a limb scope modifier reaches the limbs of the form it is asked for");
        check(inside.limbs().equals(Set.of("limb/arm")), "in a nested form only its own limbs count, relative to the form, not the ones of the forms below it");

        byLimb.targetFilter.targets.set(new java.util.HashSet<>(List.of("self")));

        GlintTable whole = new GlintTable();

        byLimb.contributeGlint(new GlintTarget(null, whole, ""), env);

        check(whole.coversForm(), "the base transform of a form (self) covers the whole form");

        byForm.muted.set(true);

        GlintTable muted = new GlintTable();

        byForm.contributeGlint(new GlintTarget(null, muted, ""), env);

        check(muted.isEmpty(), "a muted modifier contributes nothing");

        /* Two modifiers on one form stack, and a rule only touches the modifier it names */
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
        ModifierOverrides rules = new ModifierOverrides();
        GlintModifier ruled = new GlintModifier();
        GlintModifier other = new GlintModifier();
        ModifierEnv film = new ModifierEnv(0F, ModifierKeyframeContext.FILM_REPLAY, maps, InstanceContext.ROOT);

        maps.setEvaluationOverrides(rules);

        String ruledId = ruled.instanceId.get();

        rules.add(ruledId, "intensity", OverrideOp.SET, 3D);
        rules.add(ruledId, "color_r", OverrideOp.SET, 0D);
        rules.add(ruledId, "deterministic", OverrideOp.SET, 1D);

        GlintStyle driven = ruled.style(ModifierKeyframeContext.FILM_REPLAY, maps, 5F);

        check(driven.intensity() == 3F && ((driven.color() >> 16) & 255) == 0 && driven.deterministic() && driven.tick() == 5F, "a rule drives the intensity, a color channel and the clock switch of the modifier");
        check(other.style(ModifierKeyframeContext.FILM_REPLAY, maps, 0F).equals(GlintStyle.DEFAULT), "a rule on one modifier does not touch another");

        GlintTable stacked = new GlintTable();

        ruled.contributeGlint(new GlintTarget(null, stacked, ""), film);
        other.contributeGlint(new GlintTarget(null, stacked, ""), film);

        check(stacked.layers().size() == 2 && stacked.layers().get(0).style().intensity() == 3F && stacked.layers().get(1).style().equals(GlintStyle.DEFAULT), "two modifiers on one form stack, in stack order");

        rules.add(ruledId, "enabled", OverrideOp.SET, 0D);

        GlintTable off = new GlintTable();

        ruled.contributeGlint(new GlintTarget(null, off, ""), film);

        check(off.isEmpty(), "a rule can switch the modifier off");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("GlintCheck OK");
    }
}
