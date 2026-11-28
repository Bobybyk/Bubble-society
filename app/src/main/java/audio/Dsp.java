package audio;

/** Briques de synthèse : filtre, oscillateurs, bruit, conversions. Aucune allocation. */
final class Dsp {
    private Dsp() {}

    static final double SAMPLE_RATE = 44100;
    static final double TWO_PI = Math.PI * 2;

    static double midiToHz(double note) {
        return 440.0 * Math.pow(2, (note - 69) / 12.0);
    }

    /** Coefficient de décroissance exponentielle : l'amplitude est divisée par 1000 en {@code seconds}. */
    static double decay(double seconds) {
        return Math.exp(-6.9 / (seconds * SAMPLE_RATE));
    }

    /** Correction polyBLEP : adoucit les sauts des formes d'onde pour limiter le repliement. */
    static double blep(double t, double dt) {
        if (t < dt) {
            t /= dt;
            return t + t - t * t - 1;
        }
        if (t > 1 - dt) {
            t = (t - 1) / dt;
            return t * t + t + t + 1;
        }
        return 0;
    }

    /** Dent de scie en [-1 ; 1], phase en [0 ; 1[. */
    static double saw(double phase, double dt) {
        return 2 * phase - 1 - blep(phase, dt);
    }

    /** Onde rectangulaire de rapport cyclique {@code pw}. */
    static double pulse(double phase, double dt, double pw) {
        double p2 = phase + (1 - pw);
        if (p2 >= 1) {
            p2 -= 1;
        }
        return saw(phase, dt) - saw(p2, dt);
    }

    static double sine(double phase) {
        return Math.sin(TWO_PI * phase);
    }

    /** Saturation douce, proche de tanh, sans appel coûteux. */
    static double softClip(double x) {
        if (x > 3) {
            return 1;
        }
        if (x < -3) {
            return -1;
        }
        double x2 = x * x;
        return x * (27 + x2) / (27 + 9 * x2);
    }

    static double clamp(double x, double lo, double hi) {
        return x < lo ? lo : (x > hi ? hi : x);
    }

    /** Bruit blanc rapide (xorshift), une instance par instrument. */
    static final class Noise {
        private long s;

        Noise(long seed) {
            s = seed == 0 ? 0x9E3779B97F4A7C15L : seed;
        }

        double next() {
            s ^= s << 13;
            s ^= s >>> 7;
            s ^= s << 17;
            return (s >> 11) * 0x1.0p-52;
        }
    }

    /**
     * Filtre à variables d'état (topologie TPT) : passe-bas, passe-bande et passe-haut à la fois,
     * stable même quand la fréquence bouge vite.
     */
    static final class Svf {
        private double ic1;
        private double ic2;
        private double a1;
        private double a2;
        private double a3;
        private double k;
        double low;
        double band;
        double high;

        Svf set(double hz, double q) {
            hz = clamp(hz, 20, SAMPLE_RATE * 0.45);
            double g = Math.tan(Math.PI * hz / SAMPLE_RATE);
            k = 1 / q;
            a1 = 1 / (1 + g * (g + k));
            a2 = g * a1;
            a3 = g * a2;
            return this;
        }

        double process(double v0) {
            double v3 = v0 - ic2;
            double v1 = a1 * ic1 + a2 * v3;
            double v2 = ic2 + a2 * ic1 + a3 * v3;
            ic1 = 2 * v1 - ic1;
            ic2 = 2 * v2 - ic2;
            low = v2;
            band = v1;
            high = v0 - k * v1 - v2;
            return v2;
        }

        void reset() {
            ic1 = 0;
            ic2 = 0;
        }
    }

    /** Enveloppe attaque linéaire courte puis décroissance exponentielle. */
    static final class Env {
        private double value;
        private double attackStep;
        private double decayCoef;
        private boolean attacking;

        void trigger(double attackSeconds, double decaySeconds) {
            attackStep = 1 / Math.max(1, attackSeconds * SAMPLE_RATE);
            decayCoef = decay(decaySeconds);
            attacking = true;
        }

        double next() {
            if (attacking) {
                value += attackStep;
                if (value >= 1) {
                    value = 1;
                    attacking = false;
                }
            } else {
                value *= decayCoef;
            }
            return value;
        }

        double value() {
            return value;
        }

        boolean active() {
            return attacking || value > 1e-4;
        }
    }
}
