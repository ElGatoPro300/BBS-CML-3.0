package mchorse.bbs_mod.api.client.editor;

import mchorse.bbs_mod.api.Experimental;

/**
 * An editor refused a request and changed nothing. The message is technical and in English: an addon that shows
 * it to a player must translate the {@link Reason} instead.
 */
@Experimental
public class FilmEditorException extends RuntimeException
{
    private final Reason reason;

    public FilmEditorException(Reason reason, String message)
    {
        super(message);

        this.reason = reason;
    }

    public Reason getReason()
    {
        return this.reason;
    }

    public enum Reason
    {
        /** There is no world or server to work in */
        NO_WORLD,
        /** The film editor is not on screen */
        EDITOR_CLOSED,
        /** The film editor has no film open */
        NO_FILM,
        /** No film has this id, or it could not be loaded */
        NOT_FOUND,
        ALREADY_EXISTS,
        INVALID_ID,
        /** The open film has changes that would have to be saved first */
        UNSAVED_CHANGES,
        /** The permissions of the server or a lock of the film do not let this player edit it */
        READ_ONLY,
        /** A take or a video export is running */
        BUSY,
        /** Something is missing in the settings, such as FFmpeg for the videos */
        NOT_SET_UP,
        /** Another addon owns the open document */
        DELEGATED,
        /** The open film changed while the edit was being made */
        CONFLICT,
        /** The film was not opened in time */
        TIMEOUT
    }
}
