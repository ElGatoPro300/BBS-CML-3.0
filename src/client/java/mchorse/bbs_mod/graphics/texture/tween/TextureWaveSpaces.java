package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.VideoForm;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.overlay.OverlayMath;
import mchorse.bbs_mod.modifiers.overlay.OverlayTextureTracks;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.utils.keyframes.texture.FlatShape;
import mchorse.bbs_mod.utils.keyframes.texture.PoseSnapshot;
import mchorse.bbs_mod.utils.keyframes.texture.SurfaceTarget;
import mchorse.bbs_mod.utils.keyframes.texture.TextureSurface;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenStyle;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The space a wave shared by the textures of a tree of forms is measured in: the box of the model of the owner at rest. Every
 * body part that is a model, a mob, a billboard or an extruded image is placed in it by the rest layout of the tree (the frames of the bones at rest, the transforms of
 * the body parts and of their forms as stored), and all of them are given the same reach, the farthest face from the origin, so
 * they end together. It only reads data: no pose of a model is touched, so it may run in the middle of a draw.
 *
 * <p>It is asked for in every pass of every copy of a form, so the reach, which looks at every face, is kept by what it comes
 * from.
 */
final class TextureWaveSpaces
{
    private static final int KEPT = 64;
    /* Points looked at to find the reach over an outline, shared by the faces */
    private static final int SAMPLES = 100000;
    private static final int MIN_DIVISIONS = 4;
    private static final int MAX_DIVISIONS = 64;

    private record Placed(SurfaceTarget target, String model, ModelBindingGeometry.ExtractedGeometry geometry, Matrix4f toOwner, FlatShape flat, Map<String, Matrix4f> bones)
    {
    }

    /* The geometry is compared by identity: a model that is loaded again has another one */
    private record Face(ModelBindingGeometry.ExtractedGeometry geometry, String material, Matrix4f toSpace)
    {
    }

    private record ReachKey(List<Face> faces, float x, float y, float z, TextureTweenStyle style, float widthRatio, float depthRatio)
    {
    }

    /* The geometry of a model and the bones a pose snapshot moved, by identity */
    private record PosedKey(ModelBindingGeometry.ExtractedGeometry geometry, Map<String, Matrix4f> bones)
    {
        @Override
        public boolean equals(Object other)
        {
            return other instanceof PosedKey key && key.geometry == this.geometry && key.bones == this.bones;
        }

        @Override
        public int hashCode()
        {
            return 31 * System.identityHashCode(this.geometry) + System.identityHashCode(this.bones);
        }
    }

    /* Kept so that a posed geometry is the same object from pass to pass, as the key of a reach asks */
    private final Map<PosedKey, ModelBindingGeometry.ExtractedGeometry> posed = new LinkedHashMap<>(KEPT, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<PosedKey, ModelBindingGeometry.ExtractedGeometry> eldest)
        {
            return this.size() > KEPT;
        }
    };

    private final Map<ReachKey, Float> reaches = new LinkedHashMap<>(KEPT, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<ReachKey, Float> eldest)
        {
            return this.size() > KEPT;
        }
    };

    /* Kept so that the geometry of one quad is the same object from pass to pass, as the key of a reach asks */
    private final Map<FlatShape, ModelBindingGeometry.ExtractedGeometry> quads = new LinkedHashMap<>(KEPT, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<FlatShape, ModelBindingGeometry.ExtractedGeometry> eldest)
        {
            return this.size() > KEPT;
        }
    };

    private final TexturePoseSnapshots poses = new TexturePoseSnapshots();

    private final MobGeometries mobs;

    TextureWaveSpaces(MobGeometries mobs)
    {
        this.mobs = mobs;
    }

    void clear()
    {
        this.poses.clear();
        this.reaches.clear();
        this.quads.clear();
        this.posed.clear();
    }

    /** @return the surface of each target whose form is a model or flat; the others cross the plane of their image */
    Map<String, TextureSurface> of(Form root, List<SurfaceTarget> targets, TextureTweenStyle style, PoseSnapshot snapshot)
    {
        Map<String, Matrix4f> layout = layoutOf(root);

        Map<String, Map<String, Matrix4f>> moves = Map.of();

        if (snapshot != null && root != null)
        {
            TexturePoseSnapshots.Pose pose = this.poses.layout(root, snapshot, this.mobs);

            layout.putAll(pose.spaces());
            moves = pose.bones();
        }

        List<Placed> placed = this.placed(root, targets, layout, moves);

        if (placed.isEmpty())
        {
            return Map.of();
        }

        Matrix4f box = boxOf(root, placed);
        /* The box takes each side to 1, so its scales tell how long the sides are */
        float widthRatio = box.m11() / box.m00();

        /* The space of a model is a half turn away from its form: seen from the front its right is the other way */
        if (root instanceof ModelForm model && geometryOf(model) != null)
        {
            widthRatio = -widthRatio;
        }

        float depthRatio = box.m11() / box.m22();
        List<Face> faces = new ArrayList<>(placed.size());

        for (Placed surface : placed)
        {
            faces.add(new Face(surface.geometry(), surface.target().material(), new Matrix4f(box).mul(surface.toOwner())));
        }

        float reach = this.reaches.computeIfAbsent(new ReachKey(faces, style.originX(), style.originY(), style.originZ(), waveOnly(style), widthRatio, depthRatio), TextureWaveSpaces::reachOf);
        Map<String, TextureSurface> surfaces = new HashMap<>();

        for (int i = 0; i < placed.size(); i++)
        {
            Placed surface = placed.get(i);

            surfaces.put(surface.target().id(), new TextureSurface(surface.model(), surface.target().material(), faces.get(i).toSpace(), reach, surface.flat(), widthRatio, depthRatio, surface.bones()));
        }

        return surfaces;
    }

    /** The targets that have a surface to cross, each where the layout has its form. */
    private List<Placed> placed(Form root, List<SurfaceTarget> targets, Map<String, Matrix4f> layout, Map<String, Map<String, Matrix4f>> moves)
    {
        List<Placed> placed = new ArrayList<>();

        for (SurfaceTarget target : targets)
        {
            Form form = OverlayTextureTracks.formAt(root, target.chain());
            Matrix4f toOwner = layout.get(target.chain());

            if (form instanceof ModelForm model && toOwner != null)
            {
                ModelBindingGeometry.ExtractedGeometry geometry = geometryOf(model);

                if (geometry != null)
                {
                    Map<String, Matrix4f> bones = moves.get(target.chain());

                    if (bones != null)
                    {
                        geometry = this.posed.computeIfAbsent(new PosedKey(geometry, bones), (k) -> ModelBindingGeometry.posed(k.geometry(), k.bones()));
                    }

                    placed.add(new Placed(target, model.model.get(), geometry, toOwner, null, bones));
                }
            }
            else if (form instanceof MobForm mob && toOwner != null && target.material().isEmpty())
            {
                ModelBindingGeometry.ExtractedGeometry geometry = this.mobs.of(mob);

                if (geometry != null)
                {
                    Map<String, Matrix4f> bones = moves.get(target.chain());

                    if (bones != null)
                    {
                        geometry = this.posed.computeIfAbsent(new PosedKey(geometry, bones), (k) -> ModelBindingGeometry.posed(k.geometry(), k.bones()));
                    }

                    placed.add(new Placed(target, MobGeometries.idOf(mob), geometry, toOwner, null, bones));
                }
            }
            else if (toOwner != null && target.material().isEmpty())
            {
                FlatShape shape = shapeOf(form, target.image());

                if (shape != null)
                {
                    placed.add(new Placed(target, null, this.quads.computeIfAbsent(shape, TextureWaveSpaces::quadOf), toOwner, shape, null));
                }
            }
        }

        return placed;
    }

    /**
     * Takes a position of the frame of the replay that plays {@code root} (its place and body yaw) into the box the origin is
     * given in: through the transforms the form has in this pass and, for a body part that owns the stack, its rest place.
     *
     * @return {@code null} when there is nothing for a shared wave to cross
     */
    Vector3f originInBox(Form root, List<SurfaceTarget> targets, Vector3f inReplay)
    {
        List<Placed> placed = root == null ? List.of() : this.placed(root, targets, layoutOf(root), Map.of());

        if (placed.isEmpty())
        {
            return null;
        }

        Form top = root;

        while (top.getParentForm() != null)
        {
            top = top.getParentForm();
        }

        String[] own = TexturePoseSnapshots.chainOf(top, root, "", "");
        Matrix4f at = own == null ? null : layoutOf(top).get(own[0]);

        if (at == null)
        {
            return null;
        }

        Matrix4f frame = new Matrix4f();
        Transform transform = new Transform();

        transform.copy(top.transform.get());
        OverlayMath.add(transform, top.transformOverlay.get());

        for (ValueTransform additional : top.additionalTransforms)
        {
            OverlayMath.add(transform, additional.get());
        }

        apply(frame, transform);

        if (top instanceof ModelForm model)
        {
            ModelInstance instance = BBSModClient.getModels().getModel(model.model.get());

            if (instance != null)
            {
                frame.scale(instance.scale);
            }

            frame.rotateY((float) Math.PI);
        }

        Vector3f point = frame.mul(at).invert().transformPosition(new Vector3f(inReplay));
        Vector3f origin = this.boxOf(root, placed).transformPosition(point);

        /* A form scaled to nothing has no way back */
        return origin.isFinite() ? origin : null;
    }

    /** The distance from the origin to the farthest corner of a face: where the shared wave ends. */
    private static float reachOf(ReachKey key)
    {
        Vector3f origin = new Vector3f(key.x(), key.y(), key.z());
        Vector3f point = new Vector3f();
        float reach = 0F;

        /* An outline is not convex: the farthest point of a face may be inside it */
        int divisions = key.style().silhouette() == null ? 1 : divisionsFor(key.faces());

        for (Face surface : key.faces())
        {
            Matrix4f toSpace = surface.toSpace();

            for (ModelBindingGeometry.SurfaceTriangle face : ModelBindingGeometry.facesOf(surface.geometry(), surface.material()))
            {
                for (int i = 0; i <= divisions; i++)
                {
                    for (int j = 0; i + j <= divisions; j++)
                    {
                        float b = i / (float) divisions;
                        float c = j / (float) divisions;
                        float a = 1F - b - c;

                        toSpace.transformPosition(
                            face.x0() * a + face.x1() * b + face.x2() * c,
                            face.y0() * a + face.y1() * b + face.y2() * c,
                            face.z0() * a + face.z1() * b + face.z2() * c,
                            point
                        );
                        reach = Math.max(reach, distance(key, origin, point));
                    }
                }
            }
        }

        return reach;
    }

    private static float distance(ReachKey key, Vector3f origin, Vector3f point)
    {
        return key.style().distance(point.x - origin.x, point.y - origin.y, point.z - origin.z, key.widthRatio(), key.depthRatio());
    }

    /** How many parts each side of a face is cut into, so that all the faces make about {@link #SAMPLES} points. */
    private static int divisionsFor(List<Face> faces)
    {
        int count = 0;

        for (Face surface : faces)
        {
            count += ModelBindingGeometry.facesOf(surface.geometry(), surface.material()).size();
        }

        int divisions = (int) Math.sqrt(2D * SAMPLES / Math.max(1, count));

        return Math.max(MIN_DIVISIONS, Math.min(MAX_DIVISIONS, divisions));
    }

    /** A style with only what a reach comes from, so that another colour or block does not look for it again. */
    private static TextureTweenStyle waveOnly(TextureTweenStyle style)
    {
        return new TextureTweenStyle(
            TextureTweenMode.DISSIPATION, false, 1, false, 0, false, 0F, 0F, 0F, false,
            0F, 0F, 0F, 0F, 0F, 1F, style.shape(), style.silhouette()
        );
    }

    /**
     * Where the model space of every form of the tree stands at rest, in the model space of the owner, by the chain of body parts
     * to it. It follows what the draw of the forms does with their body parts.
     */
    static Map<String, Matrix4f> layoutOf(Form root)
    {
        Map<String, Matrix4f> layout = new HashMap<>();

        if (root != null)
        {
            place(layout, root, "", new Matrix4f());
        }

        return layout;
    }

    private static void place(Map<String, Matrix4f> layout, Form form, String chain, Matrix4f space)
    {
        layout.put(chain, space);

        /* What is inside a framebuffer is drawn into its image, not around it */
        if (form instanceof FramebufferForm)
        {
            return;
        }

        ModelInstance model = form instanceof ModelForm modelForm ? BBSModClient.getModels().getModel(modelForm.model.get()) : null;
        Map<String, Matrix4f> bones = model == null ? Map.of() : ModelBindingGeometry.restBones(model);

        for (BodyPart part : form.parts.getAllTyped())
        {
            Form child = part.getForm();

            if (child == null)
            {
                continue;
            }

            Matrix4f at = new Matrix4f(space);

            if (form instanceof ModelForm)
            {
                Matrix4f bone = bones.get(part.bone.get());

                at.mul(bone != null ? bone : new Matrix4f().rotateY((float) Math.PI));
            }

            apply(at, part.transform.getOriginalValue());
            apply(at, restTransform(child));

            if (child instanceof ModelForm childModel)
            {
                ModelInstance instance = BBSModClient.getModels().getModel(childModel.model.get());

                if (instance != null)
                {
                    at.scale(instance.scale);
                }

                /* Every model is drawn a half turn away from its form */
                at.rotateY((float) Math.PI);
            }

            place(layout, child, LimbTarget.childPrefix(chain, part.getUid()), at);
        }
    }

    /** The transform of a form as stored, with no keys and no modifiers. */
    private static Transform restTransform(Form form)
    {
        Transform transform = new Transform();

        transform.copy(form.transform.getOriginalValue());
        OverlayMath.add(transform, form.transformOverlay.getOriginalValue());

        for (ValueTransform additional : form.additionalTransforms)
        {
            OverlayMath.add(transform, additional.getOriginalValue());
        }

        return transform;
    }

    private static void apply(Matrix4f matrix, Transform transform)
    {
        matrix.translate(transform.translate.x, transform.translate.y, transform.translate.z);
        matrix.translate(transform.pivot.x, transform.pivot.y, transform.pivot.z);
        matrix.rotate(transform.createRotation());
        matrix.scale(transform.scale);
        matrix.translate(-transform.pivot.x, -transform.pivot.y, -transform.pivot.z);
    }

    /**
     * The quad of a billboard or an extruded form showing an image, as their renderers make it; a billboard that turns to the
     * camera or is curved counts as the flat quad it is at rest. {@code null} for other forms, or while there is no image.
     */
    private static FlatShape shapeOf(Form form, Link image)
    {
        boolean billboard = form instanceof BillboardForm && !(form instanceof VideoForm);
        Texture texture = image != null && (billboard || form instanceof ExtrudedForm) ? BBSModClient.getTextures().getTexture(image) : null;

        if (texture == null || texture.width <= 0 || texture.height <= 0)
        {
            return null;
        }

        float width = texture.width;
        float height = texture.height;
        BillboardForm flat = billboard ? (BillboardForm) form : null;
        Vector4f crop = flat == null ? new Vector4f() : flat.crop.get();
        boolean resize = flat != null && flat.resizeCrop.get();
        float shownWidth = resize ? width - crop.x - crop.z : width;
        float shownHeight = resize ? height - crop.y - crop.w : height;
        float halfWidth = shownHeight > shownWidth ? shownWidth / shownHeight : 1F;
        float halfHeight = shownWidth > shownHeight ? shownHeight / shownWidth : 1F;
        float offsetU = flat == null ? 0F : flat.offsetX.get() / width;
        float offsetV = flat == null ? 0F : flat.offsetY.get() / height;
        float rotation = flat == null ? 0F : flat.rotation.get();

        return new FlatShape(halfWidth, halfHeight, resize, crop.x / width, crop.y / height, 1F - crop.z / width, 1F - crop.w / height, offsetU, offsetV, rotation);
    }

    private static ModelBindingGeometry.ExtractedGeometry quadOf(FlatShape shape)
    {
        return ModelBindingGeometry.quad(
            PlaneTextureCoordinates.onQuad(shape, shape.left(), shape.top(), new Vector3f()),
            PlaneTextureCoordinates.onQuad(shape, shape.right(), shape.top(), new Vector3f()),
            PlaneTextureCoordinates.onQuad(shape, shape.right(), shape.bottom(), new Vector3f()),
            PlaneTextureCoordinates.onQuad(shape, shape.left(), shape.bottom(), new Vector3f())
        );
    }

    private static ModelBindingGeometry.ExtractedGeometry geometryOf(ModelForm form)
    {
        ModelInstance instance = BBSModClient.getModels().getModel(form.model.get());

        return instance == null ? null : ModelBindingGeometry.extract(instance);
    }

    /**
     * What takes a position of the model space of the owner into the box of its model at rest, which body parts do not make
     * bigger. An owner that is not a model has the box of what the wave crosses.
     */
    private Matrix4f boxOf(Form root, List<Placed> placed)
    {
        ModelBindingGeometry.ExtractedGeometry own = root instanceof ModelForm model ? geometryOf(model)
            : root instanceof MobForm mob ? this.mobs.of(mob) : null;

        if (own != null)
        {
            return own.bounds().normalization();
        }

        Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        Vector3f point = new Vector3f();

        for (Placed surface : placed)
        {
            ModelBindingGeometry.Bounds bounds = surface.geometry().bounds();

            for (int corner = 0; corner < 8; corner++)
            {
                surface.toOwner().transformPosition(
                    (corner & 1) == 0 ? bounds.minX() : bounds.maxX(),
                    (corner & 2) == 0 ? bounds.minY() : bounds.maxY(),
                    (corner & 4) == 0 ? bounds.minZ() : bounds.maxZ(),
                    point
                );
                min.min(point);
                max.max(point);
            }
        }

        Vector3f extent = max.sub(min, new Vector3f());

        /* A side with no size, as the depth of billboards alone, is one block with what there is in its middle */
        for (int axis = 0; axis < 3; axis++)
        {
            if (extent.get(axis) < 1.0E-4F)
            {
                extent.setComponent(axis, 1F);
                min.setComponent(axis, min.get(axis) - 0.5F);
            }
        }

        return new Matrix4f().scale(1F / extent.x, 1F / extent.y, 1F / extent.z).translate(-min.x, -min.y, -min.z);
    }
}
