package mchorse.bbs_mod.utils.pose;

import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.AutoBezier;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.resources.LinkUtils;

import org.joml.Vector3f;

import java.util.Objects;

public class PoseTransform extends Transform
{
    private static final PoseTransform DEFAULT = new PoseTransform();

    public float fix;
    /** The angle of the joint inside the limb, in degrees, for a model that defines a bend for it. */
    public final Vector3f bend = new Vector3f();
    public boolean visible = true;
    public final Color color = new Color().set(Colors.WHITE);
    public float lighting;
    public Link texture;
    public boolean textureChildren;
    /** The limb is drawn without the shader pack lighting (Iris only). */
    public boolean noshadingOpacity;
    /** The opacity also applies to the armor worn on this limb. */
    public boolean armorOpacity;

    public void copyTexture(PoseTransform source)
    {
        this.texture = LinkUtils.copy(source.texture);
        this.textureChildren = source.textureChildren;
    }

    @Override
    public void identity()
    {
        super.identity();

        this.fix = 0F;
        this.bend.zero();
        this.visible = true;
        this.color.set(Colors.WHITE);
        this.lighting = 0F;
        this.texture = null;
        this.textureChildren = false;
        this.noshadingOpacity = false;
        this.armorOpacity = false;
    }

    @Override
    public void lerp(Transform transform, float a)
    {
        if (transform instanceof PoseTransform pose)
        {
            if (a >= 1F)
            {
                this.visible = pose.visible;
                this.copyTexture(pose);
            }

            this.fix = Lerps.lerp(this.fix, pose.fix, a);
            this.bend.lerp(pose.bend, a);

            this.color.r = Lerps.lerp(this.color.r, pose.color.r, a);
            this.color.g = Lerps.lerp(this.color.g, pose.color.g, a);
            this.color.b = Lerps.lerp(this.color.b, pose.color.b, a);
            this.color.a = Lerps.lerp(this.color.a, pose.color.a, a);

            this.lighting = Lerps.lerp(this.lighting, pose.lighting, a);
            this.noshadingOpacity = a >= 0.5F ? pose.noshadingOpacity : this.noshadingOpacity;
            this.armorOpacity = a >= 0.5F ? pose.armorOpacity : this.armorOpacity;
        }

        super.lerp(transform, a);
    }

    @Override
    public void lerp(Transform preA, Transform a, Transform b, Transform postB, IInterp interp, float x)
    {
        super.lerp(preA, a, b, postB, interp, x);

        if (preA instanceof PoseTransform preA1)
        {
            PoseTransform a1 = (PoseTransform) a;
            PoseTransform b1 = (PoseTransform) b;
            PoseTransform postB1 = (PoseTransform) postB;

            this.visible = x < 1F ? a1.visible : b1.visible;
            this.copyTexture(x < 1F ? a1 : b1);
            this.fix = (float) interp.interpolate(IInterp.context.set(preA1.fix, a1.fix, b1.fix, postB1.fix, x));
            this.lerp(this.bend, preA1.bend, a1.bend, b1.bend, postB1.bend, interp, x);

            this.color.set(
                (float) MathUtils.clamp(interp.interpolate(IInterp.context.set(preA1.color.r, a1.color.r, b1.color.r, postB1.color.r, x)), 0F, 1F),
                (float) MathUtils.clamp(interp.interpolate(IInterp.context.set(preA1.color.g, a1.color.g, b1.color.g, postB1.color.g, x)), 0F, 1F),
                (float) MathUtils.clamp(interp.interpolate(IInterp.context.set(preA1.color.b, a1.color.b, b1.color.b, postB1.color.b, x)), 0F, 1F),
                (float) MathUtils.clamp(interp.interpolate(IInterp.context.set(preA1.color.a, a1.color.a, b1.color.a, postB1.color.a, x)), 0F, 1F)
            );

            this.lighting = (float) interp.interpolate(IInterp.context.set(preA1.lighting, a1.lighting, b1.lighting, postB1.lighting, x));
            this.noshadingOpacity = x >= 0.5F ? b1.noshadingOpacity : a1.noshadingOpacity;
            this.armorOpacity = x >= 0.5F ? b1.armorOpacity : a1.armorOpacity;
        }
    }

    @Override
    public void autoLerp(Transform preA, Transform a, Transform b, Transform postB, float pt, float at, float bt, float qt, boolean clamped, float x)
    {
        super.autoLerp(preA, a, b, postB, pt, at, bt, qt, clamped, x);

        if (preA instanceof PoseTransform preA1)
        {
            PoseTransform a1 = (PoseTransform) a;
            PoseTransform b1 = (PoseTransform) b;
            PoseTransform postB1 = (PoseTransform) postB;

            this.visible = x < 1F ? a1.visible : b1.visible;
            this.copyTexture(x < 1F ? a1 : b1);
            this.fix = (float) AutoBezier.get(preA1.fix, a1.fix, b1.fix, postB1.fix, pt, at, bt, qt, clamped, x);
            this.autoLerp(this.bend, preA1.bend, a1.bend, b1.bend, postB1.bend, pt, at, bt, qt, clamped, x);

            this.color.set(
                (float) MathUtils.clamp(AutoBezier.get(preA1.color.r, a1.color.r, b1.color.r, postB1.color.r, pt, at, bt, qt, clamped, x), 0F, 1F),
                (float) MathUtils.clamp(AutoBezier.get(preA1.color.g, a1.color.g, b1.color.g, postB1.color.g, pt, at, bt, qt, clamped, x), 0F, 1F),
                (float) MathUtils.clamp(AutoBezier.get(preA1.color.b, a1.color.b, b1.color.b, postB1.color.b, pt, at, bt, qt, clamped, x), 0F, 1F),
                (float) MathUtils.clamp(AutoBezier.get(preA1.color.a, a1.color.a, b1.color.a, postB1.color.a, pt, at, bt, qt, clamped, x), 0F, 1F)
            );

            this.lighting = (float) AutoBezier.get(preA1.lighting, a1.lighting, b1.lighting, postB1.lighting, pt, at, bt, qt, clamped, x);
            this.noshadingOpacity = x >= 0.5F ? b1.noshadingOpacity : a1.noshadingOpacity;
            this.armorOpacity = x >= 0.5F ? b1.armorOpacity : a1.armorOpacity;
        }
    }

    @Override
    public boolean equals(Object obj)
    {
        boolean result = super.equals(obj);

        if (obj instanceof PoseTransform poseTransform)
        {
            result = result && this.fix == poseTransform.fix;
            result = result && this.bend.equals(poseTransform.bend);
            result = result && this.visible == poseTransform.visible;
            result = result && this.color.equals(poseTransform.color);
            result = result && this.lighting == poseTransform.lighting;
            result = result && Objects.equals(this.texture, poseTransform.texture) && this.textureChildren == poseTransform.textureChildren;
            result = result && this.noshadingOpacity == poseTransform.noshadingOpacity;
            result = result && this.armorOpacity == poseTransform.armorOpacity;
        }

        return result;
    }

    @Override
    public int contentHash()
    {
        int hash = super.contentHash();

        hash = 31 * hash + Float.floatToIntBits(this.fix);
        hash = 31 * hash + this.bend.hashCode();
        hash = 31 * hash + Boolean.hashCode(this.visible);
        hash = 31 * hash + this.color.getARGBColor();
        hash = 31 * hash + Float.floatToIntBits(this.lighting);
        hash = 31 * hash + Objects.hashCode(this.texture);
        hash = 31 * hash + Boolean.hashCode(this.textureChildren);
        hash = 31 * hash + Boolean.hashCode(this.noshadingOpacity);
        hash = 31 * hash + Boolean.hashCode(this.armorOpacity);

        return hash;
    }

    @Override
    public Transform copy()
    {
        PoseTransform transform = new PoseTransform();

        transform.copy(this);

        return transform;
    }

    @Override
    public void copy(Transform transform)
    {
        if (transform instanceof PoseTransform poseTransform)
        {
            this.fix = poseTransform.fix;
            this.bend.set(poseTransform.bend);
            this.visible = poseTransform.visible;
            this.color.copy(poseTransform.color);
            this.lighting = poseTransform.lighting;
            this.copyTexture(poseTransform);
            this.noshadingOpacity = poseTransform.noshadingOpacity;
            this.armorOpacity = poseTransform.armorOpacity;
        }

        super.copy(transform);
    }

    @Override
    public void add(Transform transform)
    {
        super.add(transform);

        if (transform instanceof PoseTransform pose)
        {
            this.fix += pose.fix;
            this.bend.add(pose.bend);
            this.visible &= pose.visible;
            this.color.mul(pose.color);
            this.lighting += pose.lighting;
            if (pose.texture != null) this.copyTexture(pose);
            this.noshadingOpacity |= pose.noshadingOpacity;
            this.armorOpacity |= pose.armorOpacity;
        }
    }

    @Override
    public void mirrorX()
    {
        super.mirrorX();

        this.bend.mul(1F, -1F, -1F);
    }

    @Override
    public void toData(MapType data)
    {
        super.toData(data);

        data.putFloat("fix", this.fix);
        data.putBool("visible", this.visible);
        data.putInt("color", this.color.getARGBColor());
        data.putFloat("lighting", this.lighting);
        if (this.texture != null) data.put("texture", LinkUtils.toData(this.texture));
        if (this.textureChildren) data.putBool("texture_children", true);

        if (this.bend.x != 0F || this.bend.y != 0F || this.bend.z != 0F)
        {
            data.put("bend", DataStorageUtils.vector3fToData(this.bend));
        }

        if (this.noshadingOpacity)
        {
            data.putBool("noshading_opacity", true);
        }

        if (this.armorOpacity)
        {
            data.putBool("armor_opacity", true);
        }
    }

    @Override
    public void fromData(MapType data)
    {
        super.fromData(data);

        this.fix = data.getFloat("fix");
        this.bend.set(DataStorageUtils.vector3fFromData(data.getList("bend")));
        this.visible = data.getBool("visible", true);
        this.color.set(data.getInt("color", Colors.WHITE));
        this.lighting = data.getFloat("lighting");
        this.texture = data.has("texture") ? LinkUtils.create(data.get("texture")) : null;
        this.textureChildren = data.getBool("texture_children", false);
        this.noshadingOpacity = data.getBool("noshading_opacity", false);
        this.armorOpacity = data.getBool("armor_opacity", false);
    }

    @Override
    public boolean isDefault()
    {
        return this.equals(DEFAULT);
    }
}
