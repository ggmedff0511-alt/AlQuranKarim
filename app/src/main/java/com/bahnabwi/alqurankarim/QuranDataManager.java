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
 * QuranDataManager: إدارة بيانات القرآن والتوقيت الزمني للمزامنة.
 * تم تحديثه جراحياً لإضافة دعم جلب قائمة القراء من ملفات Assets.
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
                        if (!id.isEmpty() && !name.isEmpty()) reciterNamesCache.put(id, name);
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception e) { Log.e(TAG, "LoadReciters error", e); }
    }

    // جراحة: دالة جديدة لجلب قائمة القراء كاملة لتحميلها في شاشة التلاوة
    public String getRecitersJson() {
        JSONArray array = new JSONArray();
        try {
            String[] files = activity.getAssets().list("reciters");
            if (files != null) {
                for (String fileName : files) {
                    if (!fileName.endsWith(".json") || fileName.equals("reciters_list.json")) continue;
                    try (InputStream is = activity.getAssets().open("reciters/" + fileName);
                         BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                        StringBuilder sb = new StringBuilder();
                        String line;
                        while ((line = reader.readLine()) != null) sb.append(line);
                        array.put(new JSONObject(sb.toString()));
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception e) { Log.e(TAG, "getRecitersJson error", e); }
        return array.toString();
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
                String localData = (surahId != -1) ? readLocalText(surahId) : null;
                if (localData != null) {
                    sendDataToJS(localData, callback);
                    return;
                }
                
                Request request = new Request.Builder().url(urlStr).header("User-Agent", "Mozilla/5.0").build();
                try (Response response = httpClient.newCall(request).execute()) {
                    if (!response.isSuccessful()) throw new IOException("Error " + response);
                    String result = response.body().string();
                    if (surahId != -1) {
                        result = applyDataPatches(surahId, result);
                        saveLocalText(surahId, result);
                    }
                    sendDataToJS(result, callback);
                }
            } catch (Exception e) {
                Log.e(TAG, "FetchQuranData error", e);
                activity.runOnUiThread(() -> activity.runJS("if(window." + callback + ") " + callback + "(null)"));
            }
        });
    }

    private void sendDataToJS(String data, String callback) {
        final String b64 = Base64.encodeToString(data.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
        activity.runOnUiThread(() -> activity.runJS("if(window." + callback + ") " + callback + "('" + b64 + "')"));
    }

    public void fetchTafsir(int surah, int ayah, String callback) {
        executor.execute(() -> {
            try {
                String url = String.format(Locale.US, "https://api.quran.com/api/v4/tafsirs/16/by_ayah/%d:%d", surah, ayah);
                Request request = new Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build();
                try (Response response = httpClient.newCall(request).execute()) {
                    JSONObject json = new JSONObject(response.body().string());
                    String text = json.has("tafsir") ? json.getJSONObject("tafsir").getString("text") : "";
                    sendDataToJS(text, callback);
                }
            } catch (Exception e) {
                activity.runOnUiThread(() -> activity.runJS("if(window." + callback + ") " + callback + "(null)"));
            }
        });
    }

    public void downloadSurah(int surahId, String reciterId) {
        executor.execute(() -> {
            try {
                // 1. تحميل النص
                String urlText = "https://api.quran.com/api/v4/quran/verses/uthmani?chapter_number=" + surahId;
                Request requestText = new Request.Builder().url(urlText).header("User-Agent", "Mozilla/5.0").build();
                try (Response response = httpClient.newCall(requestText).execute()) {
                    if (response.isSuccessful()) saveLocalText(surahId, applyDataPatches(surahId, response.body().string()));
                }

                // 2. تحميل التوقيت (Timestamps) - أساسي للتظليل
                fetchTimestampsInternal(surahId, reciterId);

                // 3. تحميل الصوت
                String type = prefs.getString("reciter_type_" + reciterId, "ayah");
                String server = prefs.getString("reciter_server_" + reciterId, "");
                int count = 0;

                if ("surah".equals(type) && !server.isEmpty()) {
                    String base = server.endsWith("/") ? server : server + "/";
                    downloadFile(base + String.format(Locale.US, "%03d.mp3", surahId), getAudioPath(reciterId, surahId, 1, true));
                    count = 1;
                } else {
                    int totalAyahs = AYAH_COUNTS[surahId];
                    for (int i = 1; i <= totalAyahs; i++) {
                        String url = String.format(Locale.US, "https://everyayah.com/data/%s/%03d%03d.mp3", reciterId, surahId, i);
                        try { downloadFile(url, getAudioPath(reciterId, surahId, i, false)); count++; } catch (Exception ignored) {}
                    }
                }

                updateUI();
                int finalCount = count;
                activity.runOnUiThread(() -> Toast.makeText(activity, "تم تحميل " + finalCount + " ملفات بنجاح", Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                Log.e(TAG, "Download error", e);
            }
        });
    }

    private void fetchTimestampsInternal(int surahId, String reciterId) {
        try {
            String url = String.format(Locale.US, "https://api.quran.com/api/v4/recitations/7/by_chapter/%d", surahId);
            Request request = new Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build();
            try (Response response = httpClient.newCall(request).execute()) {
                if (response.isSuccessful()) {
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
                if (data != null) sendDataToJS(data, callback);
                else activity.runOnUiThread(() -> activity.runJS("if(window." + callback + ") " + callback + "(null)"));
            } catch (Exception e) {
                activity.runOnUiThread(() -> activity.runJS("if(window." + callback + ") " + callback + "(null)"));
            }
        });
    }

    private void downloadFile(String urlStr, String localPath) throws IOException {
        Request request = new Request.Builder().url(urlStr).header("User-Agent", "Mozilla/5.0").build();
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException("Failed: " + response);
            File file = new File(localPath);
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            try (FileOutputStream fos = new FileOutputStream(file)) { fos.write(response.body().bytes()); }
        }
    }

    private String getAudioPath(String reciterId, int surah, int ayah, boolean isFullSurah) {
        File base = activity.getExternalFilesDir(null);
        String name = isFullSurah ? "full.mp3" : ayah + ".mp3";
        return new File(base, "quran/audio/" + reciterId + "/" + surah + "/" + name).getAbsolutePath();
    }

    private void saveLocalText(int surahId, String content) {
        try {
            File file = new File(activity.getExternalFilesDir(null), "quran/text/" + surahId + ".json");
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            try (FileOutputStream fos = new FileOutputStream(file)) { fos.write(content.getBytes(StandardCharsets.UTF_8)); }
        } catch (Exception ignored) {}
    }

    private String readLocalText(int surahId) {
        try {
            File file = new File(activity.getExternalFilesDir(null), "quran/text/" + surahId + ".json");
            if (!file.exists()) return null;
            try (FileInputStream fis = new FileInputStream(file);
                 BufferedReader reader = new BufferedReader(new InputStreamReader(fis, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder(); String line;
                while ((line = reader.readLine()) != null) sb.append(line);
                return sb.toString();
            }
        } catch (Exception e) { return null; }
    }

    private void saveLocalTimestamps(int surahId, String reciterId, String content) {
        try {
            File file = new File(activity.getExternalFilesDir(null), "quran/timestamps/" + reciterId + "_" + surahId + ".json");
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            try (FileOutputStream fos = new FileOutputStream(file)) { fos.write(content.getBytes(StandardCharsets.UTF_8)); }
        } catch (Exception ignored) {}
    }

    private String readLocalTimestamps(int surahId, String reciterId) {
        try {
            File file = new File(activity.getExternalFilesDir(null), "quran/timestamps/" + reciterId + "_" + surahId + ".json");
            if (!file.exists()) return null;
            try (FileInputStream fis = new FileInputStream(file);
                 BufferedReader reader = new BufferedReader(new InputStreamReader(fis, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder(); String line;
                while ((line = reader.readLine()) != null) sb.append(line);
                return sb.toString();
            }
        } catch (Exception e) { return null; }
    }

    public void updateUI() { activity.runOnUiThread(() -> activity.runJS("if(window.refreshDownloads) refreshDownloads()")); }
    
    public List<Integer> getDownloadedSurahIds() {
        List<Integer> ids = new ArrayList<>();
        try {
            File audioDir = new File(activity.getExternalFilesDir(null), "quran/audio");
            File[] recDirs = audioDir.listFiles();
            if (recDirs != null) {
                for (File rDir : recDirs) {
                    File[] sDirs = rDir.listFiles();
                    if (sDirs != null) {
                        for (File sDir : sDirs) {
                            try { ids.add(Integer.parseInt(sDir.getName())); } catch (Exception ignored) {}
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        return ids;
    }

    public String getAllDownloadsDetailedJson() {
        JSONArray root = new JSONArray();
        try {
            File audioDir = new File(activity.getExternalFilesDir(null), "quran/audio");
            File[] recDirs = audioDir.listFiles();
            if (recDirs != null) {
                for (File rDir : recDirs) {
                    String rId = rDir.getName();
                    File[] sDirs = rDir.listFiles();
                    if (sDirs == null) continue;
                    for (File sDir : sDirs) {
                        JSONObject obj = new JSONObject();
                        obj.put("surahId", Integer.parseInt(sDir.getName()));
                        obj.put("reciterId", rId);
                        obj.put("reciterName", reciterNamesCache.getOrDefault(rId, rId));
                        root.put(obj);
                    }
                }
            }
        } catch (Exception ignored) {}
        return root.toString();
    }

    private String applyDataPatches(int surahId, String data) {
        if (data == null) return null;
        if (surahId == 3) {
            data = data.replaceAll("أُو[\\u064F\\u06DF\\u06E1\\u0652]*لُواْ?", "أُولُو")
                       .replaceAll("أَل[\\u0652]*ب[\\u064E\\u0670\\u064e]*ب", "أَلْبَاب");
        }
        return data;
    }
    
    /**
     * تعليق جراحي: حذف ملفات النص والصوت الخاصة بالسورة عند طلب المستخدم من شاشة التحميلات
     */
    public void deleteSurah(int surahId) {
        executor.execute(() -> {
            File base = activity.getExternalFilesDir(null);
            deleteRecursive(new File(base, "quran/text/" + surahId + ".json"));
            
            // حذف مجلدات الصوت الخاصة بالسورة عبر جميع القراء
            File audioDir = new File(base, "quran/audio");
            File[] recDirs = audioDir.listFiles();
            if (recDirs != null) {
                for (File rDir : recDirs) {
                    deleteRecursive(new File(rDir, String.valueOf(surahId)));
                }
            }
            updateUI();
        });
    }

    private void deleteRecursive(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteRecursive(child);
        }
        file.delete();
    }
}
