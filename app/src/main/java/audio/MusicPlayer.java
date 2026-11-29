package audio;

import static org.lwjgl.openal.AL10.AL_BUFFERS_PROCESSED;
import static org.lwjgl.openal.AL10.AL_FORMAT_STEREO16;
import static org.lwjgl.openal.AL10.AL_GAIN;
import static org.lwjgl.openal.AL10.AL_PLAYING;
import static org.lwjgl.openal.AL10.AL_SOURCE_STATE;
import static org.lwjgl.openal.AL10.alBufferData;
import static org.lwjgl.openal.AL10.alDeleteBuffers;
import static org.lwjgl.openal.AL10.alDeleteSources;
import static org.lwjgl.openal.AL10.alGenBuffers;
import static org.lwjgl.openal.AL10.alGenSources;
import static org.lwjgl.openal.AL10.alGetSourcei;
import static org.lwjgl.openal.AL10.alSourcePlay;
import static org.lwjgl.openal.AL10.alSourceQueueBuffers;
import static org.lwjgl.openal.AL10.alSourceStop;
import static org.lwjgl.openal.AL10.alSourceUnqueueBuffers;
import static org.lwjgl.openal.AL10.alSourcef;
import static org.lwjgl.openal.ALC10.ALC_DEVICE_SPECIFIER;
import static org.lwjgl.openal.ALC10.alcCloseDevice;
import static org.lwjgl.openal.ALC10.alcCreateContext;
import static org.lwjgl.openal.ALC10.alcDestroyContext;
import static org.lwjgl.openal.ALC10.alcGetString;
import static org.lwjgl.openal.ALC10.alcMakeContextCurrent;
import static org.lwjgl.openal.ALC10.alcOpenDevice;

import application.log.Logs;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALCCapabilities;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

/**
 * Joue la musique en continu par OpenAL : une source, quatre tampons de 1024 échantillons qui
 * tournent (environ 90 ms de latence). Tout se passe sur un thread dédié, qui ouvre et ferme
 * lui-même le périphérique. Sans carte son, le jeu continue en silence.
 */
public final class MusicPlayer extends Thread {

    private static final Logger LOG = Logs.get("audio");

    private static final int BUFFERS = 4;
    private static final int FRAMES = 1024;

    private final MusicEngine engine;
    private volatile boolean running = true;
    /** nombre de fois où la lecture s'est interrompue faute de tampon prêt */
    private int underruns;

    public MusicPlayer(MusicEngine engine) {
        this.engine = engine;
        setName("music");
        setDaemon(true);
        setPriority(Thread.MAX_PRIORITY);
    }

    /** Demande l'arrêt et attend la fermeture du périphérique. */
    public void shutdown() {
        running = false;
        try {
            join(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void run() {
        try {
            play();
        } catch (Throwable t) {
            // natives OpenAL absentes ou périphérique refusé : le jeu continue sans musique
            LOG.warn("Musique coupée : OpenAL indisponible ({})", t.toString());
            LOG.debug("Détail de l'erreur OpenAL", t);
        }
    }

    private void play() {
        long device = alcOpenDevice((ByteBuffer) null);
        if (device == 0) {
            LOG.warn("Musique coupée : aucun périphérique audio");
            return;
        }
        LOG.info(
                "Musique : sortie sur {} ({} Hz, {} tampons de {} trames)",
                alcGetString(device, ALC_DEVICE_SPECIFIER),
                MusicEngine.SAMPLE_RATE,
                BUFFERS,
                FRAMES);
        long context = alcCreateContext(device, (IntBuffer) null);
        alcMakeContextCurrent(context);
        ALCCapabilities alcCaps = ALC.createCapabilities(device);
        AL.createCapabilities(alcCaps);

        int source = alGenSources();
        int[] buffers = new int[BUFFERS];
        alGenBuffers(buffers);
        alSourcef(source, AL_GAIN, 1f);

        float[] mix = new float[FRAMES * 2];
        ShortBuffer pcm = MemoryUtil.memAllocShort(FRAMES * 2);
        try {
            for (int b : buffers) {
                fill(b, mix, pcm);
            }
            alSourceQueueBuffers(source, buffers);
            alSourcePlay(source);

            while (running) {
                int processed = alGetSourcei(source, AL_BUFFERS_PROCESSED);
                while (processed-- > 0) {
                    int b = alSourceUnqueueBuffers(source);
                    fill(b, mix, pcm);
                    alSourceQueueBuffers(source, b);
                }
                if (alGetSourcei(source, AL_SOURCE_STATE) != AL_PLAYING) {
                    // le thread a pris du retard : on relance la lecture
                    underruns++;
                    LOG.debug("Musique : tampons vides, lecture relancée ({} fois)", underruns);
                    alSourcePlay(source);
                }
                try {
                    Thread.sleep(5);
                } catch (InterruptedException e) {
                    break;
                }
            }
        } finally {
            LOG.debug("Musique arrêtée ({} relances de lecture)", underruns);
            alSourceStop(source);
            alDeleteSources(source);
            alDeleteBuffers(buffers);
            MemoryUtil.memFree(pcm);
            alcMakeContextCurrent(0);
            alcDestroyContext(context);
            alcCloseDevice(device);
        }
    }

    private void fill(int buffer, float[] mix, ShortBuffer pcm) {
        engine.render(mix, FRAMES);
        pcm.clear();
        for (float v : mix) {
            pcm.put((short) (v * 32767));
        }
        pcm.flip();
        alBufferData(buffer, AL_FORMAT_STEREO16, pcm, MusicEngine.SAMPLE_RATE);
    }
}
