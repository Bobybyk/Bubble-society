package audio;

import audio.Effects.PingPong;
import audio.Effects.Reverb;
import audio.Instruments.Arp;
import audio.Instruments.Bass;
import audio.Instruments.Blip;
import audio.Instruments.Boom;
import audio.Instruments.Clap;
import audio.Instruments.Fm;
import audio.Instruments.Hat;
import audio.Instruments.Kick;
import audio.Instruments.Lead;
import audio.Instruments.Pad;
import audio.Instruments.Stab;

/**
 * Musique générative : un chef d'orchestre qui avance sur une grille de doubles croches et un
 * synthétiseur qui joue ce qu'il décide.
 *
 * <p>Les événements du jeu ne jouent jamais un son directement. Ils sont comptés par {@link
 * MusicEvents}, relevés à chaque double croche, puis :
 *
 * <ul>
 *   <li>font monter une <b>intensité</b> lissée (0 à 1) qui décide des couches présentes ; les
 *       couches n'entrent et ne sortent qu'en début de mesure, comme dans un morceau composé ;
 *   <li>déclenchent des <b>accents</b> calés sur la grille, au plus un par instrument et par pas,
 *       toujours pris dans l'accord en cours (ré mineur).
 * </ul>
 *
 * <p>Toutes les voix et tous les tampons sont créés dans le constructeur ; {@link #render} n'alloue
 * rien. Un seul thread doit appeler {@link #render}.
 */
public final class MusicEngine {

    public static final int SAMPLE_RATE = (int) Dsp.SAMPLE_RATE;
    /** CHOIX : tempo de la darksynth, entre la pulsation lourde et la course. */
    public static final double BPM = 118;

    private static final double SAMPLES_PER_STEP = Dsp.SAMPLE_RATE * 60 / BPM / 4;
    private static final int CONTROL_BLOCK = 32;

    /**
     * Accords : trois notes de nappe (voicings proches pour que la nappe glisse) puis la
     * fondamentale de la basse. CHOIX : ré mineur naturel au calme, ré mineur harmonique (la majeur)
     * quand la tension monte.
     */
    private static final int[][] CHORDS = {
        {50, 53, 57, 38}, // ré mineur
        {50, 53, 58, 34}, // si bémol
        {48, 53, 57, 41}, // fa
        {48, 52, 55, 36}, // do
        {50, 55, 58, 43}, // sol mineur
        {49, 52, 57, 45}, // la majeur
    };

    private static final int[] CALM = {0, 1, 2, 3};
    private static final int[] TENSE = {0, 1, 4, 5};
    /** ordre des notes de l'arpège dans l'accord (0 à 3, 3 = fondamentale à l'octave) */
    private static final int[] ARP_ORDER = {0, 1, 2, 3, 2, 1, 2, 3};
    /** mélodie du lead sur deux mesures : pas, note de l'accord, durée en secondes */
    private static final double[][] LEAD_PHRASE = {
        {0, 2, 1.1}, {6, 1, 0.45}, {10, 0, 0.7}, {16, 1, 1.0}, {24, 2, 0.5}, {28, 3, 0.45},
    };

    private final MusicEvents events;

    private final Pad pad = new Pad();
    private final Bass bass = new Bass();
    private final Kick kick = new Kick();
    private final Hat hat = new Hat();
    private final Clap clap = new Clap();
    private final Arp arp = new Arp();
    private final Lead lead = new Lead();
    private final Stab stab = new Stab();
    private final Fm bells = new Fm(4);
    private final Fm metal = new Fm(3);
    private final Boom boom = new Boom();
    private final Blip blip = new Blip();
    private final PingPong delay = new PingPong((int) (SAMPLES_PER_STEP * 3));
    private final Reverb reverb = new Reverb();

    // horloge
    private double untilStep = 0;
    private long step = -1;
    private int controlCountdown = 0;
    private long samples = 0;

    // harmonie
    private int[] progression = CALM;
    private int chordSlot = 0;
    private int[] chord = CHORDS[0];
    private int arpPos = 0;

    // ambiance
    private double intensity = 0;
    private double fightRate = 0;
    private double wallRate = 0;
    private double lfo = 0;
    private double duck = 1;
    private static final double DUCK_RECOVER = 1 - Math.exp(-1 / (0.16 * Dsp.SAMPLE_RATE));

    // couches, décidées en début de mesure
    private boolean bassOn;
    private boolean bass16;
    private boolean hatsOn;
    private boolean hats16;
    private boolean openHats;
    private boolean kickOn;
    private boolean clapOn;
    private boolean leadOn;

    // accents en attente du prochain pas autorisé
    private int pendingHits;
    private int pendingDamage;
    private int pendingToRed;
    private int pendingToGood;
    private int pendingWall;
    private int pendingDown;
    private int pendingDeath;
    private double arpCredits;

    private volatile float volume = 0.8f;

    public MusicEngine(MusicEvents events) {
        this.events = events;
        pad.chord(chord[0], chord[1], chord[2]);
    }

    /** Volume général, 0 à 1. Peut être appelé depuis n'importe quel thread. */
    public void setVolume(float v) {
        volume = (float) Dsp.clamp(v, 0, 1);
    }

    /** Intensité courante, 0 à 1 (pour le débogage et les tests). */
    public double intensity() {
        return intensity;
    }

    /**
     * Calcule {@code frames} échantillons stéréo entrelacés (gauche, droite) dans {@code out}, en
     * [-1 ; 1].
     */
    public void render(float[] out, int frames) {
        double master = volume;
        for (int i = 0; i < frames; i++) {
            if (untilStep <= 0) {
                onStep();
                untilStep += SAMPLES_PER_STEP;
            }
            untilStep--;
            if (controlCountdown-- <= 0) {
                control();
                controlCountdown = CONTROL_BLOCK;
            }
            samples++;

            duck += (1 - duck) * DUCK_RECOVER;
            double pump = 1 - 0.55 * (1 - duck);

            pad.next();
            bass.next();
            kick.next();
            hat.next();
            clap.next();
            arp.next();
            lead.next();
            stab.next();
            bells.next();
            metal.next();
            boom.next();
            blip.next();

            double center =
                    bass.out * 0.42 * pump
                            + kick.out * 0.85
                            + clap.out * 0.3
                            + stab.out * 0.26
                            + boom.out * 0.75
                            + arp.out * 0.24
                            + lead.out * 0.24;
            double l = center + pad.l * pump + hat.out * 0.12 + metal.out * 0.22 + blip.out * 0.1;
            double r = center + pad.r * pump + hat.out * 0.18 + metal.out * 0.12 + blip.out * 0.16;

            delay.process(arp.out * 0.3 + lead.out * 0.28 + bells.out * 0.25 + metal.out * 0.1);
            reverb.process(
                    clap.out * 0.5
                            + arp.out * 0.2
                            + lead.out * 0.35
                            + stab.out * 0.25
                            + bells.out * 0.6
                            + metal.out * 0.35
                            + boom.out * 0.6
                            + blip.out * 0.5
                            + (pad.l + pad.r) * 0.15);
            l += delay.l * 0.7 + reverb.l + bells.out * 0.18;
            r += delay.r * 0.7 + reverb.r + bells.out * 0.18;

            // fondu d'entrée de deux secondes
            double fade = samples < 2 * Dsp.SAMPLE_RATE ? samples / (2 * Dsp.SAMPLE_RATE) : 1;
            out[2 * i] = (float) Dsp.softClip(l * master * fade);
            out[2 * i + 1] = (float) Dsp.softClip(r * master * fade);
        }
    }

    // ------------------------------------------------------------------ contrôle (par bloc)

    private void control() {
        lfo += CONTROL_BLOCK / Dsp.SAMPLE_RATE * 0.06;
        if (lfo >= 1) {
            lfo -= 1;
        }
        double i = intensity;
        pad.gain = 0.16 + 0.08 * i;
        pad.control(200 + 2400 * Math.pow(i, 1.6) + 140 * (1 + Dsp.sine(lfo)));
        bass.control(110 + 700 * i);
        arp.control(i);
        lead.control(1200 + 1800 * i);
        stab.control();
        boom.control();
    }

    // ------------------------------------------------------------------ chef d'orchestre

    private void onStep() {
        step++;
        int s16 = (int) (step % 16);
        int s32 = (int) (step % 32);

        if (s32 == 0) {
            if (step % 128 == 0) {
                // CHOIX : la suite tendue (la majeur) n'arrive qu'en début de cycle de 8 mesures
                progression = intensity > 0.6 ? TENSE : CALM;
            }
            chordSlot = (int) ((step / 32) % progression.length);
            chord = CHORDS[progression[chordSlot]];
            pad.chord(chord[0], chord[1], chord[2]);
        }

        readEvents();
        if (s16 == 0) {
            updateLayers();
        }
        playGroove(s16, s32);
        playAccents(s16);
    }

    private void readEvents() {
        int spawns = events.take(MusicEvents.SPAWN);
        int hits = events.take(MusicEvents.RED_HIT) + events.take(MusicEvents.YELLOW_HIT);
        int damage = events.take(MusicEvents.DAMAGE);
        int walls = events.take(MusicEvents.WALL_HIT);
        int downs = events.take(MusicEvents.WALL_DOWN);
        pendingHits += hits;
        pendingDamage += damage;
        pendingToRed = Math.min(2, pendingToRed + events.take(MusicEvents.TO_RED));
        pendingToGood = Math.min(2, pendingToGood + events.take(MusicEvents.TO_GOOD));
        pendingWall += walls;
        pendingDown += downs;
        pendingDeath = Math.min(1, pendingDeath + events.take(MusicEvents.DEATH));

        // taux lissés : environ 6 fois le nombre d'événements par seconde en régime établi
        fightRate = fightRate * 0.98 + hits;
        wallRate = wallRate * 0.98 + walls;

        int pop = events.population();
        double popLevel = Math.min(1, pop / 60.0);
        double fightLevel = Math.min(1, fightRate / 30);
        double wallLevel = Math.min(1, wallRate / 15);
        double target =
                0.05
                        + 0.2 * popLevel
                        + 0.32 * events.redShare()
                        + 0.25 * events.fightShare()
                        + 0.25 * fightLevel
                        + 0.18 * wallLevel;
        target = Dsp.clamp(target, 0, 1);
        // monte vite (quelques secondes), redescend lentement (une vingtaine de secondes)
        intensity += (target - intensity) * (target > intensity ? 0.05 : 0.01);
        if (downs > 0) {
            intensity = Math.min(1, intensity + 0.12);
        }

        // la vie nourrit l'arpège : apparitions, coups, boules qui bougent
        double life = pop > 0 ? 0.08 + events.movingShare() * 0.12 : 0;
        arpCredits += spawns * 0.7 + Math.min(2, hits) * 0.25 + life;
        if (intensity > 0.55) {
            arpCredits += (intensity - 0.55) * 1.6;
        }
        arpCredits = Math.min(3, arpCredits);
    }

    /** Entrée et sortie des couches, avec une marge pour ne pas clignoter autour d'un seuil. */
    private void updateLayers() {
        double i = intensity;
        bassOn = layer(bassOn, i, 0.12);
        bass16 = layer(bass16, i, 0.48);
        hatsOn = layer(hatsOn, i, 0.2);
        hats16 = layer(hats16, i, 0.6);
        openHats = layer(openHats, i, 0.7);
        kickOn = layer(kickOn, i, 0.32);
        clapOn = layer(clapOn, i, 0.5);
        leadOn = layer(leadOn, i, 0.78);
    }

    private static boolean layer(boolean on, double i, double threshold) {
        return on ? i > threshold - 0.06 : i > threshold;
    }

    private void playGroove(int s16, int s32) {
        double i = intensity;
        boolean beat = s16 % 4 == 0;
        boolean offEighth = s16 % 4 == 2;

        if (kickOn && (beat || (i > 0.85 && s16 == 14))) {
            kick.trigger(beat ? 1.0 : 0.6);
            duck = 0;
        }
        if (clapOn && (s16 == 4 || s16 == 12)) {
            clap.trigger(0.8);
        }
        if (hatsOn) {
            if (openHats && offEighth) {
                hat.trigger(0.55, true);
            } else if (offEighth) {
                hat.trigger(0.6, false);
            } else if (s16 % 2 == 0) {
                hat.trigger(0.28, false);
            } else if (hats16) {
                hat.trigger(0.22, false);
            }
        }
        if (bassOn) {
            int root = chord[3];
            if (bass16) {
                // basse roulante en doubles croches, octave sur les contretemps
                int note = s16 % 4 == 2 ? root + 12 : root;
                if (s32 >= 30) {
                    // approche de l'accord suivant
                    note = CHORDS[progression[(chordSlot + 1) % progression.length]][3];
                }
                bass.trigger(note, s16 % 2 == 0 ? 0.95 : 0.7, 0.11);
            } else if (offEighth || s16 == 0) {
                bass.trigger(root, 0.85, 0.22);
            }
        }

        // arpège : une note par pas au plus, en croches tant que l'intensité reste basse
        boolean arpStep = i > 0.45 || s16 % 2 == 0;
        if (arpStep && arpCredits >= 1) {
            arpCredits -= 1;
            int k = ARP_ORDER[arpPos++ % ARP_ORDER.length];
            int note = k == 3 ? chord[0] + 12 : chord[k];
            note += i > 0.7 ? 24 : 12;
            arp.trigger(note, 0.3 + 0.35 * i, 0.12 + 0.18 * (1 - i));
        }

        if (leadOn) {
            for (double[] n : LEAD_PHRASE) {
                if ((int) n[0] == s32) {
                    int k = (int) n[1];
                    int note = (k == 3 ? chord[0] + 12 : chord[k]) + 24;
                    lead.trigger(note, 0.55, n[2]);
                }
            }
        }
    }

    private void playAccents(int s16) {
        // coups : stab syncopé (deux par mesure, trois si les coups font mal), plus fort avec les
        // dégâts
        boolean stabStep = s16 == 6 || s16 == 14 || (s16 == 10 && pendingDamage >= 15);
        if (pendingHits > 0 && stabStep) {
            double vel = 0.3 + Math.min(0.5, pendingDamage / 30.0);
            stab.trigger(chord[0] + 12, chord[1] + 12, chord[2] + 12, vel);
            pendingHits = 0;
            pendingDamage = 0;
        }
        // conversions : cloche grave et inharmonique vers le rouge, claire vers le bleu ou le vert
        if (pendingToRed > 0 && s16 % 4 == 0) {
            bells.trigger(chord[0] - 12, 1.41, 3.5, 1.8, 0.6, 0, 0.45);
            pendingToRed--;
        } else if (pendingToGood > 0 && s16 % 4 == 2) {
            bells.trigger(chord[2] + 24, 2.0, 1.6, 1.3, 0.4, 0, 0.22);
            pendingToGood--;
        }
        // murs : frappe métallique sur les doubles croches impaires, effondrement sur le temps
        if (pendingWall > 0 && s16 % 2 == 1) {
            double vel = Math.min(0.5, 0.25 + pendingWall * 0.05);
            metal.trigger(chord[3] + 24 + (s16 % 4 == 3 ? 7 : 0), 2.76, 5, 0.25, 0.05, 0.4, vel);
            pendingWall = 0;
        }
        if (pendingDown > 0 && s16 % 4 == 0) {
            boom.trigger(0.9);
            metal.trigger(chord[3] + 12, 1.73, 8, 1.2, 0.3, 0.6, 0.5);
            pendingDown = 0;
        }
        // morts : petite chute discrète, une par demi-mesure au plus
        if (pendingDeath > 0 && s16 % 8 == 6) {
            blip.trigger(chord[0] + 24, 0.5);
            pendingDeath = 0;
        }
    }
}
