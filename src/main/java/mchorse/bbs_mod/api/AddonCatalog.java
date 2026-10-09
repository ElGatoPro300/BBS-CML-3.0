package mchorse.bbs_mod.api;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Runtime-owned addon initialization reports; snapshots never expose mutable state. */
public final class AddonCatalog
{
    public enum State
    {
        LOADING, LOADED, FAILED, STOPPED
    }

    public record Metadata(String id, String name, String version, String description, List<String> authors)
    {
        public Metadata
        {
            authors = List.copyOf(authors);
        }
    }

    public record Token(String id, int index)
    {}

    public record Entrypoint(AddonContext.Side side, State state, Integer requiredApiVersion, String error)
    {}

    public record Entry(Metadata metadata, List<Entrypoint> entrypoints)
    {
        public Entry
        {
            entrypoints = List.copyOf(entrypoints);
        }
    }

    private final Map<String, Metadata> metadata = new LinkedHashMap<>();
    private final Map<String, List<Entrypoint>> entrypoints = new LinkedHashMap<>();

    public synchronized Token discover(Metadata metadata, AddonContext.Side side)
    {
        this.metadata.put(metadata.id(), metadata);
        List<Entrypoint> entries = this.entrypoints.computeIfAbsent(metadata.id(), id -> new ArrayList<>());
        Token token = new Token(metadata.id(), entries.size());
        entries.add(new Entrypoint(side, State.LOADING, null, ""));

        return token;
    }

    public synchronized void update(Token token, State state, Integer requiredApiVersion, String error)
    {
        List<Entrypoint> entries = this.entrypoints.get(token.id());
        Entrypoint previous = entries.get(token.index());
        entries.set(token.index(), new Entrypoint(previous.side(), state, requiredApiVersion, error));
    }

    public synchronized List<Entry> snapshot()
    {
        List<Entry> snapshot = new ArrayList<>();
        this.metadata.forEach((id, metadata) -> snapshot.add(new Entry(metadata, this.entrypoints.get(id))));
        snapshot.sort(Comparator.comparing((Entry entry) -> entry.metadata().name(), String.CASE_INSENSITIVE_ORDER)
            .thenComparing(entry -> entry.metadata().id()));

        return List.copyOf(snapshot);
    }
}
