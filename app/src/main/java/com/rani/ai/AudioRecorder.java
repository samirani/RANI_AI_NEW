package com.rani.ai;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

public class AudioRecorder {
    private static final int SAMPLE_RATE = 16000;
    private static final int READ_BUFFER_BYTES = 8192;
    private final Context context;
    private AudioRecord audioRecord;
    private volatile boolean recording = false;
    private Thread recordingThread;

    public AudioRecorder(Context context) { this.context = context.getApplicationContext(); }

    public interface AudioCallback { void onAudioData(byte[] data, int length); }
    public interface ErrorCallback { void onError(String stage, int code, Throwable error); }

    private volatile String lastError = "";

    public String getLastError() { return lastError; }

    public synchronized boolean start(AudioCallback callback, ErrorCallback errorCallback) {
        lastError = "";
        if (recording) return true;
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            lastError = "RECORD_AUDIO permission is not granted";
            notifyError(errorCallback, "permission", PackageManager.PERMISSION_DENIED, null);
            return false;
        }
        try {
            int minimum = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (minimum <= 0) {
                lastError = "AudioRecord.getMinBufferSize returned " + minimum;
                notifyError(errorCallback, "buffer_size", minimum, null);
                return false;
            }
            int recorderBuffer = Math.max(minimum * 2, READ_BUFFER_BYTES * 2);
            final AudioRecord recorder = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, recorderBuffer);
            if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
                recorder.release();
                lastError = "AudioRecord is not initialized";
                notifyError(errorCallback, "initialize", -1, null);
                return false;
            }
            audioRecord = recorder;
            recorder.startRecording();
            if (recorder.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                audioRecord = null;
                recorder.release();
                lastError = "AudioRecord did not enter RECORDSTATE_RECORDING";
                notifyError(errorCallback, "start_recording", -2, null);
                return false;
            }
            recording = true;
            recordingThread = new Thread(() -> {
                byte[] buffer = new byte[READ_BUFFER_BYTES];
                while (recording && audioRecord == recorder) {
                    int read;
                    try { read = recorder.read(buffer, 0, buffer.length); }
                    catch (Exception e) {
                        reportRecorderFailure(errorCallback, "read_exception", -3, e);
                        break;
                    }
                    if (read > 0 && recording) {
                        try {
                            byte[] chunk = new byte[read];
                            System.arraycopy(buffer, 0, chunk, 0, read);
                            callback.onAudioData(chunk, read);
                        } catch (Throwable callbackError) {
                            reportRecorderFailure(errorCallback, "audio_callback", -4, callbackError);
                            break;
                        }
                    } else if (read < 0) {
                        reportRecorderFailure(errorCallback, "read", read, null);
                        break;
                    }
                }
            }, "RaniAudioRecorder");
            recordingThread.start();
            return true;
        } catch (Exception e) {
            lastError = "AudioRecord start failed: " + e.getClass().getSimpleName() + ": " + e.getMessage();
            notifyError(errorCallback, "start_exception", -5, e);
            stop();
            return false;
        }
    }

    private void reportRecorderFailure(ErrorCallback callback, String stage, int code, Throwable error) {
        if (!recording) return;
        recording = false;
        lastError = stage + " (code=" + code + ")" +
                (error == null ? "" : ": " + error.getClass().getSimpleName() + ": " + error.getMessage());
        notifyError(callback, stage, code, error);
    }

    private void notifyError(ErrorCallback callback, String stage, int code, Throwable error) {
        if (callback == null) return;
        try { callback.onError(stage, code, error); } catch (Throwable ignored) { }
    }

    public synchronized void stop() {
        recording = false;
        AudioRecord recorder = audioRecord;
        audioRecord = null;
        if (recorder != null) {
            try {
                if (recorder.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) recorder.stop();
            } catch (Exception ignored) { }
        }
        Thread thread = recordingThread;
        recordingThread = null;
        if (thread != null && thread != Thread.currentThread()) {
            try { thread.join(1500); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        if (recorder != null) {
            try { recorder.release(); } catch (Exception ignored) { }
        }
    }
}