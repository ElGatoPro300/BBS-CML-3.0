package mchorse.bbs_mod.collab.behaviors;

/**
 * Kind and sub-type identifiers of a server behavior log entry.
 */
public enum BehaviorType
{
    EDIT(0),
    DOWNLOAD(1),
    UPLOAD(2),
    OTHER(3);

    public static final int SUB_EDIT_MODEL = 0;
    public static final int SUB_EDIT_FILM = 1;
    public static final int SUB_EDIT_MODEL_BLOCK = 2;
    public static final int SUB_DOWNLOAD_MODELS = 3;
    public static final int SUB_UPLOAD_MODELS = 4;
    public static final int SUB_OTHER = 5;
    public static final int SUB_REQUEST_MODEL_DELETE = 6;
    public static final int SUB_REVERT = 7;
    public static final int SUB_COOP_RECORDING = 8;

    public final int id;

    public static BehaviorType byId(int id)
    {
        BehaviorType[] values = values();

        return id >= 0 && id < values.length ? values[id] : OTHER;
    }

    BehaviorType(int id)
    {
        this.id = id;
    }
}
