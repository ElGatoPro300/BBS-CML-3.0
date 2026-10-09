import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.ColorEffectsKeyframeFactory;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.InterpContext;

/** Run after compileJava: java -cp build/classes/java/main tools/checks/ColorEffectsCheck.java */
public final class ColorEffectsCheck
{
    private static void check(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args)
    {
        ColorEffectsKeyframeFactory factory = new ColorEffectsKeyframeFactory();
        ColorEffects authored = new ColorEffects(0.25F, 2F, 720F, 0.5F);
        MapType encoded = factory.toData(authored).asMap();

        check(factory.fromData(encoded).equals(authored), "Versioned configuration round trip");
        check(factory.fromData(new MapType()).equals(ColorEffects.DEFAULT), "Absent controls use neutral defaults");
        check(factory.fromData(new StringType("invalid")).isNeutral(), "Non-map payload is safe");
        SpatialColorMask mask = new SpatialColorMask(true, SpatialColorMask.Shape.ELLIPSOID,
            new SpatialColorMask.Vector(0F, 1F, 0F), SpatialColorMask.Vector.ZERO, new SpatialColorMask.Vector(2F, 3F, 4F), 0.25F);
        ColorEffects masked = new ColorEffects(0.25F, 2F, 720F, 0.5F, mask);
        check(factory.fromData(factory.toData(masked)).equals(masked), "Version 2 preserves the shared mask");
        MapType legacy = factory.toData(masked).asMap();
        legacy.putInt("version", 1);
        check(factory.fromData(legacy).equals(authored), "Version 1 retains controls with mask disabled");
        encoded.putInt("version", 99);
        check(factory.fromData(encoded).isNeutral(), "Unknown format is not interpreted as version 1");

        ColorEffects invalid = new ColorEffects(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NaN);
        check(invalid.isNeutral(), "Nonfinite values never reach the shader");
        ColorEffects unrestricted = new ColorEffects(100F, -3F, 9000F, -99F);
        check(unrestricted.equals(new ColorEffects(100F, -3F, 3600F, -99F)), "Only hue remains bounded");
        check(factory.fromData(factory.toData(unrestricted)).equals(unrestricted), "Negative and large controls survive persistence");
        check(new ColorEffects(0F, 1F, -720F, 1F).isNeutral(), "Whole hue turns can bypass rendering");
        check(!new ColorEffects(0F, 1F, 90F, 1F).isNeutral(), "Partial hue turns remain active");

        IInterp linear = new IInterp()
        {
            @Override
            public double interpolate(InterpContext context)
            {
                return context.a + (context.b - context.a) * context.x;
            }

            @Override
            public String getKey()
            {
                return "linear";
            }

            @Override
            public int getKeyCode()
            {
                return 0;
            }
        };
        ColorEffects middle = factory.interpolate(null, ColorEffects.DEFAULT, authored, null, linear, 0.5F);

        check(middle.equals(new ColorEffects(0.125F, 1.5F, 360F, 0.75F)), "Interpolation preserves authored hue turns");
        ColorEffects maskedMiddle = factory.interpolate(null, masked, masked, null, linear, 0.5F);
        check(maskedMiddle.equals(masked), "Composite keyframes retain the mask");
        SurfaceColor paint = new SurfaceColor(0.2F, 0.4F, 0.6F, 0.5F, mask);
        SurfaceColor glow = new SurfaceColor(1F, 0.5F, 0F, 2F, SpatialColorMask.DISABLED);
        check(new SurfaceColor(1F, 1F, 1F, 1000F, null).intensity() == 1000F, "Glow can exceed the former limit");
        check(new SurfaceColor(1F, 1F, 1F, Float.POSITIVE_INFINITY, null).intensity() == 0F, "Infinite emission is rejected");
        ColorEffects surfaces = new ColorEffects(0F, 1F, 0F, 1F, SpatialColorMask.DISABLED, paint, glow);
        check(factory.fromData(factory.toData(surfaces)).equals(surfaces), "Version 3 preserves independent paint and glow masks");
        ColorEffects faded = factory.interpolate(null, ColorEffects.DEFAULT, surfaces, null, linear, 0.5F);
        check(faded.paint().intensity() == 0.25F && faded.glow().intensity() == 1F, "Independent surface intensities interpolate");
        SurfaceColor halo = new SurfaceColor(1F, 0.5F, 0F, 80F, mask, 64F);
        check(SurfaceColor.decode(halo.encode()).equals(halo), "Halo radius persists with masks");
        check(SurfaceColor.interpolate(SurfaceColor.DISABLED, SurfaceColor.DISABLED, halo, halo, linear, 0.5F).radius() == 32F,
            "Halo radius interpolates independently");
        check(SurfaceColor.decode(new MapType()).radius() == 0F, "Legacy films keep the halo disabled");
        check(new SurfaceColor(1F, 1F, 1F, 1F, null, Float.NaN).radius() == 0F, "Invalid halo radius is disabled");
        check(new SurfaceColor(1F, 1F, 1F, 1F, null, 1000F).radius() == 128F, "Halo allocation radius is bounded");
        check(!surfaces.isNeutral(), "Surface effects prevent neutral bypass");
        MapType old = factory.toData(surfaces).asMap();
        old.putInt("version", 2);
        check(factory.fromData(old).isNeutral(), "Version 2 does not interpret future surface fields");
        check(new SurfaceColor(Float.NaN, -1F, 100F, Float.NaN, null).equals(
            new SurfaceColor(1F, 0F, 1F, 0F, SpatialColorMask.DISABLED)), "Invalid surface inputs are sanitized");
        factory.interpolate(null, ColorEffects.DEFAULT, authored, null, linear, 0.9F);
        check(middle.hue() == 360F, "Later interpolation must not mutate an earlier draw snapshot");
        check(factory.copy(authored).equals(authored), "Immutable copy");
        ColorEffects negative = factory.interpolate(null, ColorEffects.DEFAULT,
            new ColorEffects(-10F, -5F, 0F, -9F), null, linear, 0.5F);
        check(negative.equals(new ColorEffects(-5F, -2F, 0F, -4F)), "Negative controls survive interpolation");

        BaseKeyframeFactoryValue<ColorEffects> first = new BaseKeyframeFactoryValue<>("color_effects", factory, ColorEffects.DEFAULT);
        BaseKeyframeFactoryValue<ColorEffects> second = new BaseKeyframeFactoryValue<>("color_effects", factory, ColorEffects.DEFAULT);

        first.set(authored);
        second.fromData(first.toData());
        first.reset();
        check(first.isDefault() && second.get().equals(authored), "Values do not share mutable configuration");
        second.setRuntimeValue(middle);
        check(factory.fromData(second.toData()).equals(authored), "Playback must not overwrite persisted settings");
        check(second.get().equals(middle), "Runtime overrides are visible to the renderer");
        System.out.println("Color effects: persistence, defaults, bounds, interpolation, copying and runtime values passed.");
    }
}
