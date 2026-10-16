import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelRenderOrder;
import mchorse.bbs_mod.cubic.render.CubicCubeRenderer;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.models.mineimator.MineimatorModelReader;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Verifies the actual client traversal, including reordered parent/child transforms. */
public class MineimatorRenderOrderCheck
{
    public static void main(String[] args)
    {
        String source = """
            {"texture_size":[16,16],"parts":[{"name":"head","position":[2,3,0],"depth":0,
            "parts":[{"name":"iris","position":[0,2,0],"depth":-6},{"name":"mask","position":[0,1,0],"depth":-5}]}]}
            """;
        Model model = MineimatorModelReader.read(source.getBytes(StandardCharsets.UTF_8),new MolangParser(),null).model();
        model.resetPose();
        model.getGroup("head").current.rotate.z = 90F;
        List<String> visits = new ArrayList<>();
        MatrixStack stack = new MatrixStack();
        stack.translate(8F,9F,10F);
        Matrix4f before = new Matrix4f(stack.peek().getPositionMatrix());
        Matrix3f normalBefore = new Matrix3f(stack.peek().getNormalMatrix());

        CubicCubeRenderer processor = new CubicCubeRenderer(0,0,null,null)
        {
            @Override
            public boolean renderGroup(BufferBuilder builder, MatrixStack matrices, ModelGroup group, Model ignored)
            {
                visits.add(group.id);
                if (group.id.equals("iris"))
                {
                    Vector3f point = matrices.peek().getPositionMatrix().transformPosition(new Vector3f(group.initial.pivot).div(16F));
                    near(point.x,7.75F);
                    near(point.y,9.1875F);
                    near(point.z,10F);
                }

                return false;
            }
        };

        require(!CubicRenderer.processRenderModel(processor,null,stack,model),"Normal completion");
        require(visits.equals(List.of("iris","mask","head")),"Geometry must follow depth, independent of ancestry: "+visits);
        require(stack.peek().getPositionMatrix().equals(before) && stack.peek().getNormalMatrix().equals(normalBefore),"Caller matrices restored");

        CubicCubeRenderer stopped = new CubicCubeRenderer(0,0,null,null)
        {
            @Override
            public boolean renderGroup(BufferBuilder builder, MatrixStack matrices, ModelGroup group, Model ignored)
            {
                return true;
            }
        };
        require(CubicRenderer.processRenderModel(stopped,null,stack,model),"Early return");
        require(stack.peek().getPositionMatrix().equals(before),"Early return restores stack");
        require(((ModelRenderOrder) model).getRenderOrder().getFirst().id.equals("iris"),"Domain order");
        System.out.println("PASS: native client draw order, animated parent transforms, matrix restoration and early return");
    }

    private static void near(float actual, float expected)
    {
        require(Math.abs(actual-expected)<0.0001F,"Expected "+expected+", got "+actual);
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
