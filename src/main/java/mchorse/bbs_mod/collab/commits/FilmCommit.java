package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure domain metadata for one saved revision of a film (without holding the film snapshot).
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class FilmCommit
{
    public static final String BRANCH_MAIN = "main";

    public static final int KIND_AUTO = 0;
    public static final int KIND_MANUAL = 1;
    public static final int KIND_IMPORT = 2;
    public static final int KIND_REVERT = 3;

    public static final int MAX_MESSAGE = 160;
    public static final int MAX_BRANCH = 48;

    public String id = "";
    public String filmId = "";
    public final List<String> parents = new ArrayList<>();
    public String branch = BRANCH_MAIN;
    public String authorId = "";
    public String authorName = "";
    public long time;
    public String message = "";
    public int kind;
    public MapType stats = new MapType();
    public int color;

    public static FilmCommit fromData(MapType map)
    {
        FilmCommit commit = new FilmCommit();

        commit.id = map.getString("id");
        commit.filmId = map.getString("film");
        commit.branch = map.getString("branch", BRANCH_MAIN);
        commit.authorId = map.getString("author");
        commit.authorName = map.getString("author_name");
        commit.time = map.getLong("time");
        commit.message = map.getString("message");
        commit.kind = map.getInt("kind");
        commit.stats = map.getMap("stats");
        commit.color = map.getInt("color", 0);

        ListType parents = map.getList("parents");

        for (int i = 0; i < parents.size(); i++)
        {
            commit.parents.add(parents.getString(i));
        }

        return commit;
    }

    public String shortId()
    {
        return this.id.length() > 7 ? this.id.substring(0, 7) : this.id;
    }

    public String parent()
    {
        return this.parents.isEmpty() ? "" : this.parents.get(0);
    }

    public MapType toData()
    {
        MapType map = new MapType();

        map.putString("id", this.id);
        map.putString("film", this.filmId);
        map.putString("branch", this.branch);
        map.putString("author", this.authorId);
        map.putString("author_name", this.authorName);
        map.putLong("time", this.time);
        map.putString("message", this.message);
        map.putInt("kind", this.kind);

        ListType parentList = new ListType();

        for (String parent : this.parents)
        {
            parentList.addString(parent);
        }

        map.put("parents", parentList);
        map.put("stats", this.stats);
        map.putInt("color", this.color);

        return map;
    }
}
