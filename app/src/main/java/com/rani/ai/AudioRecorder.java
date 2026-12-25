
package com.rani.ai;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

public class AudioRecorder {

    private static final int SAMPLE_RATE = 16000;

    private AudioRecord audioRecord;
    private boolean recording = false;
    private Thread recordingThread;

    public interface AudioCallback {
        void onAudioData(byte[] data, int length);
    }

    public boolean start(AudioCallback callback) {
        try {
            int bufferSize = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
            );

            if (bufferSize <= 0) {
                return false;
            }

            audioRecord = new AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize * 2
            );

            if (audioRecord.getState() != AudioRecord.STATE_INITIALIZED) {
                audioRecord.release();
                audioRecord = null;
                return false;
            }

            audioRecord.startRecording();
            recording = true;

            recordingThread = new Thread(() -> {
                byte[] buffer = new byte[bufferSize];

                while (recording) {
                    int read = audioRecord.read(
                            buffer, 0, buffer.length
                    );

                    if (read > 0) {
                        callback.onAudioData(buffer.clone(), read);
                    }
                }
            });

            recordingThread.start();
            return true;

        } catch (Exception e) {
            stop();
            return false;
        }
    }

    public void stop() {
        recording = false;

        if (recordingThread != null) {
            try {
                recordingThread.join(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            recordingThread = null;
        }

        if (audioRecord != null) {
            try {
                if (audioRecord.getRecordingState()
                        == AudioRecord.RECORDSTATE_RECORDING) {
                    audioRecord.stop();
                }
            } catch (Exception ignored) {
            }

            audioRecord.release();
            audioRecord = null;
        }
    }
}
