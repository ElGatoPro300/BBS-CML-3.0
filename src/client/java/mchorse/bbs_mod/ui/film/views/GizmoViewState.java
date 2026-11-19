package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.ui.framework.elements.input.drag.DragStrategy;
import mchorse.bbs_mod.ui.utils.Gizmo;

import org.joml.Matrix4f;

/**
 * View-local placement and handle orientation; selection and the undo gesture remain shared.
 */
public record GizmoViewState(
    Matrix4f lastRenderMatrix,
    boolean hasLastRenderMatrix,
    Matrix4f lastCameraView,
    boolean hasLastCameraView,
    Matrix4f lastSphereMatrix,
    boolean hasLastSphereMatrix,
    Matrix4f bakedRotationMatrix,
    DragStrategy bakedGesture,
    float lastSphereLocalRadius,
    float lastDistanceScale,
    float lastSx,
    float lastSy,
    float lastSz,
    float viewportHeight,
    Gizmo.HandleMask mask,
    boolean sphereHovered)
{}
