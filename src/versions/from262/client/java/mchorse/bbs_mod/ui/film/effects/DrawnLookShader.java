package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.camera.clips.effects.EffectsParameters;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.texture.Texture;

import org.joml.Matrix4f;
import org.joml.Vector2f;

import java.util.Map;
import java.util.function.Supplier;

/** Makes the scene look drawn: flat colors with dots, and lines where the shapes end. */
final class DrawnLookShader
{
    private final EffectPass cartoon = new EffectPass("scene_cartoon.fsh");
    private final EffectPass outline = new EffectPass("scene_outline.fsh");
    private final SceneProjection scene;

    DrawnLookShader(SceneProjection scene)
    {
        this.scene = scene;
    }

    private static float get(Map<String, Double> values, String id)
    {
        return values.getOrDefault(id, EffectsParameters.neutral(id)).floatValue();
    }

    static boolean hasOutline(Map<String, Double> values)
    {
        return get(values, EffectsClip.OUTLINE_STRENGTH) > 0.0001F;
    }

    void applyCartoon(Map<String, Double> values, Supplier<Texture> screenCapture)
    {
        float strength = get(values, EffectsClip.CARTOON_STRENGTH);

        if (strength <= 0.0001F)
        {
            return;
        }

        Texture screen = screenCapture.get();

        if (!this.cartoon.begin())
        {
            return;
        }

        this.cartoon.setTexture("u_sampler", 0, screen.id);
        float scale = PictureScale.get(values, "cartoon", screen.height);

        this.cartoon.set("u_size", screen.width / scale, screen.height / scale);
        this.cartoon.set("u_strength", strength);
        this.cartoon.set("u_paint",
            get(values, EffectsClip.CARTOON_RADIUS), get(values, EffectsClip.CARTOON_LEVELS),
            get(values, EffectsClip.CARTOON_BRIGHTNESS), get(values, EffectsClip.CARTOON_CONTRAST)
        );
        this.cartoon.set("u_dots", get(values, EffectsClip.CARTOON_DOTS), get(values, EffectsClip.CARTOON_DOT_SIZE), get(values, EffectsClip.CARTOON_DOT_SOFTNESS));
        this.cartoon.set("u_edges", get(values, EffectsClip.CARTOON_EDGES));
        this.cartoon.draw();
        this.cartoon.end(screen);
    }

    /** @param depth the texture with the depth of the scene, or 0 */
    void applyOutline(Map<String, Double> values, Map<String, Integer> colors, int depth, Supplier<Texture> screenCapture)
    {
        Matrix4f projection = this.scene.get();

        if (depth <= 0 || !this.scene.isPerspective() || !hasOutline(values))
        {
            return;
        }

        Vector2f terms = DepthConvention.distanceTerms(projection);
        Texture screen = screenCapture.get();

        if (!this.outline.begin())
        {
            return;
        }

        this.outline.setTexture("u_sampler", 0, screen.id);
        this.outline.setTexture("u_depthSampler", 1, depth);
        this.outline.set("u_size", screen.width, screen.height);
        this.outline.set("u_projection", projection.m00(), projection.m11(), terms.x, terms.y);
        this.outline.setColor("u_color", colors, EffectsClip.OUTLINE_COLOR, EffectsParameters.neutralColor(EffectsClip.OUTLINE_COLOR));
        this.outline.set("u_strength", get(values, EffectsClip.OUTLINE_STRENGTH));
        this.outline.set("u_radius", get(values, EffectsClip.OUTLINE_RADIUS));
        this.outline.set("u_depth", get(values, EffectsClip.OUTLINE_DEPTH) / 1000F, get(values, EffectsClip.OUTLINE_DEPTH_FADE) / 100F);
        this.outline.set("u_normal", get(values, EffectsClip.OUTLINE_NORMAL_THRESHOLD), get(values, EffectsClip.OUTLINE_NORMAL_FADE));
        this.outline.set("u_useNormal", get(values, EffectsClip.OUTLINE_NORMAL));
        this.outline.setInteger("u_blend", Math.round(get(values, EffectsClip.OUTLINE_BLEND)));
        this.outline.draw();
        this.outline.end(screen);
    }

    void delete()
    {
        this.cartoon.delete();
        this.outline.delete();
    }
}
