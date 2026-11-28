package audio;

import audio.Dsp.Svf;

/** Écho ping-pong et réverbération, tampons alloués une fois. */
final class Effects {
    private Effects() {}

    /** Écho qui alterne gauche et droite, assourdi à chaque répétition. */
    static final class PingPong {
        private final float[] bufL;
        private final float[] bufR;
        private final int length;
        private int pos;
        private final Svf damp = new Svf().set(2600, 0.7);
        double feedback = 0.38;
        double l;
        double r;

        PingPong(int samples) {
            length = samples;
            bufL = new float[samples];
            bufR = new float[samples];
        }

        void process(double in) {
            double dl = bufL[pos];
            double dr = bufR[pos];
            // l'entrée part à gauche, la gauche repasse à droite, la droite revient à gauche
            bufL[pos] = (float) (in + damp.process(dr) * feedback);
            bufR[pos] = (float) (dl);
            pos++;
            if (pos == length) {
                pos = 0;
            }
            l = dl;
            r = dr;
        }
    }

    /**
     * Réverbération de Schroeder (huit filtres en peigne amortis et deux passe-tout par canal),
     * dans l'esprit de Freeverb. Les longueurs diffèrent entre gauche et droite pour l'espace.
     */
    static final class Reverb {
        private static final int[] COMBS = {1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617};
        private static final int[] ALLPASSES = {556, 441};
        private static final int SPREAD = 23;
        private final float[][] combL = new float[COMBS.length][];
        private final float[][] combR = new float[COMBS.length][];
        private final int[] combPosL = new int[COMBS.length];
        private final int[] combPosR = new int[COMBS.length];
        private final double[] storeL = new double[COMBS.length];
        private final double[] storeR = new double[COMBS.length];
        private final float[][] apL = new float[ALLPASSES.length][];
        private final float[][] apR = new float[ALLPASSES.length][];
        private final int[] apPosL = new int[ALLPASSES.length];
        private final int[] apPosR = new int[ALLPASSES.length];
        double room = 0.86;
        double damping = 0.35;
        double l;
        double r;

        Reverb() {
            for (int i = 0; i < COMBS.length; i++) {
                combL[i] = new float[COMBS[i]];
                combR[i] = new float[COMBS[i] + SPREAD];
            }
            for (int i = 0; i < ALLPASSES.length; i++) {
                apL[i] = new float[ALLPASSES[i]];
                apR[i] = new float[ALLPASSES[i] + SPREAD];
            }
        }

        void process(double in) {
            double input = in * 0.015;
            double outL = 0;
            double outR = 0;
            for (int i = 0; i < COMBS.length; i++) {
                float[] bl = combL[i];
                float[] br = combR[i];
                int pl = combPosL[i];
                int pr = combPosR[i];
                double yl = bl[pl];
                double yr = br[pr];
                storeL[i] = yl * (1 - damping) + storeL[i] * damping;
                storeR[i] = yr * (1 - damping) + storeR[i] * damping;
                bl[pl] = (float) (input + storeL[i] * room);
                br[pr] = (float) (input + storeR[i] * room);
                combPosL[i] = pl + 1 == bl.length ? 0 : pl + 1;
                combPosR[i] = pr + 1 == br.length ? 0 : pr + 1;
                outL += yl;
                outR += yr;
            }
            for (int i = 0; i < ALLPASSES.length; i++) {
                outL = allpass(apL[i], apPosL, i, outL);
                outR = allpass(apR[i], apPosR, i, outR);
            }
            l = outL;
            r = outR;
        }

        private static double allpass(float[] buf, int[] posArr, int i, double in) {
            int p = posArr[i];
            double b = buf[p];
            buf[p] = (float) (in + b * 0.5);
            posArr[i] = p + 1 == buf.length ? 0 : p + 1;
            return b - in;
        }
    }
}
