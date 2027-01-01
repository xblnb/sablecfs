package dev.electromagnetic.sablecfs.fem;

/** Small dense linear systems used for electrode response matrices. */
final class SmallDenseSolver {
    private SmallDenseSolver() {
    }

    static double[] solve(final double[][] matrix, final double[] rhs) {
        final int n = rhs.length;
        if (matrix.length != n) {
            throw new IllegalArgumentException("matrix and rhs dimensions differ");
        }
        final double[][] a = new double[n][n + 1];
        double scale = 0.0;
        for (int i = 0; i < n; i++) {
            if (matrix[i].length != n) {
                throw new IllegalArgumentException("matrix must be square");
            }
            for (int j = 0; j < n; j++) {
                a[i][j] = matrix[i][j];
                scale = Math.max(scale, Math.abs(a[i][j]));
            }
            a[i][n] = rhs[i];
        }
        if (!(scale > 0.0)) {
            if (n == 0) {
                return new double[0];
            }
            throw new IllegalArgumentException("singular electrode matrix");
        }
        for (int pivot = 0; pivot < n; pivot++) {
            int best = pivot;
            for (int row = pivot + 1; row < n; row++) {
                if (Math.abs(a[row][pivot]) > Math.abs(a[best][pivot])) {
                    best = row;
                }
            }
            if (Math.abs(a[best][pivot]) <= scale * 1.0e-14) {
                throw new IllegalArgumentException("singular electrode matrix");
            }
            final double[] swap = a[pivot];
            a[pivot] = a[best];
            a[best] = swap;
            final double diagonal = a[pivot][pivot];
            for (int column = pivot; column <= n; column++) {
                a[pivot][column] /= diagonal;
            }
            for (int row = 0; row < n; row++) {
                if (row == pivot) {
                    continue;
                }
                final double factor = a[row][pivot];
                if (factor == 0.0) {
                    continue;
                }
                for (int column = pivot; column <= n; column++) {
                    a[row][column] -= factor * a[pivot][column];
                }
            }
        }
        final double[] answer = new double[n];
        for (int i = 0; i < n; i++) {
            answer[i] = a[i][n];
        }
        return answer;
    }
}
