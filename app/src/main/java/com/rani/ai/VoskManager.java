package com.rani.ai;

import android.content.Context;
import android.content.res.AssetManager;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.SpeakerModel;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class VoskManager {
    private static final String SPEAKER_MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-spk-0.4.zip";
    private Model model;
    private SpeakerModel speakerModel;
    private Recognizer recognizer;
    private boolean speakerReady = false;

    public synchronized boolean loadModel(Context context) {
        try {
            File modelDir = new File(context.getFilesDir(), "model");
            File requiredModel = new File(modelDir, "am/final.mdl");
            File requiredGraph = new File(modelDir, "graph/HCLr.fst");
            if (!requiredModel.isFile() || !requiredGraph.isFile()) {
                if (modelDir.exists()) deleteDirectory(modelDir);
                if (!copyAssetFolder(context.getAssets(), "model", modelDir)) return false;
            }
            if (!requiredModel.isFile() || !requiredGraph.isFile()) return false;
            model = new Model(modelDir.getAbsolutePath());

            File spkDir = new File(context.getFilesDir(), "speaker-model");
            if (!validSpeakerModel(spkDir)) {
                if (spkDir.exists()) deleteDirectory(spkDir);
                try { downloadAndExtractSpeakerModel(spkDir); }
                catch (Exception downloadError) { speakerReady = false; }
            }
            if (validSpeakerModel(spkDir)) {
                try {
                    speakerModel = new SpeakerModel(spkDir.getAbsolutePath());
                    recognizer = new Recognizer(model, 16000.0f, speakerModel);
                    speakerReady = true;
                } catch (Exception speakerError) {
                    speakerReady = false;
                    recognizer = new Recognizer(model, 16000.0f);
                }
            } else {
                recognizer = new Recognizer(model, 16000.0f);
                speakerReady = false;
            }
            return true;
        } catch (Exception e) {
            close();
            return false;
        }
    }

    private boolean validSpeakerModel(File dir) {
        return new File(dir, "mfcc.conf").isFile()
                && new File(dir, "final.ext.raw").isFile()
                && new File(dir, "mean.vec").isFile()
                && new File(dir, "transform.mat").isFile();
    }

    private void downloadAndExtractSpeakerModel(File destination) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(SPEAKER_MODEL_URL).openConnection();
        connection.setConnectTimeout(20000);
        connection.setReadTimeout(60000);
        connection.setInstanceFollowRedirects(true);
        connection.connect();
        if (connection.getResponseCode() != HttpURLConnection.HTTP_OK)
            throw new IOException("Speaker model download failed: " + connection.getResponseCode());
        if (!destination.mkdirs() && !destination.isDirectory()) throw new IOException("Cannot create speaker model directory");
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(connection.getInputStream()))) {
            ZipEntry entry;
            byte[] buffer = new byte[8192];
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName().replace('\\', '/');
                int slash = name.indexOf('/');
                if (slash >= 0) name = name.substring(slash + 1);
                if (name.isEmpty() || name.contains("..")) { zip.closeEntry(); continue; }
                File out = new File(destination, name);
                if (entry.isDirectory()) {
                    if (!out.exists() && !out.mkdirs()) throw new IOException("Cannot create model folder");
                } else {
                    File parent = out.getParentFile();
                    if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IOException("Cannot create model folder");
                    try (FileOutputStream stream = new FileOutputStream(out)) {
                        int n;
                        while ((n = zip.read(buffer)) != -1) stream.write(buffer, 0, n);
                    }
                }
                zip.closeEntry();
            }
        } finally { connection.disconnect(); }
        if (!validSpeakerModel(destination)) {
            deleteDirectory(destination);
            throw new IOException("Downloaded speaker model is incomplete");
        }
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
            } else if (!copyAssetFile(assets, childPath, childFile)) return false;
        }
        return true;
    }

    private boolean copyAssetFile(AssetManager assets, String path, File destination) throws IOException {
        File parent = destination.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) return false;
        try (InputStream input = assets.open(path); FileOutputStream output = new FileOutputStream(destination)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            output.flush();
            return true;
        }
    }

    private void deleteDirectory(File directory) {
        if (directory == null || !directory.exists()) return;
        File[] children = directory.listFiles();
        if (children != null) for (File child : children) {
            if (child.isDirectory()) deleteDirectory(child); else child.delete();
        }
        directory.delete();
    }

    public synchronized String processAudio(byte[] audioData, int length) {
        try {
            if (recognizer == null) return "";
            if (recognizer.acceptWaveForm(audioData, length)) return recognizer.getResult();
            return recognizer.getPartialResult();
        } catch (Exception e) { return ""; }
    }

    // Flush the current utterance after a pause so short Persian phrases
    // are not lost when Vosk has not emitted an automatic final result.
    public synchronized String finishAudio() {
        try {
            if (recognizer == null) return "";
            return recognizer.getFinalResult();
        } catch (Exception e) { return ""; }
    }

    public boolean isSpeakerReady() { return speakerReady; }

    public synchronized void resetRecognizer() {
        try { if (recognizer != null) recognizer.reset(); } catch (Exception ignored) { }
    }

    public synchronized void close() {
        try { if (recognizer != null) { recognizer.close(); recognizer = null; } } catch (Exception ignored) { }
        try { if (speakerModel != null) { speakerModel.close(); speakerModel = null; } } catch (Exception ignored) { }
        try { if (model != null) { model.close(); model = null; } } catch (Exception ignored) { }
        speakerReady = false;
    }
}