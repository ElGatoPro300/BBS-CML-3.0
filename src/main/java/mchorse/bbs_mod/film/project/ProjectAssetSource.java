package mchorse.bbs_mod.film.project;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** Portable asset access shared by dependency discovery and archive writing. */
public interface ProjectAssetSource
{
    boolean isFile(String name) throws IOException;

    List<String> list(String directory) throws IOException;

    InputStream open(String name) throws IOException;

    static ProjectAssetSource directory(Path root)
    {
        Path base = root.toAbsolutePath().normalize();
        return new ProjectAssetSource()
        {
            @Override
            public boolean isFile(String name) throws IOException
            {
                return Files.isRegularFile(ProjectPaths.resolve(base, name));
            }

            @Override
            public List<String> list(String directory) throws IOException
            {
                Path folder = ProjectPaths.resolve(base, directory);
                if (!Files.isDirectory(folder)) return List.of();
                try (Stream<Path> children = Files.walk(folder))
                {
                    return children.filter(Files::isRegularFile)
                        .map(file -> base.relativize(file).toString().replace('\\', '/')).toList();
                }
            }

            @Override
            public InputStream open(String name) throws IOException
            {
                return Files.newInputStream(ProjectPaths.resolve(base, name));
            }
        };
    }
}
