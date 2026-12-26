
package com.rani.ai;

import android.content.Context;
import android.content.res.AssetManager;

import org.vosk.Model;
import org.vosk.Recognizer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.IOException;

public class VoskManager {

    private Model model;
    private Recognizer recognizer;

    public boolean loadModel(Context context) {
        try {
            File modelDir = new File(
                    context.getFilesDir(), "model"
            );

            File requiredModel =
                    new File(modelDir, "am/final.mdl");

            File requiredGraph =
                    new File(modelDir, "graph/HCLr.fst");

            if (!requiredModel.isFile()
                    || !requiredGraph.isFile()) {

                if (modelDir.exists()) {
                    deleteDirectory(modelDir);
                }

                if (!copyAssetFolder(
                        context.getAssets(),
                        "model",
                        modelDir)) {
                    return false;
                }
            }

            if (!requiredModel.isFile()
                    || !requiredGraph.isFile()) {
                return false;
            }

            model = new Model(modelDir.getAbsolutePath());
            recognizer = new Recognizer(model, 16000.0f);

            return true;

        } catch (Exception e) {
            close();
            return false;
        }
    }

    private boolean copyAssetFolder(
            AssetManager assets,
            String assetPath,
            File destination) throws IOException {

        String[] children = assets.list(assetPath);

        if (children == null) return false;

        if (!destination.exists() && !destination.mkdirs()) {
            return false;
        }

        if (children.length == 0) {
            return copyAssetFile(
                    assets, assetPath, destination
            );
        }

        for (String child : children) {

            String childPath = assetPath + "/" + child;
            File childFile = new File(destination, child);

            String[] sub = assets.list(childPath);

            if (sub != null && sub.length > 0) {

                if (!copyAssetFolder(
                        assets, childPath, childFile)) {
                    return false;
                }

            } else {

                if (!copyAssetFile(
                        assets, childPath, childFile)) {
                    return false;
                }
            }
        }

        return true;
    }

    private boolean copyAssetFile(
            AssetManager assets,
            String path,
            File destination) throws IOException {

        File parent = destination.getParentFile();

        if (parent != null
                && !parent.exists()
                && !parent.mkdirs()) {
            return false;
        }

        try (InputStream input = assets.open(path);
             FileOutputStream output =
                     new FileOutputStream(destination)) {

            byte[] buffer = new byte[8192];
            int count;

            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }

            output.flush();
            return true;
        }
    }

    private void deleteDirectory(File directory) {

        if (directory == null || !directory.exists()) {
            return;
        }

        File[] children = directory.listFiles();

        if (children != null) {
            for (File child : children) {
                if (child.isDirectory()) {
                    deleteDirectory(child);
                } else {
                    child.delete();
                }
            }
        }

        directory.delete();
    }

    public String processAudio(
            byte[] audioData, int length) {

        try {
            if (recognizer == null) return "";

            if (recognizer.acceptWaveForm(
                    audioData, length)) {

                return recognizer.getResult();
            }

            return recognizer.getPartialResult();

        } catch (Exception e) {
            return "";
        }
    }

    public void resetRecognizer() {
        try {
            if (recognizer != null) {
                recognizer.reset();
            }
        } catch (Exception ignored) {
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
