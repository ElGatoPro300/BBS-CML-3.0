import mchorse.bbs_mod.utils.iris.MaterialShaderTransformer;
import mchorse.bbs_mod.utils.iris.MaterialUniformScope;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/** Compiles the actual AST transform and verifies scoped material uniforms in a real hidden GL context. */
public class SnbShaderCheck
{
    public static void main(String[] args)
    {
        require(GLFW.glfwInit(), "GLFW");
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 3);
        long window = GLFW.glfwCreateWindow(8, 8, "", 0L, 0L);
        require(window != 0L, "Hidden GL context");
        GLFW.glfwMakeContextCurrent(window);
        GL.createCapabilities();
        try
        {
            String fragment = MaterialShaderTransformer.transform("""
                #version 150
                uniform sampler2D normals;
                uniform sampler2D specular;
                out vec4 result;
                void main() { result = texture(normals, vec2(0.5)) + texture(specular, vec2(0.5)); }
                """);
            require(MaterialShaderTransformer.transform(fragment).equals(fragment), "Material shader transform is not idempotent");
            int vertex = compile(GL20.GL_VERTEX_SHADER, "#version 150\nvoid main(){gl_Position=vec4(0.0);}");
            int pixel = compile(GL20.GL_FRAGMENT_SHADER, fragment);
            int program = GL20.glCreateProgram();
            GL20.glAttachShader(program, vertex);
            GL20.glAttachShader(program, pixel);
            GL20.glLinkProgram(program);
            require(GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) != 0, GL20.glGetProgramInfoLog(program));
            int active = GL20.glGetUniformLocation(program, "bbsMaterialActive");
            int intensity = GL20.glGetUniformLocation(program, "bbsMaterialIntensity");
            require(active >= 0 && intensity >= 0, "Material shader helpers were not fully injected");
            GL20.glUseProgram(program);
            GL20.glUniform1i(active, 0);
            GL20.glUniform2f(intensity, 1F, 2F);
            try (MaterialUniformScope scope = new MaterialUniformScope(program, 0.25F, 0.5F))
            {
                float[] values = new float[2];
                GL20.glGetUniformfv(program, intensity, values);
                require(values[0] == 0.25F && values[1] == 0.5F && GL20.glGetUniformi(program, active) == 1, "Material uniform upload");
            }
            float[] restored = new float[2];
            GL20.glGetUniformfv(program, intensity, restored);
            require(restored[0] == 1F && restored[1] == 2F && GL20.glGetUniformi(program, active) == 0, "Material uniforms leaked to the next entity");
            require(GL11.glGetError() == 0, "OpenGL error");
            GL20.glUseProgram(0);
            GL20.glDeleteProgram(program);
            GL20.glDeleteShader(vertex);
            GL20.glDeleteShader(pixel);
            System.out.println("PASS: material shader AST injection, GLSL compilation/linkage, idempotence, scoped intensities and restoration");
        }
        finally
        {
            GLFW.glfwDestroyWindow(window);
            GLFW.glfwTerminate();
        }
    }

    private static int compile(int type, String source)
    {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);
        require(GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) != 0, GL20.glGetShaderInfoLog(shader));
        return shader;
    }

    private static void require(boolean condition, String message)
    {
        if (!condition) throw new AssertionError(message);
    }
}
