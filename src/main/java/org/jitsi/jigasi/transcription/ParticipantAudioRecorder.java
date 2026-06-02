/*
 * Jigasi, the JItsi GAteway to SIP.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */
package org.jitsi.jigasi.transcription;

import org.jitsi.utils.logging2.*;

import javax.media.format.*;
import java.io.*;
import java.time.*;
import java.time.temporal.*;

/**
 * Records the isolated PCM audio of a single {@link Participant} to per-speech-
 * burst WAV files. Bursts are delimited by gaps in packet arrival (a participant
 * stops being forwarded / mutes), so each file is contiguous single-speaker
 * audio stamped (in its name) with the wall-clock instant it started:
 *
 *   {confDir}/parts/{ISO-8601 instant}__{safeName}.wav
 *
 * The downstream summarizer attributes the speaker from the file name (100%,
 * no diarization) and the absolute time from the instant. Enabled by the
 * config property {@code org.jitsi.jigasi.transcription.RECORD_PER_PARTICIPANT}.
 *
 * Not thread-safe except via the {@code synchronized} public methods; writes are
 * expected to be driven from the single-threaded {@link Transcriber#executorService}.
 */
public class ParticipantAudioRecorder
{
    private final Logger logger;
    private final File partsDir;
    private final String safeName;
    private final int sampleRate;
    private final int channels;
    private final int bits;
    private final long gapNanos;

    private RandomAccessFile raf;
    private long dataBytes;
    private long lastWriteNanos;

    public ParticipantAudioRecorder(File confDir, String name, AudioFormat fmt,
                                    long gapMillis, Logger parentLogger)
    {
        this.logger = parentLogger.createChildLogger(ParticipantAudioRecorder.class.getName());
        this.partsDir = new File(confDir, "parts");
        this.safeName = sanitize(name);

        double sr = (fmt != null) ? fmt.getSampleRate() : 48000.0;
        this.sampleRate = (sr > 0) ? (int) Math.round(sr) : 48000;
        int ch = (fmt != null) ? fmt.getChannels() : 1;
        this.channels = (ch > 0) ? ch : 1;
        int b = (fmt != null) ? fmt.getSampleSizeInBits() : 16;
        this.bits = (b > 0) ? b : 16;
        this.gapNanos = gapMillis * 1_000_000L;
    }

    private static String sanitize(String name)
    {
        if (name == null || name.isEmpty())
        {
            return "Unknown";
        }
        // Keep letters/digits/._- (Cyrillic ok on UTF-8 fs), collapse the rest to '_'.
        // The summarizer maps '_' back to spaces; '__' is the instant/name separator.
        String s = name.trim().replaceAll("[^\\p{L}\\p{N}._-]+", "_");
        return s.isEmpty() ? "Unknown" : s;
    }

    /**
     * Append a packet of this participant's isolated PCM. Rolls to a new burst
     * file if more than {@code gapMillis} elapsed since the previous packet.
     */
    public synchronized void accept(byte[] audio)
    {
        if (audio == null || audio.length == 0)
        {
            return;
        }
        long now = System.nanoTime();
        try
        {
            if (raf != null && (now - lastWriteNanos) > gapNanos)
            {
                closeCurrent();
            }
            if (raf == null)
            {
                openNew();
            }
            raf.write(audio);
            dataBytes += audio.length;
            lastWriteNanos = now;
        }
        catch (IOException e)
        {
            logger.warn("per-participant recorder write failed: " + e.getMessage());
            closeQuietly();
        }
    }

    public synchronized void close()
    {
        try
        {
            closeCurrent();
        }
        catch (IOException e)
        {
            closeQuietly();
        }
    }

    private void openNew() throws IOException
    {
        if (!partsDir.exists())
        {
            partsDir.mkdirs();
        }
        String inst = Instant.now().truncatedTo(ChronoUnit.MILLIS).toString();
        File f = new File(partsDir, inst + "__" + safeName + ".wav");
        raf = new RandomAccessFile(f, "rw");
        raf.setLength(0);
        writeHeader(raf, 0);
        dataBytes = 0;
    }

    private void closeCurrent() throws IOException
    {
        if (raf == null)
        {
            return;
        }
        // patch RIFF/data sizes now that the burst length is known
        raf.seek(0);
        writeHeader(raf, dataBytes);
        raf.close();
        raf = null;
    }

    private void closeQuietly()
    {
        if (raf != null)
        {
            try { raf.close(); } catch (IOException ignore) { }
            raf = null;
        }
    }

    private void writeHeader(RandomAccessFile out, long dataLen) throws IOException
    {
        int byteRate = sampleRate * channels * bits / 8;
        int blockAlign = channels * bits / 8;
        out.writeBytes("RIFF");
        writeLE32(out, (int) (36 + dataLen));
        out.writeBytes("WAVE");
        out.writeBytes("fmt ");
        writeLE32(out, 16);          // PCM fmt chunk size
        writeLE16(out, 1);           // audio format = PCM
        writeLE16(out, channels);
        writeLE32(out, sampleRate);
        writeLE32(out, byteRate);
        writeLE16(out, blockAlign);
        writeLE16(out, bits);
        out.writeBytes("data");
        writeLE32(out, (int) dataLen);
    }

    private static void writeLE32(RandomAccessFile o, int v) throws IOException
    {
        o.write(v & 0xFF);
        o.write((v >> 8) & 0xFF);
        o.write((v >> 16) & 0xFF);
        o.write((v >> 24) & 0xFF);
    }

    private static void writeLE16(RandomAccessFile o, int v) throws IOException
    {
        o.write(v & 0xFF);
        o.write((v >> 8) & 0xFF);
    }
}
