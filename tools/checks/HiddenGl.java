import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.graphics.uniform.UniformBlock;

import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLInit;
import org.lwjgl.sdl.SDLVideo;

import java.lang.reflect.Constructor;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The hidden OpenGL context of the shader checks, and what the game does for a shader before a draw: its includes and the uniform blocks of the mod. */
final class HiddenGl implements AutoCloseable
{
    private static final Path SHADERS = Path.of("src/main/resources/assets/bbs/shaders");
    private static final Pattern INCLUDE = Pattern.compile("#(?:include|moj_import) <bbs:([^>]+)>");
    private static final Map<String, Integer> BUFFERS = new HashMap<>();

    private final long window;
    private final long context;

    HiddenGl(String title, int size)
    {
        require(SDLInit.SDL_Init(SDLInit.SDL_INIT_VIDEO));
        SDLVideo.SDL_GL_SetAttribute(SDLVideo.SDL_GL_CONTEXT_MAJOR_VERSION, 3);
        SDLVideo.SDL_GL_SetAttribute(SDLVideo.SDL_GL_CONTEXT_MINOR_VERSION, 3);
        SDLVideo.SDL_GL_SetAttribute(SDLVideo.SDL_GL_CONTEXT_PROFILE_MASK, SDLVideo.SDL_GL_CONTEXT_PROFILE_CORE);
        this.window = SDLVideo.SDL_CreateWindow(title, size, size, SDLVideo.SDL_WINDOW_OPENGL | SDLVideo.SDL_WINDOW_HIDDEN);
        require(this.window != 0L);
        this.context = SDLVideo.SDL_GL_CreateContext(this.window);
        require(this.context != 0L);
        GL.createCapabilities();
    }

    private static void require(boolean condition)
    {
        if (!condition)
        {
            throw new AssertionError("OpenGL context unavailable: " + SDLError.SDL_GetError());
        }
    }

    /** The source of a shader of the mod with its includes in it. */
    static String source(String path) throws Exception
    {
        Matcher includes = INCLUDE.matcher(Files.readString(SHADERS.resolve(path)));
        StringBuilder result = new StringBuilder();

        while (includes.find())
        {
            includes.appendReplacement(result, Matcher.quoteReplacement(source("include/" + includes.group(1))));
        }

        return includes.appendTail(result).toString();
    }

    /** The program as the game wraps it. */
    static GlProgram wrap(int program) throws Exception
    {
        Constructor<GlProgram> constructor = GlProgram.class.getDeclaredConstructor(int.class, String.class);

        constructor.setAccessible(true);

        return constructor.newInstance(program, "check");
    }

    /** Sends the values the blocks of the mod hold now to a program. The mod does it through the device of the game, which there is none of here. */
    static void upload(int program)
    {
        for (int index = 0; index < GL20.glGetProgrami(program, GL31.GL_ACTIVE_UNIFORM_BLOCKS); index++)
        {
            String name = GL31.glGetActiveUniformBlockName(program, index);

            UniformBlock block = BBSUniforms.getBlock(name);

            if (block == null)
            {
                throw new AssertionError("Not a uniform block of the mod: " + name);
            }

            byte[] bytes = block.snapshot();
            int size = GL31.glGetActiveUniformBlocki(program, index, GL31.GL_UNIFORM_BLOCK_DATA_SIZE);

            if (size > bytes.length)
            {
                throw new AssertionError(name + " has " + size + " bytes in the shader and " + bytes.length + " in the mod");
            }

            ByteBuffer data = BufferUtils.createByteBuffer(bytes.length).put(bytes).flip();

            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, BUFFERS.computeIfAbsent(name, (key) -> GL15.glGenBuffers()));
            GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, data, GL15.GL_STREAM_DRAW);
            GL31.glUniformBlockBinding(program, index, index);
            GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, index, BUFFERS.get(name));
        }
    }

    @Override
    public void close()
    {
        BUFFERS.values().forEach(GL15::glDeleteBuffers);
        BUFFERS.clear();
        SDLVideo.SDL_GL_DestroyContext(this.context);
        SDLVideo.SDL_DestroyWindow(this.window);
        SDLInit.SDL_Quit();
    }
}
