package mchorse.bbs_mod.film.world;

/** One pose of a film camera: world position, angles and vertical field of view, all angles in degrees. */
public record CameraSample(int tick, double x, double y, double z, float yaw, float pitch, float roll, float fov)
{}
