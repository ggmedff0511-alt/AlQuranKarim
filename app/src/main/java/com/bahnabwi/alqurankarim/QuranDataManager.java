package com.bahnabwi.alqurankarim;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * ميزة منفصلة: إدارة بيانات القرآن الكريم (تم التحديث لدعم التحميل والقراءة بدون نت)
 * وظيفتها: جلب الآيات من السيرفر أو الذاكرة المحلية وإدارة عملية التحميل.
 */
public class QuranDataManager {
    private static final String TAG = "QuranDataManager";
    private final MainActivity activity;
    private final SharedPreferences prefs;
    private final ExecutorService executor;
    private final OkHttpClient httpClient;
    private static final int[] AYAH_COUNTS = {0, 7, 286, 200, 176, 120, 165, 206, 75, 129, 109, 123, 111, 43, 52, 99, 128, 111, 110, 98, 135, 112, 78, 118, 64, 77, 227, 93, 88, 69, 60, 34, 30, 73, 54, 45, 83, 182, 88, 75, 85, 54, 53, 89, 59, 37, 35, 38, 29, 18, 45, 60, 49, 62, 55, 78, 96, 29, 22, 24, 13, 14, 11, 11, 18, 12, 12, 30, 52, 52, 44, 28, 28, 20, 56, 40, 31, 50, 40, 46, 42, 29, 19, 36, 25, 22, 17, 19, 26, 30, 20, 15, 21, 11, 8, 8, 19, 5, 8, 8, 11, 11, 8, 3, 9, 5, 4, 7, 3, 6, 3, 5, 4, 5, 6};
    
    private final Map<String, String> reciterNamesCache = new HashMap<>();

    public QuranDataManager(MainActivity activity, SharedPreferences prefs, ExecutorService executor) {
        this.activity = activity;
        this.prefs = prefs;
        this.executor = executor;
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build();
        loadReciterNamesSync();
    }

    private void loadReciterNamesSync() {
        try {
            String[] files = activity.getAssets().list("reciters");
            if (files != null) {
                for (String fileName : files) {
                    if (!fileName.endsWith(".json")) continue;
                    try (InputStream is = activity.getAssets().open("reciters/" + fileName);
                         BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                        StringBuilder sb = new StringBuilder();
                        String line;
                        while ((line = reader.readLine()) != null) sb.append(line);
                        JSONObject json = new JSONObject(sb.toString());
                        String id = json.optString("id");
                        String name = json.optString("name");
                        if (!id.isEmpty() && !name.isEmpty()) {
                            reciterNamesCache.put(id, name);
                        }
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception e) { Log.e(TAG, "LoadReciters error", e); }
    }

    public void fetchQuranData(final String urlStr, final String callback) {
        executor.execute(() -> {
            try {
                int surahId = -1;
                if (urlStr.contains("chapter_number=")) {
                    String part = urlStr.substring(urlStr.indexOf("chapter_number=") + 15);
                    if (part.contains("&")) part = part.substring(0, part.indexOf("&"));
                    try { surahId = Integer.parseInt(part); } catch (Exception ignored) {}
                }
                String localData = null;
                if (surahId != -1) localData = readLocalText(surahId);
                if (localData != null) {
                    final String b64 = Base64.encodeToString(localData.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                    activity.runOnUiThread(() -> activity.runJS("if(window." + callback + ") " + callback + "('" + b64 + "')"));
                    return;
                }
                
                Request request = new Request.Builder()
                        .url(urlStr)
                        .header("User-Agent", "Mozilla/5.0")
                        .header("Accept", "application/json")
                        .build();

                try (Response response = httpClient.newCall(request).execute()) {
                    if (!response.isSuccessful()) throw new IOException("Unexpected code " + response);
                    String result = response.body().string();
                    if (surahId != -1) result = applyDataPatches(surahId, result);
                    if (surahId != -1 && !result.isEmpty()) saveLocalText(surahId, result);
                    final String b64 = Base64.encodeToString(result.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                    activity.runOnUiThread(() -> activity.runJS("if(window." + callback + ") " + callback + "('" + b64 + "')"));
                }
            } catch (Exception e) {
                Log.e(TAG, "FetchQuranData error", e);
                activity.runOnUiThread(() -> activity.runJS("if(window." + callback + ") " + callback + "(null)"));
            }
        });
    }

    public void fetchTafsir(int surah, int ayah, String callback) {
        executor.execute(() -> {
            try {
                String urlStr = String.format(Locale.US, "https://api.quran.com/api/v4/tafsirs/16/by_ayah/%d:%d", surah, ayah);
                Request request = new Request.Builder()
                        .url(urlStr)
                        .header("User-Agent", "Mozilla/5.0")
                        .header("Accept", "application/json")
                        .build();

                try (Response response = httpClient.newCall(request).execute()) {
                    if (!response.isSuccessful()) throw new IOException("Unexpected code " + response);
                    JSONObject json = new JSONObject(response.body().string());
                    String tafsirText = "";
                    if (json.has("tafsir")) {
                        tafsirText = json.getJSONObject("tafsir").getString("text");
                    }
                    final String b64 = Base64.encodeToString(tafsirText.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                    activity.runOnUiThread(() -> activity.runJS("if(window." + callback + ") " + callback + "('" + b64 + "')"));
                }
            } catch (Exception e) {
                Log.e(TAG, "FetchTafsir error", e);
                activity.runOnUiThread(() -> activity.runJS("if(window." + callback + ") " + callback + "(null)"));
            }
        });
    }

    public void downloadSurah(int surahId, String reciterId) {
        executor.execute(() -> {
            boolean audioSuccess = false;
            try {
                String urlText = "https://api.quran.com/api/v4/quran/verses/uthmani?chapter_number=" + surahId;
                Request requestText = new Request.Builder().url(urlText).header("User-Agent", "Mozilla/5.0").build();
                try (Response response = httpClient.newCall(requestText).execute()) {
                    if (response.isSuccessful()) {
                        String content = applyDataPatches(surahId, response.body().string());
                        saveLocalText(surahId, content);
                    }
                }

                String type = prefs.getString("reciter_type_" + reciterId, "ayah");
                if ("surah".equals(type)) {
                    fetchTimestampsInternal(surahId, reciterId);
                }

                String server = prefs.getString("reciter_server_" + reciterId, "");
                int downloadedCount = 0;

                if ("surah".equals(type) && !server.isEmpty()) {
                    String base = server.endsWith("/") ? server : server + "/";
                    String audioUrl = base + String.format(Locale.US, "%03d.mp3", surahId);
                    try { downloadFile(audioUrl, getAudioPath(reciterId, surahId, 1, true)); downloadedCount = 1; } catch (Exception ignored) {}
                } else {
                    int count = AYAH_COUNTS[surahId];
                    String altId = reciterId.endsWith("_64kbps") ? reciterId.replace("_64kbps", "") : reciterId + "_64kbps";
                    String[] ids = {reciterId, altId};
                    
                    for (int i = 1; i <= count; i++) {
                        boolean ok = false;
                        for (String id : ids) {
                            String url = String.format(Locale.US, "https://everyayah.com/data/%s/%03d%03d.mp3", id, surahId, i);
                            try { downloadFile(url, getAudioPath(reciterId, surahId, i, false)); ok = true; break; } catch (Exception e) {
                                try { downloadFile(url.replace("https", "http"), getAudioPath(reciterId, surahId, i, false)); ok = true; break; } catch (Exception ignored) {}
                            }
                        }
                        if (ok) downloadedCount++;
                    }
                }

                audioSuccess = (downloadedCount > 0);
                updateUI();
                final boolean finalAudioSuccess = audioSuccess;
                final int finalD = downloadedCount;
                activity.runOnUiThread(() -> Toast.makeText(activity, 
                    finalAudioSuccess ? "تم تحميل " + finalD + " ملف بنجاح" : "فشل تحميل ملفات الصوت للسورة", 
                    Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                Log.e(TAG, "Download error", e);
                activity.runOnUiThread(() -> Toast.makeText(activity, "حدث خطأ غير متوقع أثناء التحميل", Toast.LENGTH_SHORT).show());
            }
        });
    }

    public void deleteSurah(int surahId) {
        executor.execute(() -> {
            try {
                File base = activity.getExternalFilesDir(null);
                if (base == null) return;
                
                // 1. Delete Audio for all reciters
                File audioDir = new File(base, "quran/audio");
                if (audioDir.exists()) {
                    File[] recDirs = audioDir.listFiles();
                    if (recDirs != null) {
                        for (File rDir : recDirs) {
                            File sDir = new File(rDir, String.valueOf(surahId));
                            if (sDir.exists()) deleteRecursive(sDir);
                        }
                    }
                }
                
                // 2. Delete Text
                File textFile = new File(base, "quran/text/" + surahId + ".json");
                if (textFile.exists()) textFile.delete();
                
                // 3. Delete Timestamps
                File tsDir = new File(base, "quran/timestamps");
                if (tsDir.exists()) {
                    File[] tsFiles = tsDir.listFiles();
                    if (tsFiles != null) {
                        for (File f : tsFiles) {
                            if (f.getName().endsWith("_" + surahId + ".json")) f.delete();
                        }
                    }
                }
                
                updateUI();
                activity.runOnUiThread(() -> Toast.makeText(activity, "تم حذف السورة بنجاح", Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                Log.e(TAG, "DeleteSurah error", e);
            }
        });
    }

    private void deleteRecursive(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) deleteRecursive(child);
            }
        }
        file.delete();
    }

    private void fetchTimestampsInternal(int surahId, String reciterId) {
        try {
            String url = String.format(Locale.US, "https://api.quran.com/api/v4/recitations/7/by_chapter/%d", surahId);
            Request request = new Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build();
            try (Response response = httpClient.newCall(request).execute()) {
                if (response.isSuccessful() && response.body() != null) {
                    JSONObject json = new JSONObject(response.body().string());
                    if (json.has("audio_file")) {
                        JSONArray timings = json.getJSONObject("audio_file").getJSONArray("verse_timings");
                        saveLocalTimestamps(surahId, reciterId, timings.toString());
                    }
                }
            }
        } catch (Exception e) { Log.e(TAG, "fetchTimestampsInternal error", e); }
    }

    public void fetchTimestamps(int surahId, String reciterId, String callback) {
        executor.execute(() -> {
            try {
                String data = readLocalTimestamps(surahId, reciterId);
                if (data == null) {
                    fetchTimestampsInternal(surahId, reciterId);
                    data = readLocalTimestamps(surahId, reciterId);
                }
                if (data != null) {
                    final String b64 = Base64.encodeToString(data.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
                    activity.runOnUiThread(() -> activity.runJS("if(window." + callback + ") " + callback + "('" + b64 + "')"));
                } else {
                    activity.runOnUiThread(() -> activity.runJS("if(window." + callback + ") " + callback + "(null)"));
                }
            } catch (Exception e) {
                Log.e(TAG, "fetchTimestamps error", e);
                activity.runOnUiThread(() -> activity.runJS("if(window." + callback + ") " + callback + "(null)"));
            }
        });
    }

    public void updateUI() {
        activity.runOnUiThread(() -> activity.runJS("if(window.refreshDownloads) refreshDownloads()"));
    }

    public List<Integer> getDownloadedSurahIds() {
        List<Integer> ids = new ArrayList<>();
        try {
            File base = activity.getExternalFilesDir(null);
            if (base == null) return ids;
            File audioDir = new File(base, "quran/audio");
            if (!audioDir.exists()) return ids;
            File[] reciterDirs = audioDir.listFiles();
            if (reciterDirs != null) {
                for (File rDir : reciterDirs) {
                    if (!rDir.isDirectory()) continue;
                    File[] surahDirs = rDir.listFiles();
                    if (surahDirs != null) {
                        for (File sDir : surahDirs) {
                            if (sDir.isDirectory()) {
                                File[] mp3s = sDir.listFiles();
                                if (mp3s != null && mp3s.length > 0) {
                                    try {
                                        int id = Integer.parseInt(sDir.getName());
                                        if (!ids.contains(id)) ids.add(id);
                                    } catch (Exception ignored) {}
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception e) { Log.e(TAG, "Error checking downloads", e); }
        return ids;
    }

    public String getAllDownloadsDetailedJson() {
        JSONArray root = new JSONArray();
        try {
            File base = activity.getExternalFilesDir(null);
            if (base == null) return "[]";
            File audioDir = new File(base, "quran/audio");
            if (!audioDir.exists()) return "[]";
            File[] reciterDirs = audioDir.listFiles();
            if (reciterDirs == null) return "[]";
            for (File recDir : reciterDirs) {
                if (!recDir.isDirectory()) continue;
                String recId = recDir.getName();
                String recName = reciterNamesCache.get(recId);
                if (recName == null) recName = recId.replace("_", " ");
                String recType = prefs.getString("reciter_type_" + recId, "ayah");
                String recServer = prefs.getString("reciter_server_" + recId, "");
                File[] surahDirs = recDir.listFiles();
                if (surahDirs == null) continue;
                for (File sDir : surahDirs) {
                    if (!sDir.isDirectory()) continue;
                    try {
                        int surahId = Integer.parseInt(sDir.getName());
                        JSONObject obj = new JSONObject();
                        obj.put("surahId", surahId);
                        obj.put("reciterId", recId);
                        obj.put("reciterName", recName);
                        obj.put("reciterType", recType);
                        obj.put("reciterServer", recServer);
                        root.put(obj);
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception e) { Log.e(TAG, "Detailed downloads error", e); }
        return root.toString();
    }

    private String applyDataPatches(int surahId, String data) {
        if (data == null) return null;
        if (surahId == 3) {
            data = data.replaceAll("أُو[\\u064F\\u06DF\\u06E1\\u0652]*لُواْ?", "أُولُو")
                       .replaceAll("أَل[\\u0652]*ب[\\u064E\\u0670\\u064e]*ب", "أَلْبَاب")
                       .replace("الْأَلْبَبِ", "الْأَلْبَابِ")
                       .replace("ٱلْأَلْبَبِ", "الْأَلْبَابِ")
                       .replace("الْأَلْبَٰبِ", "الْأَلْبَابِ")
                       .replace("ٱلْأَلْبَٰبِ", "الْأَلْبَابِ");
        }
        return data;
    }

    private void downloadFile(String urlStr, String localPath) throws IOException {
        Request request = new Request.Builder().url(urlStr).header("User-Agent", "Mozilla/5.0").build();
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException("Failed to download file: " + response);
            File file = new File(localPath);
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(response.body().bytes());
            }
        }
    }

    private String getAudioPath(String reciterId, int surah, int ayah, boolean isFullSurah) {
        File base = activity.getExternalFilesDir(null);
        if (isFullSurah) {
            return new File(base, "quran/audio/" + reciterId + "/" + surah + "/full.mp3").getAbsolutePath();
        } else {
            return new File(base, "quran/audio/" + reciterId + "/" + surah + "/" + ayah + ".mp3").getAbsolutePath();
        }
    }

    private void saveLocalText(int surahId, String content) {
        try {
            File file = new File(activity.getExternalFilesDir(null), "quran/text/" + surahId + ".json");
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(content.getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception e) { Log.e(TAG, "saveLocalText error", e); }
    }

    private String readLocalText(int surahId) {
        try {
            File file = new File(activity.getExternalFilesDir(null), "quran/text/" + surahId + ".json");
            if (!file.exists()) return null;
            try (FileInputStream fis = new FileInputStream(file);
                 BufferedReader reader = new BufferedReader(new InputStreamReader(fis, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) sb.append(line);
                return sb.toString();
            }
        } catch (Exception e) { return null; }
    }

    private void saveLocalTimestamps(int surahId, String reciterId, String content) {
        try {
            File file = new File(activity.getExternalFilesDir(null), "quran/timestamps/" + reciterId + "_" + surahId + ".json");
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(content.getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception e) { Log.e(TAG, "saveLocalTimestamps error", e); }
    }

    private String readLocalTimestamps(int surahId, String reciterId) {
        try {
            File file = new File(activity.getExternalFilesDir(null), "quran/timestamps/" + reciterId + "_" + surahId + ".json");
            if (!file.exists()) return null;
            try (FileInputStream fis = new FileInputStream(file);
                 BufferedReader reader = new BufferedReader(new InputStreamReader(fis, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) sb.append(line);
                return sb.toString();
            }
        } catch (Exception e) { return null; }
    }
}
