package com.rani.ai;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

public class AudioRecorder {
    private final Context appContext;
    private static final int SAMPLE_RATE = 16000;
    private static final int READ_BUFFER_BYTES = 8192;
    private AudioRecord audioRecord;
    private volatile boolean recording = false;
    private Thread recordingThread;

    public AudioRecorder(Context context) {
        appContext = context.getApplicationContext();
    }

    public interface AudioCallback {
        void onAudioData(byte[] data, int length);
        default void onError(int errorCode) { }
    }

    public synchronized boolean start(AudioCallback callback) {
        if (appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) return false;
        if (recording) return true;
        AudioRecord candidate = null;
        try {
            int minimum = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (minimum <= 0) return false;
            int recorderBuffer = Math.max(minimum * 2, READ_BUFFER_BYTES * 2);
            candidate = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, recorderBuffer);
            if (candidate.getState() != AudioRecord.STATE_INITIALIZED) {
                candidate.release();
                candidate = null;
                return false;
            }
            candidate.startRecording();
            if (candidate.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                candidate.release();
                candidate = null;
                return false;
            }
            final AudioRecord recorder = candidate;
            audioRecord = recorder;
            recording = true;
            recordingThread = new Thread(() -> {
                byte[] buffer = new byte[READ_BUFFER_BYTES];
                int errorCode = 0;
                try {
                    while (recording && audioRecord == recorder) {
                        int read;
                        try { read = recorder.read(buffer, 0, buffer.length); }
                        catch (Exception e) {
                            errorCode = AudioRecord.ERROR;
                            break;
                        }
                        if (read > 0 && recording) {
                            try {
                                byte[] chunk = new byte[read];
                                System.arraycopy(buffer, 0, chunk, 0, read);
                                callback.onAudioData(chunk, read);
                            } catch (Exception ignored) { }
                        } else if (read < 0) {
                            errorCode = read;
                            break;
                        }
                    }
                } finally {
                    boolean unexpectedExit;
                    synchronized (AudioRecorder.this) {
                        unexpectedExit = recording && audioRecord == recorder;
                        if (audioRecord == recorder) {
                            recording = false;
                            audioRecord = null;
                            recordingThread = null;
                        }
                    }
                    if (unexpectedExit) {
                        try { recorder.release(); } catch (Exception ignored) { }
                        try { callback.onError(errorCode == 0 ? AudioRecord.ERROR : errorCode); }
                        catch (Exception ignored) { }
                    }
                }
            }, "RaniAudioRecorder");
            recordingThread.start();
            return true;
        } catch (Exception e) {
            if (candidate != null && candidate != audioRecord) {
                try { candidate.release(); } catch (Exception ignored) { }
            }
            stop();
            return false;
        }
    }

    public void stop() {
        AudioRecord recorder;
        Thread thread;
        synchronized (this) {
            recording = false;
            recorder = audioRecord;
            audioRecord = null;
            thread = recordingThread;
            recordingThread = null;
        }
        if (recorder != null) {
            try {
                if (recorder.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) recorder.stop();
            } catch (Exception ignored) { }
        }
        if (thread != null && thread != Thread.currentThread()) {
            try { thread.join(1500); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        if (recorder != null) {
            try { recorder.release(); } catch (Exception ignored) { }
        }
    }
}