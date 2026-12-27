package mchorse.bbs_mod.models.mineimator;

import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.cubic.data.model.ModelUV;
import mchorse.bbs_mod.cubic.data.model.ModelVertex;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.function.UnaryOperator;

/** Compiles Mine-imator shapes once, keeping UV dimensions independent of geometry scale. */
final class MineimatorGeometry
{
    private final int width;
    private final int height;
    private final BufferedImage image;
    /** Whether the UV of a shape is measured in whole pixels, whatever its size is. */
    private final boolean wholeUV;

    MineimatorGeometry(int width, int height, BufferedImage image, boolean wholeUV)
    {
        this.width = width;
        this.height = height;
        this.image = image;
        this.wholeUV = wholeUV;
    }

    ModelCube compile(JsonObject shape, Vector3f inheritedScale, UnaryOperator<Vector3f> transform)
    {
        ModelCube cube = new ModelCube();
        Vector3f from = MineimatorValues.vector(shape, "from", 0F);
        Vector3f to = MineimatorValues.vector(shape, "to", 0F);
        JsonArray uv = MineimatorValues.array(shape, "uv");
        float u = uv.size() >= 2 ? uv.get(0).getAsFloat() : 0F;
        float v = uv.size() >= 2 ? uv.get(1).getAsFloat() : 0F;
        boolean plane = shape.has("type") && shape.get("type").getAsString().equals("plane");
        if (plane) to.z = from.z;
        cube.origin.set(from);
        cube.size.set(to).sub(from);

        if (plane) this.plane(cube, shape, from, to, u, v);
        else
        {
            this.boxUV(cube, u, v, MineimatorValues.flag(shape, "texture_mirror", false), MineimatorValues.flag(shape, "texture_mirror_y", false));
            cube.generateQuads(this.width, this.height);
        }

        Vector3f scale = MineimatorValues.vector(shape, "scale", 1F).mul(inheritedScale);
        Vector3f position = MineimatorValues.vector(shape, "position", 0F).mul(inheritedScale);
        Matrix4f rotation = MineimatorValues.rotation(MineimatorValues.vector(shape, "rotation", 0F));
        float inflate = MineimatorValues.number(shape, "inflate", 0F);
        Vector3f dimensions = new Vector3f(to).sub(from);

        for (ModelQuad quad : cube.quads)
        {
            for (ModelVertex vertex : quad.vertices)
            {
                Vector3f point = vertex.vertex.mul(16F);
                Vector3f fraction = new Vector3f();

                for (int axis = 0; axis < 3; axis++) fraction.setComponent(axis, dimensions.get(axis) == 0F ? 0F : (point.get(axis) - from.get(axis)) / dimensions.get(axis));
                point.add(offset(shape, fraction, plane));
                for (int axis = 0; axis < 3; axis++)
                {
                    if (plane && axis == 2 && !MineimatorValues.flag(shape,"3d",false)) continue;
                    if (plane && axis == 2) fraction.z = point.z-from.z;
                    point.setComponent(axis, point.get(axis) + inflate * (fraction.get(axis) * 2F - 1F));
                }
                rotation.transformPosition(point.mul(scale));
                transform.apply(point.add(position));
                point.mul(-1F / 16F, 1F / 16F, -1F / 16F);
            }

            if (MineimatorValues.flag(shape, "invert", false)) Collections.reverse(quad.vertices);
            Vector3f a = quad.vertices.get(0).vertex;
            Vector3f b = quad.vertices.get(1).vertex;
            Vector3f c = quad.vertices.get(2).vertex;
            Vector3f d = quad.vertices.get(3).vertex;

            /* The cross of the diagonals adds up both triangles, which a sculpted face has in different planes */
            quad.normal.set(c).sub(a).cross(new Vector3f(d).sub(b));
            if (quad.normal.lengthSquared() > 0F) quad.normal.normalize();
        }

        return cube;
    }

    private void boxUV(ModelCube cube, float u, float v, boolean mirror, boolean mirrorY)
    {
        float w = this.sizeUV(cube.size.x);
        float h = this.sizeUV(cube.size.y);
        float d = this.sizeUV(cube.size.z);

        u = this.originUV(u);
        v = this.originUV(v);

        /* Mirrored along Y, the box is seen from behind: south and north change places, and the sides turn as with the other mirror */
        boolean flip = mirror != mirrorY;
        float south = mirrorY ? u + w + d : u;
        float north = mirrorY ? u : u + w + d;
        float east = mirror ? u - d : u + w;
        float west = mirror ? u + w : u - d;
        float near = mirrorY ? v - d : v;
        float far = mirrorY ? v : v - d;

        /* File south is +Z; native ModelCube calls its -Z face front. */
        cube.front = rect(north, v, north + w, v + h, flip);
        cube.back = rect(south, v, south + w, v + h, flip);
        cube.right = rect(east, v, east + d, v + h, flip);
        cube.left = rect(west, v, west + d, v + h, flip);
        cube.top = rect(u, far, u + w, near, mirror);
        cube.bottom = rect(u + w, near, u + w * 2F, far, mirror);
    }

    /** The margin keeps a size that is a hair under a whole one. */
    private float sizeUV(float size)
    {
        return this.wholeUV ? (float) Math.floor(size + 0.00001F) : size;
    }

    private float originUV(float origin)
    {
        return this.wholeUV ? (float) Math.floor(origin) : origin;
    }

    private static ModelUV rect(float x0, float y0, float x1, float y1, boolean mirror)
    {
        return ModelUV.fromXY(mirror ? x1 : x0,y0,mirror ? x0 : x1,y1);
    }

    private void plane(ModelCube cube, JsonObject shape, Vector3f from, Vector3f to, float u, float v)
    {
        float w = to.x - from.x;
        float h = to.y - from.y;
        if (w <= 0F || h <= 0F) return;
        boolean extrude = MineimatorValues.flag(shape, "3d", false);
        boolean mirror = MineimatorValues.flag(shape, "texture_mirror", false);
        boolean front = !MineimatorValues.flag(shape, "hide_back", MineimatorValues.flag(shape, "hide_backface", false));
        boolean back = !MineimatorValues.flag(shape, "hide_front", false);
        int columns = (int) Math.ceil(w);
        int rows = (int) Math.ceil(h);
        float z0 = from.z;
        float z1 = z0 + (extrude ? 1F : 0F);
        cube.size.z = z1 - z0;

        /* The walls of an extruded plane follow the pixels, so its picture is never rounded */
        float left = extrude ? u : this.originUV(u);
        float top = extrude ? v : this.originUV(v);
        float right = left + (extrude ? w : this.sizeUV(w));
        float bottom = top + (extrude ? h : this.sizeUV(h));

        if (mirror)
        {
            float swap = left;

            left = right;
            right = swap;
        }

        if (front) this.face(cube, new float[] {to.x,from.y,z0, from.x,from.y,z0, from.x,to.y,z0, to.x,to.y,z0}, right,bottom,left,top);
        if (back) this.face(cube, new float[] {from.x,from.y,z1, to.x,from.y,z1, to.x,to.y,z1, from.x,to.y,z1}, left,bottom,right,top);
        if (!extrude) return;

        for (int y = 0; y < rows; y++)
        {
            for (int x = 0; x < columns; x++)
            {
                float sx = Math.min(x + 1F, w);
                float sy = Math.min(y + 1F, h);
                float x0 = from.x + x;
                float x1 = from.x + sx;
                float y0 = to.y - sy;
                float y1 = to.y - y;
                float tx0 = u + (mirror ? w - sx : x);
                float tx1 = u + (mirror ? w - x : sx);
                if (!this.opaque((tx0 + tx1) / 2F, v + (y + sy) / 2F)) continue;
                if (mirror) { float swap = tx0; tx0 = tx1; tx1 = swap; }
                float tu = (tx0 + tx1) / 2F;
                float tv = v + (y + sy) / 2F;
                if (x == 0 || !this.opaque(u + (mirror ? w - x + 0.5F : x - 0.5F), tv)) this.face(cube, new float[] {x0,y0,z0, x0,y0,z1, x0,y1,z1, x0,y1,z0}, tu,tv,tu,tv);
                if (x == columns - 1 || !this.opaque(u + (mirror ? w - sx - 0.5F : sx + 0.5F), tv)) this.face(cube, new float[] {x1,y0,z1, x1,y0,z0, x1,y1,z0, x1,y1,z1}, tu,tv,tu,tv);
                if (y == 0 || !this.opaque(tu,v+y-0.5F)) this.face(cube, new float[] {x1,y1,z0, x0,y1,z0, x0,y1,z1, x1,y1,z1}, tu,tv,tu,tv);
                if (y == rows - 1 || !this.opaque(tu,v+sy+0.5F)) this.face(cube, new float[] {x0,y0,z0, x1,y0,z0, x1,y0,z1, x0,y0,z1}, tu,tv,tu,tv);
            }
        }
    }

    private boolean opaque(float u, float v)
    {
        if (this.image == null) return true;
        int x = Math.floorMod((int) Math.floor(u * this.image.getWidth() / this.width), this.image.getWidth());
        int y = Math.floorMod((int) Math.floor(v * this.image.getHeight() / this.height), this.image.getHeight());

        return (this.image.getRGB(x, y) >>> 24) >= 26;
    }

    private void face(ModelCube cube, float[] points, float u0, float v0, float u1, float v1)
    {
        if (u0 == u1 && v0 == v1)
        {
            /* Keep contour walls inside one texel while retaining a valid tangent basis. */
            u0 -= 1F/256F;
            v0 -= 1F/256F;
            u1 += 1F/256F;
            v1 += 1F/256F;
        }
        ModelQuad quad = new ModelQuad();
        float[] uv = {u0,v0,u1,v0,u1,v1,u0,v1};
        for (int i = 0; i < 4; i++) quad.vertex(points[i*3]/16F,points[i*3+1]/16F,points[i*3+2]/16F,uv[i*2]/this.width,uv[i*2+1]/this.height);
        cube.quads.add(quad);
    }

    private static Vector3f offset(JsonObject shape, Vector3f fraction, boolean plane)
    {
        Vector3f offset = new Vector3f();
        /* Block numbering starts on the lower +Z edge and walks around each ring. */
        int[] corners = plane ? new int[] {0,1,2,3} : new int[] {4,5,1,0,6,7,3,2};

        for (int i = 0; i < corners.length; i++)
        {
            int corner = corners[i];
            float weight = (corner % 2 == 0 ? 1F-fraction.x : fraction.x) * ((corner & 2) == 0 ? 1F-fraction.y : fraction.y);
            if (!plane) weight *= (corner & 4) == 0 ? 1F-fraction.z : fraction.z;
            offset.fma(weight, MineimatorValues.vector(shape,"vert"+(i+1),0F));
        }

        return offset;
    }
}
