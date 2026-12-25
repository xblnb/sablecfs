package dev.electromagnetic.sablecfs.fem;

public interface MagneticFieldSource {

    void sampleH(double x, double y, double z, double[] out);
}
