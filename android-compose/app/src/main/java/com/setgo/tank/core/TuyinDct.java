package com.setgo.tank.core;

/**
 * 正交 8x8 II 型 DCT 及其逆（与 src/dct.js 一致）。
 * v1.0.31：新增扁平数组版本 dct2dFlat / idct2dFlat（调用方复用缓冲，零分配），
 * 计算顺序与原 dct1d 累加顺序完全一致，结果逐位不变；旧 double[][] 接口保留兼容。
 */
public final class TuyinDct {
    private static final int N = TuyinConstants.BLOCK_SIZE;
    private static final double SCALE_DC = Math.sqrt(1.0 / N);
    private static final double SCALE_AC = Math.sqrt(2.0 / N);
    private static final double[][] COS = buildCos();
    private static final double[] SCALE = buildScale();

    private static double[][] buildCos() {
        double[][] t = new double[N][N];
        for (int k = 0; k < N; k++) {
            for (int n = 0; n < N; n++) {
                t[k][n] = Math.cos(Math.PI * (2 * n + 1) * k / (2.0 * N));
            }
        }
        return t;
    }

    private static double[] buildScale() {
        double[] s = new double[N];
        for (int k = 0; k < N; k++) s[k] = k == 0 ? SCALE_DC : SCALE_AC;
        return s;
    }

    private TuyinDct() { }

    public static double[] dct1d(double[] input) {
        double[] out = new double[N];
        for (int k = 0; k < N; k++) {
            double sum = 0;
            double[] row = COS[k];
            for (int n = 0; n < N; n++) sum += input[n] * row[n];
            out[k] = sum * SCALE[k];
        }
        return out;
    }

    public static double[] idct1d(double[] input) {
        double[] out = new double[N];
        for (int n = 0; n < N; n++) {
            double sum = 0;
            for (int k = 0; k < N; k++) {
                sum += SCALE[k] * input[k] * COS[k][n];
            }
            out[n] = sum;
        }
        return out;
    }

    /** 扁平 8x8 正变换：in/out/tmp 均为长度 64 的行优先数组（out[k*8+j]，k 纵向频率、j 横向频率）。 */
    public static void dct2dFlat(double[] in, double[] out, double[] tmp) {
        // 行方向：tmp[i*8 + k] = Σ_n in[i*8+n] * COS[k][n] * SCALE[k]
        for (int i = 0; i < N; i++) {
            int row = i * N;
            for (int k = 0; k < N; k++) {
                double[] c = COS[k];
                double sum = 0;
                for (int n = 0; n < N; n++) sum += in[row + n] * c[n];
                tmp[row + k] = sum * SCALE[k];
            }
        }
        // 列方向：out[k*8 + j] = Σ_i tmp[i*8+j] * COS[k][i] * SCALE[k]
        for (int k = 0; k < N; k++) {
            double[] c = COS[k];
            double sk = SCALE[k];
            int orow = k * N;
            for (int j = 0; j < N; j++) {
                double sum = 0;
                for (int i = 0; i < N; i++) sum += tmp[i * N + j] * c[i];
                out[orow + j] = sum * sk;
            }
        }
    }

    /** 扁平 8x8 逆变换：in/out/tmp 均为长度 64 的行优先数组。 */
    public static void idct2dFlat(double[] in, double[] out, double[] tmp) {
        // 列方向：tmp[i*8 + j] = Σ_k SCALE[k] * in[k*8+j] * COS[k][i]
        for (int i = 0; i < N; i++) {
            int trow = i * N;
            for (int j = 0; j < N; j++) {
                double sum = 0;
                for (int k = 0; k < N; k++) {
                    sum += SCALE[k] * in[k * N + j] * COS[k][i];
                }
                tmp[trow + j] = sum;
            }
        }
        // 行方向：out[i*8 + n] = Σ_k SCALE[k] * tmp[i*8+k] * COS[k][n]
        for (int i = 0; i < N; i++) {
            int row = i * N;
            for (int n = 0; n < N; n++) {
                double sum = 0;
                for (int k = 0; k < N; k++) {
                    sum += SCALE[k] * tmp[row + k] * COS[k][n];
                }
                out[row + n] = sum;
            }
        }
    }

    public static double[][] dct2d(double[][] block) {
        double[] in = new double[N * N];
        for (int i = 0; i < N; i++) {
            System.arraycopy(block[i], 0, in, i * N, N);
        }
        double[] out = new double[N * N];
        dct2dFlat(in, out, new double[N * N]);
        double[][] res = new double[N][N];
        for (int i = 0; i < N; i++) {
            System.arraycopy(out, i * N, res[i], 0, N);
        }
        return res;
    }

    public static double[][] idct2d(double[][] block) {
        double[] in = new double[N * N];
        for (int i = 0; i < N; i++) {
            System.arraycopy(block[i], 0, in, i * N, N);
        }
        double[] out = new double[N * N];
        idct2dFlat(in, out, new double[N * N]);
        double[][] res = new double[N][N];
        for (int i = 0; i < N; i++) {
            System.arraycopy(out, i * N, res[i], 0, N);
        }
        return res;
    }
}