import mchorse.bbs_mod.BBSSettings;

import mchorse.bbs_mod.forms.path.HandleKind;
import mchorse.bbs_mod.forms.path.PathHandles;
import java.util.Random;
import mchorse.bbs_mod.modifiers.constraint.ConstraintAxis;
import mchorse.bbs_mod.modifiers.constraint.ConstraintGoal;
import mchorse.bbs_mod.modifiers.constraint.ConstraintRequest;
import mchorse.bbs_mod.modifiers.constraint.CopyAxes;
import mchorse.bbs_mod.modifiers.constraint.CopyGoal;
import mchorse.bbs_mod.modifiers.constraint.CopyKind;
import mchorse.bbs_mod.modifiers.constraint.CopyMix;
import mchorse.bbs_mod.modifiers.constraint.LookAtGoal;
import mchorse.bbs_mod.modifiers.constraint.LookAtModifier;
import mchorse.bbs_mod.modifiers.constraint.LookAtWay;
import mchorse.bbs_mod.film.replays.runtime.ConstraintResolver;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.runtime.ActorHold;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.path.PathCurve;
import mchorse.bbs_mod.forms.path.PathCurveKind;
import mchorse.bbs_mod.forms.path.PathDrawStep;
import mchorse.bbs_mod.forms.path.PathHit;
import mchorse.bbs_mod.forms.path.PathMesh;
import mchorse.bbs_mod.forms.path.PathPoint;
import mchorse.bbs_mod.forms.path.PathPointTracks;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.forms.path.PathTrail;
import mchorse.bbs_mod.forms.path.PathView;
import mchorse.bbs_mod.forms.path.ValuePathPoint;
import mchorse.bbs_mod.forms.path.ValuePathPoints;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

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

        public PathForm path(int replay, String attachment)
        {
            return PathForm.find(this.path, attachment);
        }
    }

    public static void main(String[] args)
    {
        BBSSettings.recordingTransformOverlays = new ValueInt("recording_transform_overlays", 0);
        checkAnchors();
        checkCurve();
        checkPoints();
        checkShape();
        checkConstraints();
        System.out.println("Anchors and paths hold the actors where they have to.");
    }

    private static void checkAnchors()
    {
        Scene scene = new Scene();
        Matrix4f fallback = new Matrix4f().translation(9F, 9F, 9F);
        Matrix4f held = new Matrix4f(scene.place).mul(scene.hand);

        near(resolve(scene, new Anchor(), fallback), fallback, "nothing holds it");
        near(resolve(scene, new Anchor(0, "hand", false, false), fallback), held, "a bone");

        scene.path = new PathForm();
        near(resolve(scene, new Anchor(0, "", false, false), fallback), scene.place, "a path holds from where it starts, as any other form: a constraint goes along it");
    }

    private static Matrix4f resolve(Scene scene, Anchor anchor, Matrix4f fallback)
    {
        return AnchorResolver.resolve(scene, new ActorHold(anchor), fallback).matrix();
    }

    /** Every triangle of a tube and of a band has to look outside, or it is not seen. */
    private static void checkShape()
    {
        for (int i = 0; i < 48; i++)
        {
            PathForm form = new PathForm();

            expect(form.getMesh() == null, "no shape");
            form.width.set(0.05F);
            form.shape.set(i % 2 == 0 ? PathForm.SHAPE_TUBE : PathForm.SHAPE_BAND);
            form.closed.set(i / 2 % 2 == 1);
            form.curveKind.set(PathCurveKind.values()[i / 4 % PathCurveKind.values().length].id);
            form.upright.set(i / 12 % 2 == 1);
            form.smoothSides.set(i < 24);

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
                if (form.getCurveKind() != PathCurveKind.STRAIGHT && face.length() > 1E-6F)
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
            for (PathCurveKind kind : PathCurveKind.values())
            {
                for (boolean upright : new boolean[] {false, true})
                {
                    checkEven(PathCurve.create(points, closed, kind, 12, upright), closed, kind, upright);
                }
            }
        }

        checkThrough(points);

        PathCurve open = PathCurve.create(points, false, PathCurveKind.ATTRACTED, 12, true);

        near(open.getMatrix(0F).getTranslation(new Vector3f()), new Vector3f(), 1E-4F, "starts at the first point");
        near(open.getMatrix(1F).getTranslation(new Vector3f()), new Vector3f(0F, 5F, 6F), 1E-3F, "ends at the last point");
        near(open.getMatrix(7F).getTranslation(new Vector3f()), new Vector3f(0F, 5F, 6F), 1E-3F, "an open path has an end");

        PathPoints turned = new PathPoints();

        turned.add(new PathPoint(0F, 0F, 0F));
        turned.add(new PathPoint(0F, 0F, 4F));
        turned.get(1).setTurn(90F);
        turned.get(1).setSize(3F);

        PathCurve line = PathCurve.create(turned, false, PathCurveKind.STRAIGHT, 12, true);

        near(line.getMatrix(0F), new Matrix4f(), "at the start of a straight path nothing turns");
        near(line.getMatrix(1F), new Matrix4f().translation(0F, 0F, 4F).rotateZ((float) Math.PI / 2F).scale(3F), "the turn and the size of a point");
    }

    /** Every point is on the curve, with its turn and its size, and nothing breaks when two are in the same place. */
    private static void checkThrough(PathPoints points)
    {
        points.get(1).setTurn(30F);
        points.get(1).setSize(3F);

        for (int detail : new int[] {1, 5, 12})
        {
            for (boolean closed : new boolean[] {false, true})
            {
                PathCurve curve = PathCurve.create(points, closed, PathCurveKind.THROUGH, detail, true);

                for (int i = 0; i < points.size(); i++)
                {
                    PathPoint point = points.get(i);
                    Matrix4f matrix = curve.getMatrix(curve.getClosest(point.getPlace()));

                    near(matrix.getTranslation(new Vector3f()), point.getPlace(), 1E-3F, "a point is on the curve");
                    expect(Math.abs(matrix.getScale(new Vector3f()).y - point.getSize()) < 1E-2F, "the size of a point: " + i);
                }

                for (int i = 0; i <= 200; i++)
                {
                    float size = curve.getMatrix(i / 200F).getScale(new Vector3f()).y;

                    expect(size > 0.99F && size < 3.01F, "no size goes past the ones of the points: " + size);
                }
            }
        }

        points.get(1).setTurn(0F);
        points.get(1).setSize(1F);

        PathPoints together = new PathPoints();

        for (float x : new float[] {0F, 0F, 2F, 2F, 2F, 5F, 5F})
        {
            together.add(new PathPoint(x, 0F, x));
        }

        for (boolean closed : new boolean[] {false, true})
        {
            for (int i = 0; i <= 100; i++)
            {
                Matrix4f matrix = PathCurve.create(together, closed, PathCurveKind.THROUGH, 12, true).getMatrix(i / 100F);

                expect(matrix.isFinite() && Math.abs(matrix.determinant3x3() - 1F) < 1E-3F, "points that are together");
            }
        }

        PathForm form = new PathForm();

        expect(form.getCurveKind() == PathCurveKind.THROUGH, "the curve of a new path");
        form.curveKind.set(PathCurveKind.ATTRACTED.id);

        PathCurve attracted = form.getCurve();

        form.curveKind.set(PathCurveKind.STRAIGHT.id);
        expect(form.getCurve() != attracted, "another kind makes the curve again");
        expect(PathCurveKind.of("something else") == PathCurveKind.THROUGH, "a kind that is not known");
    }

    private static void checkEven(PathCurve curve, boolean closed, PathCurveKind kind, boolean upright)
    {
        boolean smooth = kind != PathCurveKind.STRAIGHT;
        String name = "closed " + closed + ", " + kind + ", upright " + upright;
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
                /* Between two samples it leans a bit, more where the curve is tighter */
                float lean = kind == PathCurveKind.STRAIGHT ? 0.2F : kind == PathCurveKind.THROUGH || kind == PathCurveKind.BEZIER ? 0.03F : 0.02F;

                expect(matrix.m11() >= 0F && Math.abs(matrix.m01()) < lean, name + ": the head is up at " + i);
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

    @SuppressWarnings("unchecked")
    private static void checkPoints()
    {
        PathForm form = new PathForm();
        ValuePathPoints points = form.points;
        PathPoints start = points.get();

        expect(start.equals(PathPoints.createDefault()) && points.isDefault() && getIds(points).equals("p1 p2 p3 p4"), "the points of a new path");
        expect(FormUtils.collectPropertyPaths(form).containsAll(List.of("points/p1/point", "points/p4/point")), "each point has a track");

        /* A track moves its point and nothing else */
        FormProperties properties = new FormProperties("properties");
        KeyframeChannel<Transform> channel = properties.getOrCreate(form, PathPointTracks.getTrack("", "p3"));
        Transform moved = start.get(2).transform.copy();

        moved.translate.y = 4F;
        moved.rotate.z = (float) Math.toRadians(40F);
        channel.insert(0F, start.get(2).transform.copy(), false);
        channel.insert(10F, moved, false);

        PathCurve still = form.getCurve();

        properties.applyProperties(form, 5F);
        expect(Math.abs(form.getPoints().get(2).getPlace().y - 2F) < 1E-5F && Math.abs(form.getPoints().get(2).getTurn() - 20F) < 1E-3F, "its keyframes move a point");
        expect(form.getPoints().get(1).equals(start.get(1)) && form.getCurve() != still && form.getCurve() == form.getCurve(), "the others stay, and the curve is made again once");
        expect(points.getPoint("p3").point.getOriginalValue().equals(start.get(2).transform), "the form keeps its own");

        /* Its id is what it is known by, wherever it is */
        expect("p5".equals(points.insert(1, start.createAfter(0, false))) && getIds(points).equals("p1 p5 p2 p3 p4"), "a point in the middle");
        expect(points.get().get(1).getPlace().equals(new Vector3f(0.75F, 0F, 1F), 1E-5F), "between the two next to it");
        points.reverse();
        properties.applyProperties(form, 10F);
        expect(getIds(points).equals("p4 p3 p2 p5 p1") && form.getPoints().get(1).getPlace().y == 4F, "turned around, the track still moves its point");

        checkEvenSize();
        checkDrawing();
        checkHandles();

        PathForm read = new PathForm();

        read.points.copy(points);

        expect(getIds(read.points).equals(getIds(points)) && read.points.equals(points), "written and read in the same order");

        /* An undo puts back the points, and the ones that were there are the same */
        ValuePathPoint kept = points.getPoint("p2");
        BaseType before = points.toData();

        expect(points.remove("p5") && !points.remove("p5"), "removes a point");
        points.fromData(before);
        expect(getIds(points).equals("p4 p3 p2 p5 p1") && points.getPoint("p2") == kept, "undone");

        /* All the tracks are listed, unless they are many: then the ones with keyframes and the one that is asked for */
        Predicate<String> used = (path) -> path.equals("points/p9/point");

        expect(!points.isPaged() && FormUtils.collectPropertyPaths(form, used).stream().filter((path) -> path.startsWith("points/")).count() == 5, "all the tracks of a few points");

        while (points.insert(points.getList().size(), new PathPoint()) != null) {}

        points.setListed("p20");
        expect(points.getList().size() == PathPoints.MAX && points.isPaged() && FormUtils.collectPropertyPaths(form, used).stream().filter((path) -> path.startsWith("points/")).sorted().toList().equals(List.of("points/p20/point", "points/p9/point")), "the tracks in use of many points");
        expect(points.remove("p20") && points.getListed() == points.getList().get(0), "the first one when the one asked for is gone");

        while (points.remove(points.getList().get(0).getId())) {}

        expect(points.getList().size() == PathPoints.MIN, "a path keeps two points");

        /* The first paths were saved without ids */
        ListType old = new ListType();

        for (PathPoint point : start.getList())
        {
            old.add(point.toData());
        }

        points.fromData(old);
        expect(points.get().equals(start) && getIds(points).equals("p1 p2 p3 p4"), "a path saved before");

        expect("0/point_p3".equals(PathPointTracks.getTrackBone("0/points/p3/point")) && "point_p3".equals(PathPointTracks.getTrackBone("points/p3/point"))
            && PathPointTracks.getTrackBone("points") == null && PathPointTracks.getTrackBone("0/transform") == null, "the bone of a track");
        expect("p3".equals(PathPointTracks.getPoint("point_p3")) && PathPointTracks.getPoint("head") == null, "the point of a bone");

        List<Vector3d> places = new ArrayList<>();

        for (int i = 0; i <= 2000; i++)
        {
            places.add(new Vector3d(100000D + Math.sin(i / 40D) * 5D, 64D, i / 20D));
        }

        PathPoints trail = PathTrail.create(places);

        expect(trail.size() > 20 && trail.size() < 200 && trail.get(0).getPlace().length() == 0F, "a recorded movement needs few points: " + trail.size());
        expect(PathTrail.create(List.of(new Vector3d(1D), new Vector3d(1D))) == null, "no path without movement");
    }

    /** Draws a path as it is done in a view: what is under the pointer, what a click does there and where its point goes. */
    private static void checkDrawing()
    {
        Matrix4f camera = new Matrix4f().perspective(1.2F, 1.5F, 0.05F, 500F).lookAt(1F, 9F, 14F, 1F, 0F, 0F, 0F, 1F, 0F);
        PathView view = new PathView(camera.mul(new Matrix4f().translation(1F, 0.5F, -2F).rotateY(0.4F).scale(1.5F)), 100F, 50F, 600F, 400F);
        PathForm form = new PathForm();
        ValuePathPoints points = form.points;

        /* From the screen and back, as far as another place */
        Vector3f there = view.getPlace(250F, 170F, new Vector3f(1F, 2F, 3F));

        expect(view.project(there).distance(250F, 170F) < 1E-2F && Math.abs(view.getDepth(there) - view.getDepth(new Vector3f(1F, 2F, 3F))) < 1E-3F, "a place under the pointer");
        expect(view.project(new Vector3f(0F, 40F, 60F)) == null && view.getPlace(250F, 170F, new Vector3f(0F, 40F, 60F)) == null, "behind the camera");

        /* A new form starts again, and its second click is the other end */
        String picked = click(view, form, "p1", 200F, 300F, PathDrawStep.Kind.START);

        expect(points.getList().size() == 2 && points.get().get(0).equals(points.get().get(1)), "a path that was started");
        picked = click(view, form, picked, 300F, 200F, PathDrawStep.Kind.END);
        picked = click(view, form, picked, 400F, 300F, PathDrawStep.Kind.ADD);
        points.getPoint(picked).point.setDirect(size(points.getPoint(picked).get(), 3F));
        picked = click(view, form, picked, 500F, 200F, PathDrawStep.Kind.ADD);
        expect(getIds(points).equals("p1 p2 p3 p4") && picked.equals("p4") && points.get().get(3).getSize() == 3F, "points at the end, as big as the last one");
        picked = click(view, form, "p1", 150F, 150F, PathDrawStep.Kind.ADD);
        expect(getIds(points).equals("p5 p1 p2 p3 p4") && picked.equals("p5"), "a point at the start, when the first one is picked");

        for (int i = 0; i < 5; i++)
        {
            PathHit hit = hit(view, form, view.project(points.get().get(i).getPlace()));

            expect(hit != null && hit.point() == i, "a point under the pointer: " + i);
        }

        /* Each kind of curve knows between which points a place of it is */
        for (PathCurveKind kind : PathCurveKind.values())
        {
            for (boolean closed : new boolean[] {false, true})
            {
                form.curveKind.set(kind.id);
                form.closed.set(closed);

                PathCurve curve = form.getCurve();

                for (int i = 0; i < curve.getSize() - 1; i++)
                {
                    float mark = curve.getMark(i);

                    expect(mark <= curve.getMark(i + 1) && mark >= -0.5F && mark <= (closed ? 5F : 4F), "the marks go on: " + kind + " " + mark);

                    if (kind != PathCurveKind.ATTRACTED && mark >= 0F && (closed || mark < 4F))
                    {
                        int from = Math.min((int) mark, 4);
                        Vector3f start = points.get().get(from).getPlace();
                        Vector3f end = points.get().get((from + 1) % 5).getPlace();

                        expect(kind == PathCurveKind.THROUGH || kind == PathCurveKind.BEZIER || new Vector3f(start).lerp(end, mark - from).distance(curve.getPoint(i)) < 1E-2F, "the place of a mark on a straight curve");
                    }
                }

                /* The middle of each piece, seen from the curve itself */
                for (int piece = 0; piece < (closed ? 5 : 4); piece++)
                {
                    PathHit hit = new PathHit(-1, piece + 0.5F, new Vector3f(9F));
                    PathDrawStep step = PathDrawStep.get(form.getPoints(), closed, false, 0, hit, true);

                    expect(step.kind() == PathDrawStep.Kind.INSERT && step.index() == piece + 1, "where a point is inserted");
                    expect(step.preview(form.getPoints(), hit.place()).get(piece + 1).getPlace().equals(hit.place()), "a preview of it");
                }
            }
        }

        form.curveKind.set(PathCurveKind.THROUGH.id);
        expect(PathDrawStep.get(form.getPoints(), true, false, 4, null, false).kind() == PathDrawStep.Kind.NONE, "a closed path has no ends");
        expect(PathDrawStep.get(form.getPoints(), true, false, 4, new PathHit(-1, -0.25F, new Vector3f()), true).index() == 5, "between the last one and the first one");
        form.closed.set(false);

        /* On the line, only with the key that changes it */
        Vector3f middle = form.getCurve().getPoint(18);
        PathHit hit = hit(view, form, view.project(middle));

        expect(hit != null && !hit.isPoint() && hit.place().distance(middle) < 0.02F && Math.abs(hit.mark() - 1.5F) < 0.05F, "a place of the curve: " + hit);
        expect(PathDrawStep.get(form.getPoints(), false, false, 4, hit, false).kind() == PathDrawStep.Kind.ADD, "a click over the line goes on with the path");
        PathDrawStep.get(form.getPoints(), false, false, 4, hit, true).apply(points, hit.place(), form.getCurveKind(), form.closed.get());
        expect(getIds(points).equals("p5 p1 p6 p2 p3 p4"), "inserted: " + getIds(points));

        hit = new PathHit(0, 0F, new Vector3f());
        expect(PathDrawStep.get(form.getPoints(), false, false, 5, hit, false).kind() == PathDrawStep.Kind.CLOSE, "from the last one to the first one");
        expect(PathDrawStep.get(form.getPoints(), false, false, 3, hit, false).kind() == PathDrawStep.Kind.PICK, "picks a point");
        expect("p1".equals(PathDrawStep.get(form.getPoints(), false, false, 5, hit, true).apply(points, null, form.getCurveKind(), form.closed.get())) && getIds(points).equals("p1 p6 p2 p3 p4"), "removed");

        while (points.remove(points.getList().get(0).getId())) {}

        expect(PathDrawStep.get(form.getPoints(), false, false, 1, hit, true).kind() == PathDrawStep.Kind.NONE, "two points always stay");
        expect(PathDrawStep.get(form.getPoints(), false, false, 1, hit, false).kind() == PathDrawStep.Kind.PICK, "two points do not close");
    }

    private static Transform size(PathPoint point, float size)
    {
        point.setSize(size);

        return point.transform;
    }

    private static PathHit hit(PathView view, PathForm form, Vector2f pointer)
    {
        return PathHit.find(view, form.getPoints().getList(), form.getCurve(), pointer.x, pointer.y);
    }

    private static String click(PathView view, PathForm form, String picked, float x, float y, PathDrawStep.Kind kind)
    {
        PathDrawStep step = PathDrawStep.get(form.getPoints(), false, form.points.isDefault(), form.points.indexOf(picked), hit(view, form, new Vector2f(x, y)), false);

        expect(step.kind() == kind && step.isNew(), "the click: " + step + " " + kind);

        String id = step.apply(form.points, view.getPlace(x, y, form.getPoints().get(step.getFrom()).getPlace()), form.getCurveKind(), form.closed.get());

        expect(view.project(form.points.getPoint(id).get().getPlace()).distance(x, y) < 0.05F, "the point is where the click was");

        return id;
    }

    /** One axis is dragged, from the size it had at the start or from the one it has now, bigger and smaller. */
    private static void checkEvenSize()
    {
        for (int axis = 0; axis < 3; axis++)
        {
            for (boolean live : new boolean[] {false, true})
            {
                double now = 1D;

                for (double size : new double[] {1.5D, 1.5D, 2D, 1.2D, 0.6D, 0.6D, 0.9D, 3D})
                {
                    double other = live ? now : 1D;

                    now = PathPoint.getEvenSize(1D, now, axis == 0 ? size : other, axis == 1 ? size : other, axis == 2 ? size : other);
                    expect(now == size, "the size of a dragged point: " + now + " " + size);
                }

                expect(PathPoint.getEvenSize(1D, now, 1D, 1D, 1D) == 1D, "the drag is cancelled");
            }
        }

        expect(PathPoint.getEvenSize(1D, 1D, 2D, 2D, 1D) == 2D && PathPoint.getEvenSize(1D, 1D, -1D, 1D, 1D) == 0D, "two axes, and less than nothing");
    }

    private static String getIds(ValuePathPoints points)
    {
        return String.join(" ", points.getList().stream().map(ValuePathPoint::getId).toList());
    }

    private static void near(Matrix4f value, Matrix4f expected, String name)
    {
        expect(value.equals(expected, 2E-3F), name + "\n" + value + "\n" + expected);
    }

    private static void near(Vector3f value, Vector3f expected, float delta, String name)
    {
        expect(value.distance(expected) < delta, name + " " + value + " " + expected);
    }

    /** Some actors that stand somewhere, without bones, each with what holds it. */
    private static final class Actors implements AnchorResolver.Source
    {
        private final List<AnchorResolver.Node> nodes = new ArrayList<>();
        private final Matrix4f view = new Matrix4f();

        private Actors add(float x, float y, float z, Anchor anchor, ConstraintRequest... constraints)
        {
            this.nodes.add(new AnchorResolver.Node(new Matrix4f(this.view).translate(x, y, z), new ActorHold(anchor, List.of(constraints))));

            return this;
        }

        private Matrix4f resolve(int actor)
        {
            AnchorResolver.Node node = this.node(actor);

            return new Matrix4f(this.view).invert().mul(AnchorResolver.resolve(this, node.hold(), node.matrix()).matrix());
        }

        public AnchorResolver.Node node(int replay)
        {
            return replay < this.nodes.size() ? this.nodes.get(replay) : null;
        }

        public Matrix4f attachment(int replay, String path)
        {
            return path.isEmpty() ? new Matrix4f() : null;
        }

        public Matrix4f worldToRender(Matrix4f basis, Vector3d position)
        {
            return new Matrix4f(this.view).mul(AnchorResolver.Source.super.worldToRender(basis, position));
        }
    }

    private static ConstraintRequest request(int actor, String member, float influence, ConstraintGoal goal)
    {
        return new ConstraintRequest(new LookAtModifier(), actor, member, influence, goal instanceof CopyGoal copy && copy.kind() == CopyKind.LOCATION, goal);
    }

    private static ConstraintRequest look(int actor)
    {
        return request(actor, "", 1F, new LookAtGoal(LookAtWay.UP, false, ConstraintAxis.Z, ConstraintAxis.Y, ConstraintAxis.Y, 180F, new Vector3f(), null));
    }

    private static CopyGoal copy(CopyKind kind, CopyAxes axes, Vector3f offset)
    {
        return new CopyGoal(kind, CopyMix.REPLACE, false, false, axes, new CopyAxes(false, false, false), offset, false);
    }

    private static ConstraintRequest place(int actor, float influence)
    {
        return request(actor, "", influence, copy(CopyKind.LOCATION, new CopyAxes(true, true, true), new Vector3f()));
    }

    /** What the constraints between actors give, also where the matrices are turned with the view of a first person. */
    private static void checkConstraints()
    {
        Anchor none = new Anchor();

        for (Matrix4f view : List.of(new Matrix4f(), new Matrix4f().rotateX(0.4F).rotateY(1.1F)))
        {
            Actors scene = new Actors();

            scene.view.set(view);
            /* Two that look at each other, one that follows the first and one that is anchored to it */
            scene.add(0F, 0F, 0F, none, look(1)).add(5F, 5F, 0F, none, look(0)).add(0F, 0F, 9F, none, place(1, 1F)).add(0F, 0F, 9F, new Anchor(0, "", false, false));

            Vector3f way = new Vector3f(1F, 1F, 0F).normalize();

            expect(scene.resolve(0).transformDirection(new Vector3f(0F, 0F, 1F)).distance(way) < 1E-4F, "looks at it");
            expect(scene.resolve(1).transformDirection(new Vector3f(0F, 0F, 1F)).distance(way.negate()) < 1E-4F, "is looked back at");
            expect(scene.resolve(2).equals(new Matrix4f().translation(5F, 5F, 0F), 1E-4F), "takes its place and not its turn");
            expect(scene.resolve(3).equals(scene.resolve(0), 1E-4F), "what is anchored turns with it");

            /* One axis, half of it and what keeps it where it is */
            scene.add(1F, 2F, 3F, none, request(1, "", 0.5F, copy(CopyKind.LOCATION, new CopyAxes(true, false, false), new Vector3f())));
            expect(scene.resolve(4).getTranslation(new Vector3f()).distance(3F, 2F, 3F) < 1E-4F, "half of one axis");

            for (CopyKind kind : CopyKind.values())
            {
                Vector3f offset = new Vector3f();
                ConstraintRequest kept = request(0, "", 1F, copy(kind, new CopyAxes(true, true, true), offset));
                AnchorResolver.Node own = new AnchorResolver.Node(new Matrix4f(view).translate(-2F, 1F, 4F).rotateY(0.6F), new ActorHold(none, List.of(kept)));

                offset.set(ConstraintResolver.findKept(scene, own.hold(), own.matrix(), 9, kept.source().instanceId.get()));
                expect(AnchorResolver.resolve(scene, own.hold(), own.matrix()).matrix().equals(own.matrix(), 1E-4F), "keeps where it is: " + kind);
            }

            /* What cannot be followed does nothing: nobody, itself through an anchor, a bone that is not there */
            Actors loop = new Actors();
            ConstraintRequest nobody = place(7, 1F);

            loop.view.set(view);
            loop.add(1F, 0F, 0F, none, place(1, 1F)).add(3F, 0F, 0F, new Anchor(0, "", false, false));
            loop.add(6F, 0F, 0F, none, nobody).add(8F, 0F, 0F, none, request(1, "bone", 1F, copy(CopyKind.LOCATION, new CopyAxes(true, true, true), new Vector3f())));
            expect(loop.resolve(0).getTranslation(new Vector3f()).distance(1F, 0F, 0F) < 1E-4F && loop.resolve(1).equals(loop.resolve(0), 1E-4F), "a loop does nothing");
            expect(loop.resolve(2).getTranslation(new Vector3f()).distance(6F, 0F, 0F) < 1E-4F, "nobody does nothing");
            expect(loop.resolve(3).getTranslation(new Vector3f()).distance(8F, 0F, 0F) < 1E-4F, "no bone does nothing");
            expect(ConstraintResolver.check(loop, loop.node(0).hold(), loop.node(0).hold().constraints().get(0).source()) == AnchorResolver.Status.CYCLE, "a loop is told");
            expect(ConstraintResolver.check(loop, loop.node(2).hold(), nobody.source()) == AnchorResolver.Status.MISSING_ACTOR, "nobody is told");
        }
    }

    private static float getGap(PathCurve a, PathCurve b)
    {
        float worst = 0F;

        for (int i = 0; i <= 200; i++)
        {
            worst = Math.max(worst, a.getMatrix(i / 200F).getTranslation(new Vector3f()).distance(b.getMatrix(i / 200F).getTranslation(new Vector3f())));
        }

        return worst;
    }

    /** The same wherever each one starts: a closed path that is straight does between its last point and the first one. */
    private static float getFarthest(PathCurve a, PathCurve b)
    {
        float worst = 0F;

        for (int i = 0; i <= 200; i++)
        {
            Vector3f place = a.getMatrix(i / 200F).getTranslation(new Vector3f());

            worst = Math.max(worst, place.distance(b.getMatrix(b.getClosest(place)).getTranslation(new Vector3f())));
        }

        return worst;
    }

    private static PathPoints createPoints(Random random, int size)
    {
        PathPoints points = new PathPoints();

        for (int i = 0; i < size; i++)
        {
            PathPoint point = new PathPoint(random.nextFloat() * 9F, random.nextFloat() * 4F, random.nextFloat() * 9F);

            point.setTurn(random.nextFloat() * 90F);
            point.setSize(0.5F + random.nextFloat());
            points.add(point);
        }

        return points;
    }

    private static PathPoints copy(PathPoints points)
    {
        PathPoints copy = new PathPoints();

        points.getList().forEach((point) -> copy.add(point.copy()));

        return copy;
    }

    /** The Bezier curve starts as the one there was, and a point more in the middle of it changes nothing. */
    private static void checkHandles()
    {
        Random random = new Random(8);

        for (int n = 0; n < 60; n++)
        {
            boolean closed = n % 2 == 0;
            PathPoints points = createPoints(random, 2 + n % 6);

            if (n % 10 == 9)
            {
                /* Two of them in the same place */
                points.get(1).getPlace().set(points.get(0).getPlace());
            }

            for (PathCurveKind from : List.of(PathCurveKind.THROUGH, PathCurveKind.STRAIGHT))
            {
                PathPoints kept = copy(points);

                PathHandles.keepShape(kept, from);

                PathCurve before = PathCurve.create(points, closed, from, 64, true);
                PathCurve after = PathCurve.create(kept, closed, PathCurveKind.BEZIER, 64, true);

                /* The closest sample is up to half a step away */
                float gap = from == PathCurveKind.STRAIGHT ? Math.max(getFarthest(before, after), getFarthest(after, before)) : getGap(before, after);

                expect(gap < (from == PathCurveKind.STRAIGHT ? 0.15F : 2E-3F), "it keeps the shape of " + from + " with " + points.size() + ": " + gap);

                /* Two points that are together have two turns in one place */
                for (int i = 0; from == PathCurveKind.THROUGH && n % 10 != 9 && i <= 20; i++)
                {
                    expect(Math.abs(before.getSize(i / 20F) - after.getSize(i / 20F)) < 1E-2F && Math.abs(before.getRoll(i / 20F) - after.getRoll(i / 20F)) < 0.5F, "and the size and the turn");
                }
            }

            /* Any kind of handles, and then a point in any place */
            for (int i = 0; i < points.size(); i++)
            {
                PathHandles.change(points, i, closed, HandleKind.values()[random.nextInt(4)]);

                if (random.nextBoolean())
                {
                    PathHandles.move(points, i, closed, PathHandles.Side.values()[random.nextInt(2)], new Vector3f(random.nextFloat() * 4F - 2F, random.nextFloat(), random.nextFloat() * 4F - 2F));
                }

                Vector3f in = PathHandles.get(points, i, closed, PathHandles.Side.BEFORE);
                Vector3f out = PathHandles.get(points, i, closed, PathHandles.Side.AFTER);

                expect(points.get(i).handles != HandleKind.ALIGNED || in.length() < 1E-4F || out.length() < 1E-4F || in.normalize().dot(out.normalize()) < -0.9999F, "aligned handles make no corner");
            }

            PathForm form = new PathForm();

            form.points.set(copy(points));
            form.closed.set(closed);
            form.curveKind.set(PathCurveKind.BEZIER.id);

            PathCurve whole = PathCurve.create(points, closed, PathCurveKind.BEZIER, 400, true);
            int piece = random.nextInt(closed ? points.size() : points.size() - 1);
            String added = form.points.split(piece, 0.1F + random.nextFloat() * 0.8F, closed);

            expect(form.points.indexOf(added) == piece + 1, "the new point goes after the start of its piece");
            expect(getGap(whole, PathCurve.create(form.points.get(), closed, PathCurveKind.BEZIER, 400, true)) < 0.02F, "a point more keeps the shape: "
                + getGap(whole, PathCurve.create(form.points.get(), closed, PathCurveKind.BEZIER, 400, true)));

            /* Saved, and turned around twice */
            PathForm read = new PathForm();

            read.points.fromData(form.points.toData());
            expect(read.points.get().equals(form.points.get()), "the handles are saved");
            read.points.reverse();

            PathCurve turned = PathCurve.create(read.points.get(), false, PathCurveKind.BEZIER, 64, true);
            PathCurve open = PathCurve.create(form.points.get(), false, PathCurveKind.BEZIER, 64, true);

            expect(turned.getMatrix(0.3F).getTranslation(new Vector3f()).distance(open.getMatrix(0.7F).getTranslation(new Vector3f())) < 2E-3F, "turned around it is the same curve");
            read.points.reverse();
            expect(read.points.get().equals(form.points.get()), "and turned around again the same path");
        }

        PathForm form = new PathForm();

        expect(!form.points.toData().toString().contains("handles"), "a path without handles is saved as before");
        form.curveKind.set(PathCurveKind.BEZIER.id);

        PathCurve curve = form.getCurve();

        form.points.editHandles((points) -> PathHandles.move(points, 1, false, PathHandles.Side.AFTER, new Vector3f(0F, 2F, 0F)));
        expect(form.getCurve() != curve && form.points.getList().get(1).getHandles() == HandleKind.ALIGNED, "a handle that is moved makes the curve again");
        form.points.editHandles((points) -> PathHandles.keepShape(points, PathCurveKind.STRAIGHT));
        expect(form.points.getList().get(1).getHandles() == HandleKind.ALIGNED, "and the handles somebody gave stay when the curve changes");
        expect("p1".equals(PathPointTracks.getHandlePoint("handle_in_p1")) && PathPointTracks.getHandleSide("handle_out_p1") == PathHandles.Side.AFTER
            && PathPointTracks.getHandleSide("point_p1") == null && PathPointTracks.getPoint("handle_in_p1") == null, "the names of the handles");
    }

    private static void expect(boolean value, String name)
    {
        if (!value)
        {
            throw new AssertionError(name);
        }
    }
}
