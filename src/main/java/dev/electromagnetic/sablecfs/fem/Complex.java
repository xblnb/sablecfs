package dev.electromagnetic.sablecfs.fem;

/** Minimal complex number used by the harmonic field solutions. */
public record Complex(double real, double imaginary) {
    public static final Complex ZERO = new Complex(0.0, 0.0);
    public static final Complex ONE = new Complex(1.0, 0.0);
    public static final Complex I = new Complex(0.0, 1.0);

    public Complex add(final Complex other) {
        return new Complex(real + other.real, imaginary + other.imaginary);
    }

    public Complex subtract(final Complex other) {
        return new Complex(real - other.real, imaginary - other.imaginary);
    }

    public Complex multiply(final Complex other) {
        return new Complex(
                real * other.real - imaginary * other.imaginary,
                real * other.imaginary + imaginary * other.real);
    }

    public Complex scale(final double factor) {
        return new Complex(real * factor, imaginary * factor);
    }

    public Complex divide(final double divisor) {
        return new Complex(real / divisor, imaginary / divisor);
    }

    public Complex conjugate() {
        return new Complex(real, -imaginary);
    }

    public Complex negate() {
        return new Complex(-real, -imaginary);
    }

    public double absSquared() {
        return real * real + imaginary * imaginary;
    }

    public double abs() {
        return Math.sqrt(absSquared());
    }
}
