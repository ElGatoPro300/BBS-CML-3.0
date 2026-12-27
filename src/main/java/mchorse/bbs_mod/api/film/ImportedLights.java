package mchorse.bbs_mod.api.film;

import mchorse.bbs_mod.forms.forms.LightForm;
import mchorse.bbs_mod.lighting.DynamicLightSource;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Lets an addon with lights of its own be the one that makes the lights of the projects of other programs, with their color,
 * cone and shadows. Without any, they are the light of BBS, which is a level and a radius.
 */
public final class ImportedLights
{
    /** How many different radii a light of BBS has in each block. */
    private static final double RADIUS_STEPS = 4D;
    private static final List<Provider> PROVIDERS = new CopyOnWriteArrayList<>();

    @FunctionalInterface
    public interface Provider
    {
        /**
         * @param light the light at the start of the project; only its kind stays the same
         * @return a new form each time, or {@code null} to leave the light to the others
         */
        ImportedLightForm create(ImportedLight light);
    }

    private ImportedLights()
    {}

    /** Call it from the common entrypoint. The last one that is registered is asked first. */
    public static void register(Provider provider)
    {
        PROVIDERS.add(0, Objects.requireNonNull(provider, "Provider"));
    }

    public static void unregister(Provider provider)
    {
        PROVIDERS.remove(provider);
    }

    public static ImportedLightForm create(ImportedLight light)
    {
        for (Provider provider : PROVIDERS)
        {
            ImportedLightForm form = provider.create(light);

            if (form != null)
            {
                return form;
            }
        }

        LightForm form = new LightForm();

        return new ImportedLightForm(form).choice(form.level, ImportedLights::getLevel).choice(form.radius, ImportedLights::getRadius);
    }

    /** The level that is as bright as a light: the levels of the game are darker than a line, except the last one. */
    private static int getLevel(ImportedLight light)
    {
        double brightest = Math.max(light.color().r, Math.max(light.color().g, light.color().b));
        double brightness = Math.max(0D, Math.min(1D, light.strength() * brightest));

        return (int) Math.round(DynamicLightSource.MAX_LUMINANCE * 4D * brightness / (1D + 3D * brightness));
    }

    /** There only the end of the range fades and here all of it does: at half of the light they are the same. */
    private static float getRadius(ImportedLight light)
    {
        double range = light.range() * (2D - Math.min(1D, light.fade()));

        return (float) (Math.round(Math.max(1D, Math.min(DynamicLightSource.MAX_RADIUS, range)) * RADIUS_STEPS) / RADIUS_STEPS);
    }
}
