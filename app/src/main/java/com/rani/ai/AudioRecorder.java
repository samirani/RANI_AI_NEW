package com.rani.ai;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.util.Log;

public class AudioRecorder {
    private static final String TAG = "RANI_AI_AUDIO";
    private static final int SAMPLE_RATE = 16000;
    private static final int READ_BUFFER_BYTES = 8192;
    public static final int ERROR_PERMISSION = -100;
    public static final int ERROR_INITIALIZATION = -101;
    public static final int ERROR_START = -102;

    private AudioRecord audioRecord;
    private volatile boolean recording = false;
    private Thread recordingThread;
    private volatile ErrorListener errorListener;

    public interface AudioCallback { void onAudioData(byte[] data, int length); }
    public interface ErrorListener { void onRecorderError(int errorCode); }

    public void setErrorListener(ErrorListener listener) {
        errorListener = listener;
    }

    public synchronized boolean isRecording() {
        AudioRecord recorder = audioRecord;
        return recording && recorder != null
                && recorder.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING;
    }

    public synchronized boolean start(AudioCallback callback) {
        if (callback == null) return false;
        if (isRecording()) return true;
        if (audioRecord != null || recordingThread != null) stop();

        AudioRecord recorder = null;
        try {
            int minimum = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (minimum <= 0) {
                notifyError(minimum);
                return false;
            }
            int recorderBuffer = Math.max(minimum * 2, READ_BUFFER_BYTES * 2);
            recorder = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, recorderBuffer);
            if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
                recorder.release();
                notifyError(ERROR_INITIALIZATION);
                return false;
            }

            recorder.startRecording();
            if (recorder.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                recorder.release();
                notifyError(ERROR_START);
                return false;
            }

            audioRecord = recorder;
            recording = true;
            final AudioRecord activeRecorder = recorder;
            recordingThread = new Thread(() -> {
                byte[] buffer = new byte[READ_BUFFER_BYTES];
                try {
                    while (recording && audioRecord == activeRecorder) {
                        int read = activeRecorder.read(buffer, 0, buffer.length);
                        if (read > 0 && recording) {
                            byte[] chunk = new byte[read];
                            System.arraycopy(buffer, 0, chunk, 0, read);
                            try {
                                callback.onAudioData(chunk, read);
                            } catch (Exception callbackError) {
                                Log.e(TAG, "Audio callback failed", callbackError);
                            }
                        } else if (read < 0) {
                            if (recording) notifyError(read);
                            break;
                        }
                    }
                } catch (SecurityException e) {
                    if (recording) notifyError(ERROR_PERMISSION);
                    Log.e(TAG, "Microphone permission was revoked while recording", e);
                } catch (Exception e) {
                    if (recording) notifyError(ERROR_START);
                    Log.e(TAG, "Audio capture thread failed", e);
                } finally {
                    recording = false;
                }
            }, "RaniAudioRecorder");
            recordingThread.start();
            return isRecording();
        } catch (SecurityException e) {
            if (recorder != null) try { recorder.release(); } catch (Exception ignored) { }
            notifyError(ERROR_PERMISSION);
            Log.e(TAG, "Microphone permission is unavailable", e);
            return false;
        } catch (Exception e) {
            if (recorder != null) try { recorder.release(); } catch (Exception ignored) { }
            notifyError(ERROR_START);
            Log.e(TAG, "Could not start AudioRecord", e);
            stop();
            return false;
        }
    }

    private void notifyError(int errorCode) {
        ErrorListener listener = errorListener;
        if (listener != null) {
            try { listener.onRecorderError(errorCode); } catch (Exception ignored) { }
        }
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
