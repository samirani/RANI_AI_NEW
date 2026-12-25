
package com.rani.ai;

import android.content.Context;

import org.vosk.Model;
import org.vosk.Recognizer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public class VoskManager {

    private Model model;
    private Recognizer recognizer;

    public boolean loadModel(Context context) {
        try {
            File modelDir = new File(
                    context.getFilesDir(),
                    "model"
            );

            if (!modelDir.exists() || !modelDir.isDirectory()) {
                return false;
            }

            File amDir = new File(modelDir, "am");
            File confDir = new File(modelDir, "conf");
            File graphDir = new File(modelDir, "graph");

            if (!amDir.exists() ||
                !confDir.exists() ||
                !graphDir.exists()) {
                return false;
            }

            model = new Model(modelDir.getAbsolutePath());
            recognizer = new Recognizer(model, 16000.0f);

            return true;

        } catch (Exception e) {
            return false;
        }
    }

    public String processAudio(byte[] audioData, int length) {
        try {
            if (recognizer == null) {
                return "";
            }

            if (recognizer.acceptWaveForm(audioData, length)) {
                return recognizer.getResult();
            }

            return recognizer.getPartialResult();

        } catch (Exception e) {
            return "";
        }
    }

    public void close() {
        try {
            if (recognizer != null) {
                recognizer.close();
                recognizer = null;
            }

            if (model != null) {
                model.close();
                model = null;
            }
        } catch (Exception ignored) {
        }
    }
}
