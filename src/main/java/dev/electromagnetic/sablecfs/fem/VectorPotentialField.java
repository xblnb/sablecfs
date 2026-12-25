package dev.electromagnetic.sablecfs.fem;

public interface VectorPotentialField {

    void sampleVectorPotential(double x, double y, double z, double[] out);
}
