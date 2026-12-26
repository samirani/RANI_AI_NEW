package com.rani.ai;

import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;

import org.vosk.Model;
import org.vosk.Recognizer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.IOException;

public class VoskManager {
    private static final String TAG = "RANI_VOSK";
    private static final String[] REQUIRED_FILES = {
            "am/final.mdl",
            "conf/mfcc.conf",
            "conf/model.conf",
            "graph/Gr.fst",
            "graph/HCLr.fst",
            "graph/disambig_tid.int",
            "graph/word_boundary.int",
            "ivector/final.dubm",
            "ivector/final.ie",
            "ivector/final.ie.id",
            "ivector/final.mat",
            "ivector/global_cmvn.stats",
            "ivector/online_cmvn.conf",
            "ivector/splice.conf"
    };

    private Model model;
    private Recognizer recognizer;

    public synchronized boolean loadModel(Context context) {
        close();
        File modelDir = new File(context.getFilesDir(), "model");
        try {
            if (!isModelComplete(modelDir)) {
                Log.i(TAG, "Model files are incomplete; extracting the complete Persian model.");
                deleteDirectory(modelDir);
                if (!copyAssetFolder(context.getAssets(), "model", modelDir)) {
                    Log.e(TAG, "Could not copy model assets.");
                    deleteDirectory(modelDir);
                    return false;
                }
                if (!areRequiredFilesPresent(modelDir)) {
                    Log.e(TAG, "Model extraction finished but required files are missing.");
                    deleteDirectory(modelDir);
                    return false;
                }
                File marker = new File(modelDir, ".rani_model_ready");
                if (!marker.createNewFile() && !marker.isFile()) {
                    Log.e(TAG, "Could not create model completion marker.");
                    deleteDirectory(modelDir);
                    return false;
                }
            }

            model = new Model(modelDir.getAbsolutePath());
            recognizer = new Recognizer(model, 16000.0f);
            recognizer.setWords(true);
            Log.i(TAG, "Persian Vosk model loaded successfully from " + modelDir.getAbsolutePath());
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Persian Vosk model load failed.", e);
            close();
            return false;
        }
    }

    private boolean isModelComplete(File dir) {
        return dir != null
                && new File(dir, ".rani_model_ready").isFile()
                && areRequiredFilesPresent(dir);
    }

    private boolean areRequiredFilesPresent(File dir) {
        if (dir == null || !dir.isDirectory()) return false;
        for (String relative : REQUIRED_FILES) {
            File file = new File(dir, relative);
            if (!file.isFile() || file.length() == 0) {
                Log.w(TAG, "Missing model file: " + relative);
                return false;
            }
        }
        return true;
    }

    private boolean copyAssetFolder(AssetManager assets, String assetPath, File destination) throws IOException {
        String[] children = assets.list(assetPath);
        if (children == null) return false;
        if (!destination.exists() && !destination.mkdirs()) return false;
        if (children.length == 0) return copyAssetFile(assets, assetPath, destination);
        for (String child : children) {
            String childPath = assetPath + "/" + child;
            File childFile = new File(destination, child);
            String[] sub = assets.list(childPath);
            if (sub != null && sub.length > 0) {
                if (!copyAssetFolder(assets, childPath, childFile)) return false;
            } else if (!copyAssetFile(assets, childPath, childFile)) {
                return false;
            }
        }
        return true;
    }

    private boolean copyAssetFile(AssetManager assets, String path, File destination) throws IOException {
        File parent = destination.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) return false;
        try (InputStream input = assets.open(path); FileOutputStream output = new FileOutputStream(destination)) {
            byte[] buffer = new byte[16384];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            output.flush();
            return destination.isFile() && destination.length() > 0;
        }
    }

    private void deleteDirectory(File directory) {
        if (directory == null || !directory.exists()) return;
        File[] children = directory.listFiles();
        if (children != null) {
            for (File child : children) {
                if (child.isDirectory()) deleteDirectory(child);
                else if (!child.delete()) Log.w(TAG, "Could not delete " + child.getAbsolutePath());
            }
        }
        if (!directory.delete()) Log.w(TAG, "Could not delete directory " + directory.getAbsolutePath());
    }

    public synchronized String processAudio(byte[] audioData, int length) {
        try {
            if (recognizer == null || audioData == null || length <= 0) return "";
            if (recognizer.acceptWaveForm(audioData, length)) return recognizer.getResult();
            return recognizer.getPartialResult();
        } catch (Exception e) {
            Log.e(TAG, "Audio recognition failed.", e);
            return "";
        }
    }

    public synchronized void resetRecognizer() {
        try {
            if (recognizer != null) recognizer.reset();
        } catch (Exception e) {
            Log.w(TAG, "Could not reset recognizer.", e);
        }
    }

    public synchronized void close() {
        try {
            if (recognizer != null) {
                recognizer.close();
                recognizer = null;
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not close recognizer.", e);
        }
        try {
            if (model != null) {
                model.close();
                model = null;
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not close model.", e);
        }
    }
}