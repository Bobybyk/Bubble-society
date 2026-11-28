package audio;

import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;

/** Écrit un fichier WAV PCM 16 bits stéréo, pour écouter une partie rendue hors ligne. */
public final class WavWriter implements Closeable {
    private final Path path;
    private final OutputStream out;
    private final byte[] chunk = new byte[8192];
    private long dataBytes = 0;

    public WavWriter(Path path) throws IOException {
        this.path = path;
        this.out = new BufferedOutputStream(Files.newOutputStream(path));
        out.write(new byte[44]); // en-tête complété à la fermeture
    }

    /** Ajoute des échantillons stéréo entrelacés en [-1 ; 1]. */
    public void write(float[] interleaved, int frames) throws IOException {
        int n = frames * 2;
        int pos = 0;
        for (int i = 0; i < n; i++) {
            int v = (int) Math.round(Dsp.clamp(interleaved[i], -1, 1) * 32767);
            chunk[pos++] = (byte) v;
            chunk[pos++] = (byte) (v >> 8);
            if (pos == chunk.length) {
                out.write(chunk, 0, pos);
                pos = 0;
            }
        }
        out.write(chunk, 0, pos);
        dataBytes += n * 2L;
    }

    @Override
    public void close() throws IOException {
        out.close();
        try (RandomAccessFile f = new RandomAccessFile(path.toFile(), "rw")) {
            int rate = MusicEngine.SAMPLE_RATE;
            f.writeBytes("RIFF");
            f.writeInt(Integer.reverseBytes((int) (36 + dataBytes)));
            f.writeBytes("WAVEfmt ");
            f.writeInt(Integer.reverseBytes(16));
            f.writeShort(Short.reverseBytes((short) 1));
            f.writeShort(Short.reverseBytes((short) 2));
            f.writeInt(Integer.reverseBytes(rate));
            f.writeInt(Integer.reverseBytes(rate * 4));
            f.writeShort(Short.reverseBytes((short) 4));
            f.writeShort(Short.reverseBytes((short) 16));
            f.writeBytes("data");
            f.writeInt(Integer.reverseBytes((int) dataBytes));
        }
    }
}
