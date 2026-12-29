package com.carlauncher.home.services;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Optional guided photo conversion using Google Gemini's image-generation model.
 * Requires the user's own Gemini API key (stored locally in SharedPreferences).
 * Turns a phone photo of the user's car into a studio-lit hero shot on a dark reflective floor.
 */
public class GeminiConverter {

    public interface Callback {
        void onDone(File image, String error);
    }

    private static final String PROMPT =
            "Convert this car photo into a premium studio-lit hero shot for a car dashboard. "
                    + "Keep the exact same car model, body shape, angle, wheels, proportions and identity. "
                    + "Remove the original background completely and place the car on a dark glossy reflective studio floor "
                    + "with soft cinematic rim lighting, subtle floor reflection and cool dark ambience. "
                    + "Preserve realistic reflections, metallic paint detail and sharp headlights. "
                    + "No people, no text, no logos, no watermark. Wide 16:9 composition with the car centered.";

    public static void convert(Context ctx, String apiKey, Uri photoUri, Callback cb) {
        Handler main = new Handler(Looper.getMainLooper());
        if (apiKey == null || apiKey.trim().isEmpty()) {
            cb.onDone(null, "Add a Gemini API key first (aistudio.google.com/apikey)");
            return;
        }
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                Context app = ctx.getApplicationContext();
                // Load + downscale photo
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                try (InputStream in = app.getContentResolver().openInputStream(photoUri)) {
                    BitmapFactory.decodeStream(in, null, bounds);
                }
                int sample = 1;
                int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
                while (maxDim / sample > 1280) sample *= 2;
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                Bitmap bmp;
                try (InputStream in = app.getContentResolver().openInputStream(photoUri)) {
                    bmp = BitmapFactory.decodeStream(in, null, opts);
                }
                if (bmp == null) throw new RuntimeException("Could not read photo");
                ByteArrayOutputStream jpg = new ByteArrayOutputStream();
                bmp.compress(Bitmap.CompressFormat.JPEG, 88, jpg);
                String b64 = Base64.encodeToString(jpg.toByteArray(), Base64.NO_WRAP);

                JSONObject inline = new JSONObject();
                inline.put("mime_type", "image/jpeg");
                inline.put("data", b64);
                JSONObject textPart = new JSONObject().put("text", PROMPT);
                JSONObject imgPart = new JSONObject().put("inline_data", inline);
                JSONArray parts = new JSONArray().put(textPart).put(imgPart);
                JSONObject content = new JSONObject().put("parts", parts);
                JSONObject body = new JSONObject().put("contents", new JSONArray().put(content));

                String[] models = {"gemini-2.5-flash-image", "gemini-2.0-flash-preview-image-generation"};
                String respText = null;
                String lastErr = "Gemini request failed";
                for (int mi = 0; mi < models.length; mi++) {
                    String model = models[mi];
                    JSONObject reqBody = new JSONObject(body.toString());
                    if (mi == 1) {
                        reqBody.put("generationConfig", new JSONObject().put("responseModalities", new JSONArray().put("TEXT").put("IMAGE")));
                    }
                    URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent");
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(12000);
                    conn.setReadTimeout(90000);
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                    conn.setRequestProperty("x-goog-api-key", apiKey.trim());
                    try (OutputStream os = conn.getOutputStream()) {
                        os.write(reqBody.toString().getBytes(StandardCharsets.UTF_8));
                    }
                    int code = conn.getResponseCode();
                    java.io.InputStream ris = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
                    StringBuilder sb = new StringBuilder();
                    if (ris != null) {
                        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(ris, StandardCharsets.UTF_8))) {
                            String line;
                            while ((line = r.readLine()) != null) sb.append(line);
                        }
                    }
                    respText = sb.toString();
                    String errMsg = parseError(respText);
                    if (code == 200 && errMsg == null) { lastErr = null; break; }
                    lastErr = errMsg != null ? errMsg : "HTTP " + code;
                    // If 404/model not found or 400 (modalities unsupported), try next model; otherwise bail
                    if (code != 404 && code != 400) break;
                    lastErr += "";
                }
                if (lastErr != null) throw new RuntimeException(lastErr);

                // Extract inline image from response
                JSONObject root = new JSONObject(respText);
                JSONArray cands = root.optJSONArray("candidates");
                String imageB64 = null;
                if (cands != null) {
                    for (int ci = 0; ci < cands.length() && imageB64 == null; ci++) {
                        JSONObject cand = cands.optJSONObject(ci);
                        if (cand == null) continue;
                        JSONObject cont = cand.optJSONObject("content");
                        JSONArray rparts = cont != null ? cont.optJSONArray("parts") : null;
                        if (rparts == null) continue;
                        for (int pi = 0; pi < rparts.length(); pi++) {
                            JSONObject p = rparts.optJSONObject(pi);
                            if (p == null) continue;
                            JSONObject inl = p.optJSONObject("inlineData");
                            if (inl == null) inl = p.optJSONObject("inline_data");
                            if (inl != null && inl.optString("data", "").length() > 100) {
                                imageB64 = inl.optString("data");
                                break;
                            }
                        }
                    }
                }
                if (imageB64 == null) {
                    String block = root.optString("promptFeedback", "");
                    // Check finishReason for safety block
                    String finish = "";
                    if (cands != null && cands.length() > 0) finish = cands.optJSONObject(0) != null ? cands.optJSONObject(0).optString("finishReason", "") : "";
                    throw new RuntimeException("Gemini returned no image" + (finish.isEmpty() ? "" : " (" + finish + ")"));
                }
                byte[] imgBytes = Base64.decode(imageB64, Base64.DEFAULT);
                File outFile = new File(app.getFilesDir(), "custom_car_gemini.img");
                try (FileOutputStream fo = new FileOutputStream(outFile)) { fo.write(imgBytes); }
                main.post(() -> cb.onDone(outFile, null));
            } catch (Exception e) {
                final String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                main.post(() -> cb.onDone(null, msg));
            } finally {
                if (conn != null) conn.disconnect();
            }
        }, "meeru-gemini").start();
    }

    private static String parseError(String resp) {
        if (resp == null) return null;
        try {
            JSONObject o = new JSONObject(resp);
            JSONObject err = o.optJSONObject("error");
            if (err != null) return err.optString("message", "Gemini error");
        } catch (Exception ignored) {}
        return null;
    }
}
