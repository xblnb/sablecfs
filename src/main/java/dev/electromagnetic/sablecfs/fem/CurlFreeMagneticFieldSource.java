package dev.electromagnetic.sablecfs.fem;

public interface CurlFreeMagneticFieldSource extends MagneticFieldSource {

    double potentialAt(double x, double y, double z);
}
