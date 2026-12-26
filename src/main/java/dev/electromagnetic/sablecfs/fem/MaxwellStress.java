package dev.electromagnetic.sablecfs.fem;

public final class MaxwellStress {

    private static final int FACE_SAMPLES = 8;
    private MaxwellStress() {
    }

    public static void integrate(FieldSolution solution, double[] worldAabb, double[] centreOfMass,
                                 double[] outForce, double[] outTorque) {
        if (solution == null || worldAabb == null || worldAabb.length < 6
                || centreOfMass == null || centreOfMass.length < 3
                || outForce == null || outForce.length < 3 || outTorque == null || outTorque.length < 3) {
            throw new IllegalArgumentException("invalid Maxwell stress input");
        }
        double minX = Math.min(worldAabb[0], worldAabb[3]);
        double minY = Math.min(worldAabb[1], worldAabb[4]);
        double minZ = Math.min(worldAabb[2], worldAabb[5]);
        double maxX = Math.max(worldAabb[0], worldAabb[3]);
        double maxY = Math.max(worldAabb[1], worldAabb[4]);
        double maxZ = Math.max(worldAabb[2], worldAabb[5]);
        double cx = centreOfMass[0];
        double cy = centreOfMass[1];
        double cz = centreOfMass[2];
        double fx = 0.0;
        double fy = 0.0;
        double fz = 0.0;
        double tx = 0.0;
        double ty = 0.0;
        double tz = 0.0;
        final double[] sample = new double[3];
        for (int face = 0; face < 6; face++) {
            int axis = face / 2;
            double sign = (face & 1) == 0 ? -1.0 : 1.0;
            double uMin;
            double uMax;
            double vMin;
            double vMax;
            double fixed;
            if (axis == 0) {
                uMin = minY;
                uMax = maxY;
                vMin = minZ;
                vMax = maxZ;
                fixed = sign < 0.0 ? minX : maxX;
            } else if (axis == 1) {
                uMin = minX;
                uMax = maxX;
                vMin = minZ;
                vMax = maxZ;
                fixed = sign < 0.0 ? minY : maxY;
            } else {
                uMin = minX;
                uMax = maxX;
                vMin = minY;
                vMax = maxY;
                fixed = sign < 0.0 ? minZ : maxZ;
            }
            double du = (uMax - uMin) / FACE_SAMPLES;
            double dv = (vMax - vMin) / FACE_SAMPLES;
            double area = du * dv;
            for (int i = 0; i < FACE_SAMPLES; i++) {
                double u = uMin + (i + 0.5) * du;
                for (int j = 0; j < FACE_SAMPLES; j++) {
                    double v = vMin + (j + 0.5) * dv;
                    double px;
                    double py;
                    double pz;
                    double nx;
                    double ny;
                    double nz;
                    if (axis == 0) {
                        px = fixed;
                        py = u;
                        pz = v;
                        nx = sign;
                        ny = 0.0;
                        nz = 0.0;
                    } else if (axis == 1) {
                        px = u;
                        py = fixed;
                        pz = v;
                        nx = 0.0;
                        ny = sign;
                        nz = 0.0;
                    } else {
                        px = u;
                        py = v;
                        pz = fixed;
                        nx = 0.0;
                        ny = 0.0;
                        nz = sign;
                    }
                    solution.sampleB(px, py, pz, sample);
                    double bx = sample[0];
                    double by = sample[1];
                    double bz = sample[2];
                    double bn = bx * nx + by * ny + bz * nz;
                    double b2 = bx * bx + by * by + bz * bz;
                    double tractionX = (bx * bn - 0.5 * b2 * nx) / EmConstants.MU_0;
                    double tractionY = (by * bn - 0.5 * b2 * ny) / EmConstants.MU_0;
                    double tractionZ = (bz * bn - 0.5 * b2 * nz) / EmConstants.MU_0;
                    fx += tractionX * area;
                    fy += tractionY * area;
                    fz += tractionZ * area;
                    double rx = px - cx;
                    double ry = py - cy;
                    double rz = pz - cz;
                    tx += (ry * tractionZ - rz * tractionY) * area;
                    ty += (rz * tractionX - rx * tractionZ) * area;
                    tz += (rx * tractionY - ry * tractionX) * area;
                }
            }
        }
        outForce[0] = fx;
        outForce[1] = fy;
        outForce[2] = fz;
        outTorque[0] = tx;
        outTorque[1] = ty;
        outTorque[2] = tz;
    }

    /** Minimal B-field sampler, so callers can pass a solution, a provider or a lambda. */
    public interface BSampler {
        void sampleB(double x, double y, double z, double[] out);
    }

    /**
     * Shape-aware Maxwell stress: integrates the traction over a list of exposed faces
     * {@code {x, y, z, nx, ny, nz, area}} instead of a bounding box, so an L-shaped or hollow body
     * does not behave like the box around it. {@code subtract} removes the body's own field
     * (analytic self-source) before the traction is evaluated.
     */
    public static void integrateFaces(BSampler field, BSampler subtract, java.util.List<double[]> faces,
                                      double[] centreOfMass, double[] outForce, double[] outTorque) {
        if (field == null || faces == null || centreOfMass == null || centreOfMass.length < 3
                || outForce == null || outForce.length < 3 || outTorque == null || outTorque.length < 3) {
            throw new IllegalArgumentException("invalid Maxwell stress input");
        }
        double cx = centreOfMass[0];
        double cy = centreOfMass[1];
        double cz = centreOfMass[2];
        double[] self = new double[3];
        double fx = 0.0;
        double fy = 0.0;
        double fz = 0.0;
        double tx = 0.0;
        double ty = 0.0;
        double tz = 0.0;
        final double[] sample = new double[3];
        for (double[] face : faces) {
            if (face == null || face.length < 7) {
                continue;
            }
            double px = face[0];
            double py = face[1];
            double pz = face[2];
            double nx = face[3];
            double ny = face[4];
            double nz = face[5];
            double area = face[6];
            if (!(area > 0.0)) {
                continue;
            }
            field.sampleB(px, py, pz, sample);
            double bx = sample[0];
            double by = sample[1];
            double bz = sample[2];
            if (subtract != null) {
                subtract.sampleB(px, py, pz, self);
                bx -= self[0];
                by -= self[1];
                bz -= self[2];
            }
            double bn = bx * nx + by * ny + bz * nz;
            double b2 = bx * bx + by * by + bz * bz;
            double tractionX = (bx * bn - 0.5 * b2 * nx) / EmConstants.MU_0;
            double tractionY = (by * bn - 0.5 * b2 * ny) / EmConstants.MU_0;
            double tractionZ = (bz * bn - 0.5 * b2 * nz) / EmConstants.MU_0;
            fx += tractionX * area;
            fy += tractionY * area;
            fz += tractionZ * area;
            double rx = px - cx;
            double ry = py - cy;
            double rz = pz - cz;
            tx += (ry * tractionZ - rz * tractionY) * area;
            ty += (rz * tractionX - rx * tractionZ) * area;
            tz += (rx * tractionY - ry * tractionX) * area;
        }
        outForce[0] = fx;
        outForce[1] = fy;
        outForce[2] = fz;
        outTorque[0] = tx;
        outTorque[1] = ty;
        outTorque[2] = tz;
    }

}
