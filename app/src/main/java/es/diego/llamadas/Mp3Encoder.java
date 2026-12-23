/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * Android PCM adapter for jump3r. Module wiring adapted from LameEncoder by Ken Händel.
 * jump3r / LAME contributors and source are included under third_party/.
 */
package es.diego.llamadas;

import de.sciss.jump3r.mp3.*;
import de.sciss.jump3r.mpg.Common;
import de.sciss.jump3r.mpg.Interface;
import de.sciss.jump3r.mpg.MPGLib;
import java.io.IOException;

/** Uses the PCM encoder directly; does not load desktop Java Sound classes on Android. */
final class Mp3Encoder implements AutoCloseable {
    private final Lame lame = new Lame();
    private final LameGlobalFlags flags;
    Mp3Encoder() throws IOException {
        GainAnalysis gain = new GainAnalysis();
        BitStream bits = new BitStream();
        Presets presets = new Presets();
        QuantizePVT privateQuantize = new QuantizePVT();
        Quantize quantize = new Quantize();
        VBRTag tags = new VBRTag();
        Version version = new Version();
        ID3Tag id3 = new ID3Tag();
        Reservoir reservoir = new Reservoir();
        Takehiro takehiro = new Takehiro();
        MPGLib mpg = new MPGLib();
        Interface decoder = new Interface();
        Common common = new Common();
        lame.setModules(gain, bits, presets, privateQuantize, quantize, tags, version, id3, mpg);
        bits.setModules(gain, mpg, version, tags);
        id3.setModules(bits, version); presets.setModules(lame);
        quantize.setModules(bits, reservoir, privateQuantize, takehiro);
        privateQuantize.setModules(takehiro, reservoir, lame.enc.psy);
        reservoir.setModules(bits); takehiro.setModules(privateQuantize);
        tags.setModules(lame, bits, version);
        mpg.setModules(decoder, common); decoder.setModules(tags, common);
        flags = lame.lame_init();
        flags.num_channels = 2;
        flags.in_samplerate = 48000; flags.out_samplerate = 48000;
        flags.mode = MPEGMode.JOINT_STEREO;
        flags.brate = 96; flags.quality = 5;
        flags.bWriteVbrTag = false; flags.findReplayGain = false;
        flags.write_id3tag_automatic = false;
        id3.id3tag_init(flags);
        if (lame.lame_init_params(flags) < 0) { lame.lame_close(flags); throw new IOException("No se pudo preparar el codificador MP3"); }
    }
    int encode(int[] left, int[] right, int frames, byte[] output) throws IOException {
        int size = lame.lame_encode_buffer_int(flags, left, right, frames, output, 0, output.length);
        if (size < 0) throw new IOException("Error al comprimir el audio: " + size);
        return size;
    }
    int finish(byte[] output) throws IOException {
        int size = lame.lame_encode_flush(flags, output, 0, output.length);
        if (size < 0) throw new IOException("No se pudo finalizar el MP3: " + size);
        return size;
    }
    @Override public void close() { lame.lame_close(flags); }
}
