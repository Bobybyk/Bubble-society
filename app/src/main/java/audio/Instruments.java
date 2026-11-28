package audio;

import audio.Dsp.Env;
import audio.Dsp.Noise;
import audio.Dsp.Svf;

/**
 * Instruments du synthétiseur. Chacun produit un échantillon stéréo par appel à {@code next()}
 * (champs {@code l} et {@code r}) ; {@code control()} met à jour les filtres une fois par bloc.
 * Toutes les voix sont créées une fois pour toutes : rien n'est alloué pendant le jeu.
 */
final class Instruments {
    private Instruments() {}

    static final double SR = Dsp.SAMPLE_RATE;

    /** Nappe sombre : trois notes, deux dents de scie désaccordées par note (gauche et droite). */
    static final class Pad {
        private final double[] freq = new double[3];
        private final double[] target = new double[3];
        private final double[] phL = new double[3];
        private final double[] phR = new double[3];
        private double phSub;
        private final Svf fl = new Svf();
        private final Svf fr = new Svf();
        double l;
        double r;
        double gain;

        Pad() {
            fl.set(400, 0.8);
            fr.set(400, 0.8);
            // phases décalées pour éviter un pic au démarrage
            for (int i = 0; i < 3; i++) {
                phL[i] = 0.31 * i;
                phR[i] = 0.57 * i + 0.2;
            }
        }

        /** Nouvel accord : les notes glissent vers leur cible. */
        void chord(double n0, double n1, double n2) {
            target[0] = Dsp.midiToHz(n0);
            target[1] = Dsp.midiToHz(n1);
            target[2] = Dsp.midiToHz(n2);
            for (int i = 0; i < 3; i++) {
                if (freq[i] == 0) {
                    freq[i] = target[i];
                }
            }
        }

        void control(double cutoff) {
            fl.set(cutoff, 0.9);
            fr.set(cutoff * 1.04, 0.9);
        }

        void next() {
            double sl = 0;
            double sr = 0;
            for (int i = 0; i < 3; i++) {
                freq[i] += (target[i] - freq[i]) * 0.0004;
                double dl = freq[i] * 0.9958 / SR;
                double dr = freq[i] * 1.0042 / SR;
                phL[i] += dl;
                if (phL[i] >= 1) {
                    phL[i] -= 1;
                }
                phR[i] += dr;
                if (phR[i] >= 1) {
                    phR[i] -= 1;
                }
                sl += Dsp.saw(phL[i], dl);
                sr += Dsp.saw(phR[i], dr);
            }
            phSub += freq[0] * 0.5 / SR;
            if (phSub >= 1) {
                phSub -= 1;
            }
            double sub = Dsp.sine(phSub) * 0.8;
            l = (fl.process(sl * 0.33) + sub * 0.5) * gain;
            r = (fr.process(sr * 0.33) + sub * 0.5) * gain;
        }
    }

    /** Basse pulsée : dent de scie et sous-oscillateur, filtre résonant qui claque à chaque note. */
    static final class Bass {
        private double freq = 55;
        private double ph;
        private double phSub;
        private final Env amp = new Env();
        private final Env fenv = new Env();
        private final Svf f = new Svf();
        private double base = 200;
        private double velocity;
        double out;

        void trigger(double note, double vel, double length) {
            freq = Dsp.midiToHz(note);
            velocity = vel;
            amp.trigger(0.002, length);
            fenv.trigger(0.001, 0.09);
        }

        void control(double baseCutoff) {
            base = baseCutoff;
            f.set(base + 2200 * fenv.value() * velocity, 2.6);
        }

        void next() {
            double dt = freq / SR;
            ph += dt;
            if (ph >= 1) {
                ph -= 1;
            }
            phSub += dt * 0.5;
            if (phSub >= 1) {
                phSub -= 1;
            }
            fenv.next();
            double a = amp.next();
            double s = Dsp.saw(ph, dt) * 0.7 + Dsp.pulse(phSub, dt * 0.5, 0.5) * 0.35;
            out = Dsp.softClip(f.process(s) * 1.6) * a * velocity;
        }
    }

    /** Grosse caisse : sinus dont la hauteur tombe très vite, petit clic d'attaque. */
    static final class Kick {
        private double ph;
        private final Env amp = new Env();
        private final Env pitch = new Env();
        private final Env click = new Env();
        private final Noise noise = new Noise(11);
        private double velocity;
        double out;

        void trigger(double vel) {
            velocity = vel;
            amp.trigger(0.001, 0.42);
            pitch.trigger(0.0005, 0.06);
            click.trigger(0.0002, 0.006);
        }

        void next() {
            double hz = 44 + 140 * pitch.next();
            ph += hz / SR;
            if (ph >= 1) {
                ph -= 1;
            }
            double a = amp.next();
            out = (Dsp.softClip(Dsp.sine(ph) * 1.4) * a + noise.next() * click.next() * 0.25)
                    * velocity;
        }
    }

    /** Charleston : bruit filtré passe-haut, fermé ou ouvert. */
    static final class Hat {
        private final Noise noise = new Noise(23);
        private final Env amp = new Env();
        private final Svf f = new Svf().set(7500, 0.9);
        private double velocity;
        double out;

        void trigger(double vel, boolean open) {
            velocity = vel;
            amp.trigger(0.0005, open ? 0.22 : 0.035);
        }

        void next() {
            f.process(noise.next());
            out = f.high * amp.next() * velocity;
        }
    }

    /** Clap : trois éclats de bruit rapprochés puis une queue, filtré passe-bande. */
    static final class Clap {
        private final Noise noise = new Noise(37);
        private final Env amp = new Env();
        private final Svf f = new Svf().set(1500, 1.4);
        private int sinceTrigger = Integer.MAX_VALUE;
        private double velocity;
        double out;

        void trigger(double vel) {
            velocity = vel;
            sinceTrigger = 0;
            amp.trigger(0.0005, 0.012);
        }

        void next() {
            if (sinceTrigger < 4000) {
                sinceTrigger++;
                if (sinceTrigger == 441 || sinceTrigger == 882) {
                    amp.trigger(0.0005, 0.012);
                } else if (sinceTrigger == 1323) {
                    amp.trigger(0.0005, 0.2);
                }
            }
            f.process(noise.next());
            out = f.band * amp.next() * velocity * 2.2;
        }
    }

    /** Arpège : voix rectangulaires courtes, filtre qui se referme. */
    static final class Arp {
        private static final int VOICES = 4;
        private final double[] freq = new double[VOICES];
        private final double[] ph = new double[VOICES];
        private final double[] vel = new double[VOICES];
        private final Env[] amp = new Env[VOICES];
        private final Env[] fenv = new Env[VOICES];
        private final Svf[] f = new Svf[VOICES];
        private int nextVoice;
        private double brightness = 0.3;
        double out;

        Arp() {
            for (int i = 0; i < VOICES; i++) {
                amp[i] = new Env();
                fenv[i] = new Env();
                f[i] = new Svf().set(1000, 1.2);
            }
        }

        void trigger(double note, double velocity, double decay) {
            int v = nextVoice;
            nextVoice = (nextVoice + 1) % VOICES;
            freq[v] = Dsp.midiToHz(note);
            vel[v] = velocity;
            amp[v].trigger(0.003, decay);
            fenv[v].trigger(0.001, decay * 0.6);
        }

        void control(double bright) {
            brightness = bright;
            for (int i = 0; i < VOICES; i++) {
                f[i].set(500 + (900 + 3500 * brightness) * fenv[i].value(), 1.6);
            }
        }

        void next() {
            double s = 0;
            for (int i = 0; i < VOICES; i++) {
                if (!amp[i].active()) {
                    continue;
                }
                double dt = freq[i] / SR;
                ph[i] += dt;
                if (ph[i] >= 1) {
                    ph[i] -= 1;
                }
                fenv[i].next();
                s += f[i].process(Dsp.pulse(ph[i], dt, 0.32)) * amp[i].next() * vel[i];
            }
            out = s;
        }
    }

    /** Lead des moments intenses : deux dents de scie, attaque lente, vibrato. */
    static final class Lead {
        private double freq = 440;
        private double target = 440;
        private double phA;
        private double phB;
        private double vib;
        private final Env amp = new Env();
        private final Svf f = new Svf().set(1800, 1.1);
        private double velocity;
        double out;

        void trigger(double note, double vel, double length) {
            target = Dsp.midiToHz(note);
            if (!amp.active()) {
                freq = target;
            }
            velocity = vel;
            amp.trigger(0.04, length);
        }

        void control(double cutoff) {
            f.set(cutoff, 1.3);
        }

        void next() {
            freq += (target - freq) * 0.002;
            vib += 5.2 / SR;
            if (vib >= 1) {
                vib -= 1;
            }
            double hz = freq * (1 + 0.004 * Dsp.sine(vib));
            double da = hz * 0.997 / SR;
            double db = hz * 1.003 / SR;
            phA += da;
            if (phA >= 1) {
                phA -= 1;
            }
            phB += db;
            if (phB >= 1) {
                phB -= 1;
            }
            double s = (Dsp.saw(phA, da) + Dsp.saw(phB, db)) * 0.5;
            out = f.process(s) * amp.next() * velocity;
        }
    }

    /** Stab des coups : accord de dents de scie très court. */
    static final class Stab {
        private static final int VOICES = 2;
        private final double[][] freq = new double[VOICES][3];
        private final double[][] ph = new double[VOICES][3];
        private final double[] vel = new double[VOICES];
        private final Env[] amp = new Env[VOICES];
        private final Env[] fenv = new Env[VOICES];
        private final Svf[] f = new Svf[VOICES];
        private int nextVoice;
        double out;

        Stab() {
            for (int i = 0; i < VOICES; i++) {
                amp[i] = new Env();
                fenv[i] = new Env();
                f[i] = new Svf().set(2000, 1.5);
            }
        }

        void trigger(double n0, double n1, double n2, double velocity) {
            int v = nextVoice;
            nextVoice = (nextVoice + 1) % VOICES;
            freq[v][0] = Dsp.midiToHz(n0);
            freq[v][1] = Dsp.midiToHz(n1);
            freq[v][2] = Dsp.midiToHz(n2);
            vel[v] = velocity;
            amp[v].trigger(0.001, 0.16);
            fenv[v].trigger(0.001, 0.07);
        }

        void control() {
            for (int i = 0; i < VOICES; i++) {
                f[i].set(350 + 4200 * fenv[i].value(), 1.8);
            }
        }

        void next() {
            double s = 0;
            for (int i = 0; i < VOICES; i++) {
                if (!amp[i].active()) {
                    continue;
                }
                double sum = 0;
                for (int k = 0; k < 3; k++) {
                    double dt = freq[i][k] / SR;
                    ph[i][k] += dt;
                    if (ph[i][k] >= 1) {
                        ph[i][k] -= 1;
                    }
                    sum += Dsp.saw(ph[i][k], dt);
                }
                fenv[i].next();
                s += f[i].process(sum * 0.33) * amp[i].next() * vel[i];
            }
            out = s;
        }
    }

    /**
     * Synthèse FM à deux opérateurs : cloches des conversions (rapport harmonique ou non) et
     * frappes métalliques sur les murs.
     */
    static final class Fm {
        private final int voices;
        private final double[] freq;
        private final double[] ratio;
        private final double[] index;
        private final double[] phC;
        private final double[] phM;
        private final double[] vel;
        private final double[] noiseMix;
        private final Env[] amp;
        private final Env[] modEnv;
        private final Noise noise = new Noise(53);
        private int nextVoice;
        double out;

        Fm(int voices) {
            this.voices = voices;
            freq = new double[voices];
            ratio = new double[voices];
            index = new double[voices];
            phC = new double[voices];
            phM = new double[voices];
            vel = new double[voices];
            noiseMix = new double[voices];
            amp = new Env[voices];
            modEnv = new Env[voices];
            for (int i = 0; i < voices; i++) {
                amp[i] = new Env();
                modEnv[i] = new Env();
            }
        }

        void trigger(
                double note,
                double modRatio,
                double modIndex,
                double decay,
                double modDecay,
                double noise,
                double velocity) {
            int v = nextVoice;
            nextVoice = (nextVoice + 1) % voices;
            freq[v] = Dsp.midiToHz(note);
            ratio[v] = modRatio;
            index[v] = modIndex;
            vel[v] = velocity;
            noiseMix[v] = noise;
            phC[v] = 0;
            phM[v] = 0;
            amp[v].trigger(0.001, decay);
            modEnv[v].trigger(0.001, modDecay);
        }

        void next() {
            double s = 0;
            double n = noise.next();
            for (int i = 0; i < voices; i++) {
                if (!amp[i].active()) {
                    continue;
                }
                phM[i] += freq[i] * ratio[i] / SR;
                if (phM[i] >= 1) {
                    phM[i] -= Math.floor(phM[i]);
                }
                phC[i] += freq[i] / SR;
                if (phC[i] >= 1) {
                    phC[i] -= 1;
                }
                double me = modEnv[i].next();
                double mod = Dsp.sine(phM[i]) * index[i] * me;
                double a = amp[i].next();
                s += (Math.sin(Dsp.TWO_PI * phC[i] + mod) + n * noiseMix[i] * me) * a * vel[i];
            }
            out = s;
        }
    }

    /** Effondrement d'un mur : impact grave qui descend, bruit qui se referme. */
    static final class Boom {
        private double ph;
        private final Env amp = new Env();
        private final Env pitch = new Env();
        private final Env noiseEnv = new Env();
        private final Noise noise = new Noise(71);
        private final Svf f = new Svf();
        private double velocity;
        double out;

        void trigger(double vel) {
            velocity = vel;
            amp.trigger(0.002, 1.8);
            pitch.trigger(0.001, 0.9);
            noiseEnv.trigger(0.003, 1.2);
        }

        void control() {
            f.set(80 + 3500 * noiseEnv.value() * noiseEnv.value(), 1.0);
        }

        void next() {
            double hz = 27 + 60 * pitch.next();
            ph += hz / SR;
            if (ph >= 1) {
                ph -= 1;
            }
            double ne = noiseEnv.next();
            double body = Dsp.softClip(Dsp.sine(ph) * 2.0) * amp.next();
            out = (body + f.process(noise.next()) * ne * 0.7) * velocity;
        }
    }

    /** Mort d'une boule : petit sinus qui chute d'une octave. */
    static final class Blip {
        private static final int VOICES = 3;
        private final double[] freq = new double[VOICES];
        private final double[] ph = new double[VOICES];
        private final double[] vel = new double[VOICES];
        private final Env[] amp = new Env[VOICES];
        private int nextVoice;
        private static final double FALL = Math.pow(0.5, 1 / (0.35 * SR));
        double out;

        Blip() {
            for (int i = 0; i < VOICES; i++) {
                amp[i] = new Env();
            }
        }

        void trigger(double note, double velocity) {
            int v = nextVoice;
            nextVoice = (nextVoice + 1) % VOICES;
            freq[v] = Dsp.midiToHz(note);
            vel[v] = velocity;
            amp[v].trigger(0.002, 0.4);
        }

        void next() {
            double s = 0;
            for (int i = 0; i < VOICES; i++) {
                if (!amp[i].active()) {
                    continue;
                }
                freq[i] *= FALL;
                ph[i] += freq[i] / SR;
                if (ph[i] >= 1) {
                    ph[i] -= 1;
                }
                s += Dsp.sine(ph[i]) * amp[i].next() * vel[i];
            }
            out = s;
        }
    }
}
