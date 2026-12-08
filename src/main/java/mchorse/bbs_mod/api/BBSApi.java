package mchorse.bbs_mod.api;

import mchorse.bbs_mod.api.adapter.BBSRuntimeMetadata;

/**
 * BBS Addon API contract metadata and runtime verification.
 */
public class BBSApi
{
    /**
     * Current version of the BBS API.
     */
    public static final int VERSION = 3;

    /**
     * Returns the running distribution's fork ID, or "unknown" if it is not declared.
     * Fork identity does not imply support for a particular API or feature.
     */
    public static String getForkId()
    {
        return BBSRuntimeMetadata.getForkId();
    }

    /**
     * Requires the running BBS instance to support at least the specified API version.
     *
     * @param addonId The mod ID of the calling addon.
     * @param requiredVersion The minimum API version required.
     * @throws IllegalStateException If the running BBS API version is lower than required.
     */
    public static void requireVersion(String addonId, int requiredVersion)
    {
        if (VERSION < requiredVersion)
        {
            throw new IllegalStateException(
                "Addon '" + addonId + "' requires BBS API version " + requiredVersion +
                ", but running BBS provides API version " + VERSION + "."
            );
        }
    }
}
