package mchorse.bbs_mod.models.fbx;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Indexed FBX object graph; typed readers use these relationships instead of rescanning the file. */
public final class FbxConnections
{
    public record Edge(long child, long parent, String property) {}

    private final Map<Long, FbxDocument.Node> objects = new LinkedHashMap<>();
    private final Map<Long, List<Edge>> children = new HashMap<>();
    private final Map<Long, List<Edge>> parents = new HashMap<>();

    public FbxConnections(FbxDocument.Node document)
    {
        for (FbxDocument.Node object : document.child("Objects").children()) this.objects.put(object.id(), object);

        for (FbxDocument.Node connection : document.child("Connections").children())
        {
            if (!connection.name().equals("C") || connection.properties().size() < 3) continue;
            Edge edge = new Edge(((Number) connection.properties().get(1)).longValue(), ((Number) connection.properties().get(2)).longValue(), connection.text(3));
            this.children.computeIfAbsent(edge.parent(), key -> new ArrayList<>()).add(edge);
            this.parents.computeIfAbsent(edge.child(), key -> new ArrayList<>()).add(edge);
        }
    }

    public Map<Long, FbxDocument.Node> objects()
    {
        return this.objects;
    }

    public FbxDocument.Node object(long id)
    {
        return this.objects.get(id);
    }

    public List<Edge> children(long id)
    {
        return this.children.getOrDefault(id, List.of());
    }

    public List<Edge> parents(long id)
    {
        return this.parents.getOrDefault(id, List.of());
    }
}
