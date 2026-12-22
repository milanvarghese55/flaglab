package dev.flaglab.engine;

/**
 * Numerical distribution functions used by the analysis engine.
 */
public final class Distributions {

    private Distributions() {
    }

    public static double normalCdf(double z) {
        return 0.5 * (1.0 + erf(z / Math.sqrt(2.0)));
    }

    public static double twoSidedNormalPValue(double z) {
        double p = 2.0 * (1.0 - normalCdf(Math.abs(z)));
        if (p < 0.0) {
            return 0.0;
        }
        if (p > 1.0) {
            return 1.0;
        }
        return p;
    }

    /**
     * Acklam's inverse normal CDF approximation, refined with one Halley step.
     */
    public static double normalQuantile(double p) {
        if (p <= 0.0 || p >= 1.0) {
            throw new IllegalArgumentException("p must be in (0, 1)");
        }

        final double[] a = {
                -3.969683028665376e+01, 2.209460984245205e+02, -2.759285104469687e+02,
                1.383577518672690e+02, -3.066479806614716e+01, 2.506628277459239e+00
        };
        final double[] b = {
                -5.447609879822406e+01, 1.615858368580409e+02, -1.556989798598866e+02,
                6.680131188771972e+01, -1.328068155288572e+01
        };
        final double[] c = {
                -7.784894002430293e-03, -3.223964580411365e-01, -2.400758277161838e+00,
                -2.549732539343734e+00, 4.374664141464968e+00, 2.938163982698783e+00
        };
        final double[] d = {
                7.784695709041462e-03, 3.224671290700398e-01, 2.445134137142996e+00,
                3.754408661907416e+00
        };

        final double plow = 0.02425;
        final double phigh = 1.0 - plow;
        double q;
        double r;
        double x;

        if (p < plow) {
            q = Math.sqrt(-2.0 * Math.log(p));
            x = (((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5])
                    / ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1.0);
        } else if (p > phigh) {
            q = Math.sqrt(-2.0 * Math.log(1.0 - p));
            x = -(((((c[0] * q + c[1]) * q + c[2]) * q + c[3]) * q + c[4]) * q + c[5])
                    / ((((d[0] * q + d[1]) * q + d[2]) * q + d[3]) * q + 1.0);
        } else {
            q = p - 0.5;
            r = q * q;
            x = (((((a[0] * r + a[1]) * r + a[2]) * r + a[3]) * r + a[4]) * r + a[5]) * q
                    / (((((b[0] * r + b[1]) * r + b[2]) * r + b[3]) * r + b[4]) * r + 1.0);
        }

        double e = normalCdf(x) - p;
        double u = e * Math.sqrt(2.0 * Math.PI) * Math.exp(x * x / 2.0);
        return x - u / (1.0 + x * u / 2.0);
    }

    public static double chiSquareSurvival(double chiSquare, int degreesOfFreedom) {
        if (degreesOfFreedom <= 0) {
            throw new IllegalArgumentException("degrees of freedom must be positive");
        }
        if (chiSquare <= 0.0) {
            return 1.0;
        }
        double p = 1.0 - regularizedGammaP(degreesOfFreedom / 2.0, chiSquare / 2.0);
        if (p < 0.0) {
            return 0.0;
        }
        if (p > 1.0) {
            return 1.0;
        }
        return p;
    }

    /**
     * Abramowitz and Stegun 7.1.26 erf approximation (|error| &lt; 1.5e-7).
     */
    static double erf(double x) {
        double sign = Math.signum(x);
        double abs = Math.abs(x);
        double t = 1.0 / (1.0 + 0.3275911 * abs);
        double y = 1.0 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592)
                * t * Math.exp(-abs * abs);
        return sign * y;
    }

    static double regularizedGammaP(double s, double x) {
        if (x < 0.0 || s <= 0.0) {
            throw new IllegalArgumentException("invalid gamma arguments");
        }
        if (x == 0.0) {
            return 0.0;
        }
        if (x < s + 1.0) {
            return gammaSeries(s, x);
        }
        return 1.0 - gammaContinuedFraction(s, x);
    }

    private static double gammaSeries(double s, double x) {
        double sum = 1.0 / s;
        double term = sum;
        for (int n = 1; n < 200; n++) {
            term *= x / (s + n);
            sum += term;
            if (Math.abs(term) < Math.abs(sum) * 1e-14) {
                break;
            }
        }
        return sum * Math.exp(-x + s * Math.log(x) - logGamma(s));
    }

    private static double gammaContinuedFraction(double s, double x) {
        double b = x + 1.0 - s;
        double c = 1.0 / 1e-30;
        double d = 1.0 / b;
        double h = d;
        for (int i = 1; i < 200; i++) {
            double an = -i * (i - s);
            b += 2.0;
            d = an * d + b;
            if (Math.abs(d) < 1e-30) {
                d = 1e-30;
            }
            c = b + an / c;
            if (Math.abs(c) < 1e-30) {
                c = 1e-30;
            }
            d = 1.0 / d;
            double delta = d * c;
            h *= delta;
            if (Math.abs(delta - 1.0) < 1e-14) {
                break;
            }
        }
        return Math.exp(-x + s * Math.log(x) - logGamma(s)) * h;
    }

    static double logGamma(double x) {
        double[] cof = {
                76.18009172947146, -86.50532032941677, 24.01409824083091,
                -1.231739572450155, 0.1208650973866179e-2, -0.5395239384953e-5
        };
        double y = x;
        double tmp = x + 5.5;
        tmp -= (x + 0.5) * Math.log(tmp);
        double ser = 1.000000000190015;
        for (double c : cof) {
            y += 1.0;
            ser += c / y;
        }
        return -tmp + Math.log(2.5066282746310005 * ser / x);
    }
}
