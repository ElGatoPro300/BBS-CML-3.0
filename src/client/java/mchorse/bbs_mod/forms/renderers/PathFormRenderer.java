package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.cubic.render.ScreenMarks;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.path.PathCurve;
import mchorse.bbs_mod.forms.path.PathCurveKind;
import mchorse.bbs_mod.forms.path.PathHandles;
import mchorse.bbs_mod.forms.path.PathMesh;
import mchorse.bbs_mod.forms.path.PathPoint;
import mchorse.bbs_mod.forms.path.PathPointTracks;
import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.forms.path.ValuePathPoint;
import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.VaoPass;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.settings.values.ui.ValueDebugElement;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Only the shape of a path is seen in a film: its curve and its points are drawn while editing. */
public class PathFormRenderer extends FormRenderer<PathForm>
{
    private static final ValueDebugElement POINT = new ValueDebugElement("point", true, Colors.WHITE, 4F, 0F, 10F, ValueDebugElement.SHAPE_DIAMOND, true);
    private static final ValueDebugElement FIRST = new ValueDebugElement("first", true, Colors.GREEN, 5F, 0F, 10F, ValueDebugElement.SHAPE_SPHERE, true);
    private static final ValueDebugElement HANDLE = new ValueDebugElement("handle", true, Colors.ORANGE, 3.5F, 0F, 10F, ValueDebugElement.SHAPE_SPHERE, true);
    private static final float HANDLE_WIDTH = 1.5F;
    private static final float LIMIT = 0.2F;
    private static final float CURVE_WIDTH = 2F;
    private static final float HULL_WIDTH = 1F;
    private static final float HULL_DASH = 0.15F;
    private static final int HULL_COLOR = 0x9a9a9a;
    private static final float PICK_SIZE = 9F;

    private final PathShapeRenderer shape;

    public PathFormRenderer(PathForm form)
    {
        super(form);

        this.shape = new PathShapeRenderer(form);
    }

    @Override
    public int faceCount()
    {
        PathMesh mesh = this.form.getMesh();

        return mesh == null ? 0 : mesh.getTriangles() / 2;
    }

    @Override
    public int averageColor()
    {
        return this.form.hasShape() ? AverageColors.texture(this.shape.getTexture(), this.form.color.get()) : -1;
    }

    @Override
    protected void measureShape(String bone, Matrix4f root, List<GeometryPiece.Part> out)
    {
        PathMesh mesh = this.form.getMesh();

        if (mesh != null)
        {
            DrawnParts.add(out, bone, PathShapeRenderer.getBounds(mesh), root);
        }
    }

    /** The curve from above. */
    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        PathCurve curve = this.form.getCurve();
        Vector3f min = new Vector3f(Float.MAX_VALUE);
        Vector3f max = new Vector3f(-Float.MAX_VALUE);

        for (int i = 0; i < curve.getSize(); i++)
        {
            min.min(curve.getPoint(i));
            max.max(curve.getPoint(i));
        }

        float margin = Math.min(x2 - x1, y2 - y1) * 0.2F;
        float scale = Math.min((x2 - x1 - margin * 2F) / Math.max(0.01F, max.x - min.x), (y2 - y1 - margin * 2F) / Math.max(0.01F, max.z - min.z));
        float x = (x1 + x2) / 2F - (min.x + max.x) / 2F * scale;
        float y = (y1 + y2) / 2F + (min.z + max.z) / 2F * scale;
        int steps = Math.max(8, (y2 - y1) * 2);

        for (int i = 0; i <= steps; i++)
        {
            Vector3f place = curve.getMatrix(i / (float) steps * 0.9999F).getTranslation(new Vector3f());
            float px = x + place.x * scale;
            float py = y - place.z * scale;

            context.batcher.box(px - 1F, py - 1F, px + 1F, py + 1F, Colors.A100 | BBSSettings.primaryColor.get());
        }
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        PathMesh mesh = this.form.getMesh();

        if (mesh != null)
        {
            boolean shading = this.form.shading.get();

            this.shape.render(context, mesh, this.getShader(context, VaoPass.getProgram(context, shading), VaoPass.getPicker(shading)));
        }

        this.renderMarks(context);
    }

    private void renderMarks(FormRenderingContext context)
    {
        /* It is a tool: not for the game, nor for a video */
        if (context.isPicking() || context.ui && !context.modelRenderer || context.maskPass || UIScreen.getCurrentMenu() == null || !UIBaseMenu.shouldRenderAxes()
            || BBSRendering.isIrisShadowPass() || BBSModClient.getVideoRecorder().isRecording())
        {
            return;
        }

        this.draw(context.stack, (marks) ->
        {
            List<PathPoint> points = this.form.getPoints().getList();

            if (this.form.getCurveKind() == PathCurveKind.ATTRACTED)
            {
                for (int i = 0; i < points.size() - 1 + (this.form.closed.get() ? 1 : 0); i++)
                {
                    marks.dashes(points.get(i).getPlace(), points.get((i + 1) % points.size()).getPlace(), HULL_WIDTH, HULL_DASH, HULL_COLOR);
                }
            }

            marks.lines(this.getLine(), CURVE_WIDTH, BBSSettings.primaryColor.get());

            for (int i = 0; i < points.size(); i++)
            {
                marks.mark(i == 0 ? FIRST : POINT, points.get(i).getPlace());
            }

            /* All of them at once would cover the curve */
            this.forHandles((side, place) ->
            {
                marks.lines(List.of(points.get(this.form.points.indexOf(this.form.editedPoint)).getPlace(), place), HANDLE_WIDTH, Colors.ORANGE);
                marks.mark(HANDLE, place);
            });
        });
    }

    @Override
    protected void updateStencilMap(FormRenderingContext context)
    {
        if (this.form.getMesh() != null)
        {
            super.updateStencilMap(context);
        }

        this.draw(context.stack, (marks) ->
        {
            List<PathPoint> points = this.form.getPoints().getList();
            List<ValuePathPoint> values = this.form.points.getList();

            /* Replays are picked by any part of them, and only a point can be picked of the current one */
            if (!context.stencilMap.increment)
            {
                for (Vector3f place : this.getLine())
                {
                    marks.pick(place, PICK_SIZE, context.stencilMap.objectIndex);
                }
            }

            for (int i = 0; i < points.size(); i++)
            {
                marks.pick(points.get(i).getPlace(), PICK_SIZE, context.stencilMap.objectIndex);
                context.stencilMap.addPicking(this.form, PathPointTracks.getBone(values.get(i).getId()));
            }

            this.forHandles((side, place) ->
            {
                marks.pick(place, PICK_SIZE, context.stencilMap.objectIndex);
                context.stencilMap.addPicking(this.form, PathPointTracks.getHandleBone(this.form.editedPoint, side));
            });
        });
    }

    /** The handles of the point that is edited, with their places in the path. */
    private void forHandles(BiConsumer<PathHandles.Side, Vector3f> consumer)
    {
        PathPoints points = this.form.getPoints();
        int index = this.form.editedPoint.isEmpty() || this.form.getCurveKind() != PathCurveKind.BEZIER ? -1 : this.form.points.indexOf(this.form.editedPoint);

        for (PathHandles.Side side : PathHandles.Side.values())
        {
            if (index >= 0 && PathHandles.exists(points.size(), index, this.form.closed.get(), side))
            {
                consumer.accept(side, PathHandles.get(points, index, this.form.closed.get(), side).add(points.get(index).getPlace()));
            }
        }
    }

    private List<Vector3f> getLine()
    {
        PathCurve curve = this.form.getCurve();
        List<Vector3f> line = new ArrayList<>();

        for (int i = 0; i < curve.getSize(); i++)
        {
            line.add(curve.getPoint(i));
        }

        return line;
    }

    /** Draws over everything else, so that a point behind something can still be moved. */
    private void draw(MatrixStack stack, Consumer<ScreenMarks> drawing)
    {
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        drawing.accept(new ScreenMarks(builder, stack, LIMIT, 1F, BBSSettings.ikDebug != null && BBSSettings.ikDebug.outline.get()));

        BuiltBuffer built = builder.endNullable();

        if (built == null)
        {
            return;
        }

        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferRenderer.drawWithGlobalProgram(built);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    /** Each point has a place as the bones of a model do, turned as the curve is there. */
    @Override
    public void collectMatrices(IEntity entity, MatrixStack stack, MatrixCache matrices, String prefix, float transition)
    {
        super.collectMatrices(entity, stack, matrices, prefix, transition);

        PathCurve curve = this.form.getCurve();
        List<PathPoint> points = this.form.getPoints().getList();
        List<ValuePathPoint> values = this.form.points.getList();

        stack.push();
        this.applyTransforms(stack, false, transition);

        Matrix4f base = new Matrix4f(stack.peek().getPositionMatrix());

        stack.pop();

        for (int i = 0; i < points.size(); i++)
        {
            PathPoint point = points.get(i);
            Matrix4f origin = new Matrix4f(base).translate(point.getPlace());

            matrices.put(StringUtils.combinePaths(prefix, PathPointTracks.getBone(values.get(i).getId())), new Matrix4f(origin).mul(curve.getTurn(point)), origin);
        }

        this.forHandles((side, place) ->
        {
            Matrix4f origin = new Matrix4f(base).translate(place);

            matrices.put(StringUtils.combinePaths(prefix, PathPointTracks.getHandleBone(this.form.editedPoint, side)), origin, origin);
        });
    }
}
