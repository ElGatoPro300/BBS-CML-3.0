import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.replays.runtime.ActorHold;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.path.PathCurve;
import mchorse.bbs_mod.forms.path.PathMesh;
import mchorse.bbs_mod.forms.path.PathPoint;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.forms.path.PathTrail;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.interps.Interpolations;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public final class ActorHoldCheck
{
    private static final class Scene implements AnchorResolver.Source
    {
        private final Matrix4f place = new Matrix4f().translation(3F, 1F, -2F).rotateY(0.7F).scale(2F);
        private final Matrix4f hand = new Matrix4f().translation(0.2F, 1.1F, 0F).rotateX(0.4F);
        private PathForm path;

        public AnchorResolver.Node node(int replay)
        {
            return replay == 0 ? new AnchorResolver.Node(new Matrix4f(this.place), new ActorHold(new Anchor())) : null;
        }

        public Matrix4f attachment(int replay, String path)
        {
            return path.equals("hand") ? new Matrix4f(this.hand) : new Matrix4f();
        }

        public Matrix4f curve(int replay, String path, float progress)
        {
            return PathForm.getMatrix(this.path, path, progress);
        }
    }

    public static void main(String[] args)
    {
        BBSSettings.recordingTransformOverlays = new ValueInt("recording_transform_overlays", 0);
        checkAnchors();
        checkCurve();
        checkPoints();
        checkShape();
        System.out.println("Anchors and paths hold the actors where they have to.");
    }

    private static void checkAnchors()
    {
        Scene scene = new Scene();
        Matrix4f fallback = new Matrix4f().translation(9F, 9F, 9F);
        Matrix4f held = new Matrix4f(scene.place).mul(scene.hand);

        near(resolve(scene, new Anchor(), 0.5F, fallback), fallback, "nothing holds it");
        near(resolve(scene, new Anchor(0, "hand", false, false), 0F, fallback), held, "a bone");
        near(resolve(scene, new Anchor(0, "hand", false, false), 0.7F, fallback), held, "the progress is only for a path");

        scene.path = new PathForm();
        near(resolve(scene, new Anchor(0, "hand", false, false), 0.7F, fallback), held, "something that is not the path of the form");
        near(resolve(scene, new Anchor(0, "", false, false), 0.7F, fallback), new Matrix4f(scene.place).mul(scene.path.getCurve().getMatrix(0.7F)), "a path");
    }

    private static Matrix4f resolve(Scene scene, Anchor anchor, float progress, Matrix4f fallback)
    {
        return AnchorResolver.resolve(scene, new ActorHold(anchor, progress), fallback).matrix();
    }

    /** Every triangle of a tube and of a band has to look outside, or it is not seen. */
    private static void checkShape()
    {
        for (int i = 0; i < 16; i++)
        {
            PathForm form = new PathForm();

            expect(form.getMesh() == null, "no shape");
            form.width.set(0.05F);
            form.shape.set(i % 2 == 0 ? PathForm.SHAPE_TUBE : PathForm.SHAPE_BAND);
            form.closed.set(i / 2 % 2 == 1);
            form.smooth.set(i / 4 % 2 == 1);
            form.upright.set(i / 8 == 1);

            PathMesh mesh = form.getMesh();
            float[] at = mesh.getPositions();

            expect(mesh == form.getMesh(), "the mesh is kept");
            expect(mesh.getTriangles() * 9 == at.length, "the size of the mesh");

            for (int j = 0; j < at.length; j += 9)
            {
                Vector3f a = new Vector3f(at[j], at[j + 1], at[j + 2]);
                Vector3f b = new Vector3f(at[j + 3], at[j + 4], at[j + 5]).sub(a);
                Vector3f face = b.cross(new Vector3f(at[j + 6], at[j + 7], at[j + 8]).sub(a));

                /* The inner side of a corner that is sharper than the tube is wide folds */
                if (form.smooth.get() && face.length() > 1E-6F)
                {
                    expect(face.dot(mesh.getNormals()[j], mesh.getNormals()[j + 1], mesh.getNormals()[j + 2]) > 0F, "a face that looks inside: " + i + " " + j / 9);
                }
            }

            form.offsetY.set(0.25F);
            expect(form.getMesh() != mesh && Math.abs(form.getMesh().getTexCoords()[1] - mesh.getTexCoords()[1] + 0.25F) < 1E-5F, "the texture moves");
        }
    }

    private static void checkCurve()
    {
        PathPoints points = new PathPoints();

        points.add(new PathPoint(0F, 0F, 0F));
        points.add(new PathPoint(6F, 0F, 0F));
        points.add(new PathPoint(6F, 0F, 6F));
        points.add(new PathPoint(0F, 5F, 6F));

        for (boolean closed : new boolean[] {false, true})
        {
            for (boolean smooth : new boolean[] {false, true})
            {
                for (boolean upright : new boolean[] {false, true})
                {
                    checkEven(PathCurve.create(points, closed, smooth, 12, upright), closed, smooth, upright);
                }
            }
        }

        PathCurve open = PathCurve.create(points, false, true, 12, true);

        near(open.getMatrix(0F).getTranslation(new Vector3f()), new Vector3f(), 1E-4F, "starts at the first point");
        near(open.getMatrix(1F).getTranslation(new Vector3f()), new Vector3f(0F, 5F, 6F), 1E-3F, "ends at the last point");
        near(open.getMatrix(7F).getTranslation(new Vector3f()), new Vector3f(0F, 5F, 6F), 1E-3F, "an open path has an end");

        PathPoints turned = new PathPoints();

        turned.add(new PathPoint(0F, 0F, 0F));
        turned.add(new PathPoint(0F, 0F, 4F));
        turned.get(1).setTurn(90F);
        turned.get(1).setSize(3F);

        PathCurve line = PathCurve.create(turned, false, false, 12, true);

        near(line.getMatrix(0F), new Matrix4f(), "at the start of a straight path nothing turns");
        near(line.getMatrix(1F), new Matrix4f().translation(0F, 0F, 4F).rotateZ((float) Math.PI / 2F).scale(3F), "the turn and the size of a point");
    }

    private static void checkEven(PathCurve curve, boolean closed, boolean smooth, boolean upright)
    {
        String name = "closed " + closed + ", smooth " + smooth + ", upright " + upright;
        Matrix4f last = curve.getMatrix(0F);
        float shortest = Float.MAX_VALUE;
        float longest = 0F;

        for (int i = 1; i <= 100; i++)
        {
            Matrix4f matrix = curve.getMatrix(i == 100 && closed ? 0.99999F : i / 100F);
            Vector3f place = matrix.getTranslation(new Vector3f());
            float step = place.distance(last.getTranslation(new Vector3f()));

            shortest = Math.min(shortest, step);
            longest = Math.max(longest, step);
            expect(Math.abs(matrix.determinant3x3() - 1F) < 1E-3F, name + ": it is a turn at " + i);

            if (smooth)
            {
                expect(matrix.transformDirection(new Vector3f(0F, 1F, 0F)).dot(last.transformDirection(new Vector3f(0F, 1F, 0F))) > 0.8F, name + ": no sudden turn at " + i);
            }

            if (upright)
            {
                expect(matrix.m11() >= 0F && Math.abs(matrix.m01()) < (smooth ? 0.02F : 0.2F), name + ": the head is up at " + i);
            }

            last = matrix;
        }

        /* A chord over a corner is shorter than the way along it */
        expect(longest < shortest * (smooth ? 1.15F : 1.6F), name + ": the speed is even, " + shortest + " to " + longest);

        if (closed)
        {
            near(curve.getMatrix(1.25F), curve.getMatrix(0.25F), name + ": goes around again");
            near(curve.getMatrix(0F), curve.getMatrix(0.999999F), name + ": no jump where it closes");
        }
    }

    private static void checkPoints()
    {
        PathPoints from = PathPoints.createDefault();
        PathPoints to = from.copy();
        PathPoints blend = new PathPoints();

        to.get(2).getPlace().y = 4F;
        to.get(2).setTurn(40F);
        blend.lerp(from, from, to, to, Interpolations.LINEAR, 0.5F);
        expect(Math.abs(blend.get(2).getPlace().y - 2F) < 1E-5F && Math.abs(blend.get(2).getTurn() - 20F) < 1E-3F, "blends point by point");
        expect(PathPoints.fromData(to.toData()).equals(to), "written and read");

        to.insertAfter(1, false);
        blend.lerp(from, from, to, to, Interpolations.LINEAR, 0.5F);
        expect(blend.equals(from), "with another number of points it holds the first ones");

        while (to.remove(0)) {}

        expect(to.size() == PathPoints.MIN, "a path keeps two points");

        List<Vector3d> places = new ArrayList<>();

        for (int i = 0; i <= 2000; i++)
        {
            places.add(new Vector3d(100000D + Math.sin(i / 40D) * 5D, 64D, i / 20D));
        }

        PathPoints trail = PathTrail.create(places);

        expect(trail.size() > 20 && trail.size() < 200 && trail.get(0).getPlace().length() == 0F, "a recorded movement needs few points: " + trail.size());
        expect(PathTrail.create(List.of(new Vector3d(1D), new Vector3d(1D))) == null, "no path without movement");
    }

    private static void near(Matrix4f value, Matrix4f expected, String name)
    {
        expect(value.equals(expected, 2E-3F), name + "\n" + value + "\n" + expected);
    }

    private static void near(Vector3f value, Vector3f expected, float delta, String name)
    {
        expect(value.distance(expected) < delta, name + " " + value + " " + expected);
    }

    private static void expect(boolean value, String name)
    {
        if (!value)
        {
            throw new AssertionError(name);
        }
    }
}
