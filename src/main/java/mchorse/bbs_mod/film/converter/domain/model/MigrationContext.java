package mchorse.bbs_mod.film.converter.domain.model;

import mchorse.bbs_mod.data.types.MapType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class MigrationContext
{
    private String sourceFormat = "CML2";
    private int bakedChannels;
    private int bakedSamples;
    private int cameraClipsConverted;
    private int screenClipsConsolidated;
    private int replaysMigrated;
    private int actionClipsMigrated;
    private int formsMigrated;
    private int poseChannelsMigrated;
    private int rotationsFolded;
    private final List<MigrationIssue> issues = new ArrayList<>();
    private String path = "$";
    private boolean runtimeValidated;
    private final boolean unifyRotations;
    private String backupPath = "";
    /** The interpolations drawn by the user, by their names. */
    private Map<String, MapType> curves = Map.of();

    public MigrationContext()
    {
        this(false);
    }

    public MigrationContext(boolean unifyRotations)
    {
        this.unifyRotations = unifyRotations;
    }

    public boolean unifiesRotations()
    {
        return this.unifyRotations;
    }

    public Map<String, MapType> curves()
    {
        return this.curves;
    }

    public void curves(Map<String, MapType> curves)
    {
        this.curves = curves;
    }

    public String sourceFormat()
    {
        return this.sourceFormat;
    }
    public void sourceFormat(String sourceFormat)
    {
        this.sourceFormat = sourceFormat;
    }
    public int bakedChannels()
    {
        return this.bakedChannels;
    }
    public int bakedSamples()
    {
        return this.bakedSamples;
    }

    public void baked(int samples)
    {
        this.bakedChannels++;
        this.bakedSamples += samples;
        if (this.bakedSamples > 300000)
        {
            throw new IllegalArgumentException("invalid_source");
        }
    }

    public void runtimeValidated()
    {
        this.runtimeValidated = true;
    }

    public boolean isRuntimeValidated()
    {
        return this.runtimeValidated;
    }

    public void addCameraClip()
    {
        this.cameraClipsConverted++;
    }

    public void addScreenClipConsolidated()
    {
        this.screenClipsConsolidated++;
    }

    public void addReplay()
    {
        this.replaysMigrated++;
    }

    public void addActionClip()
    {
        this.actionClipsMigrated++;
    }

    public void addForm()
    {
        this.formsMigrated++;
    }

    public void addPoseChannel()
    {
        this.poseChannelsMigrated++;
    }

    public void addRotationFolded()
    {
        this.rotationsFolded++;
    }

    public void issue(String code, String detail)
    {
        MigrationIssue issue = new MigrationIssue(code, this.path, detail);
        if (!this.issues.contains(issue)) this.issues.add(issue);
    }

    public void path(String path)
    {
        this.path = path;
    }

    public String getPath()
    {
        return this.path;
    }

    public List<MigrationIssue> getIssues()
    {
        return List.copyOf(this.issues);
    }

    public void setBackupPath(String path)
    {
        this.backupPath = path != null ? path : "";
    }

    public int getCameraClipsConverted()
    {
        return this.cameraClipsConverted;
    }

    public int getScreenClipsConsolidated()
    {
        return this.screenClipsConsolidated;
    }

    public int getReplaysMigrated()
    {
        return this.replaysMigrated;
    }

    public int getActionClipsMigrated()
    {
        return this.actionClipsMigrated;
    }

    public int getFormsMigrated()
    {
        return this.formsMigrated;
    }

    public int getPoseChannelsMigrated()
    {
        return this.poseChannelsMigrated;
    }

    public int getRotationsFolded()
    {
        return this.rotationsFolded;
    }

    public String getBackupPath()
    {
        return this.backupPath;
    }
}
