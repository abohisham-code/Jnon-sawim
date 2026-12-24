package ru.sawim.modules.syria;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Image/voice protocol of SyriaTalk (file.syriatalk.info). Pure Java; call off the UI thread.
 */
public final class SyriaMedia {
    public static final String BASE = "http://file.syriatalk.info/upload/";
    public static final String AUDIO = "audio", IMAGE = "image";

    public interface Progress {
        void onProgress(int percent);
    }

    private SyriaMedia() {
    }

    public static String upload(File file, String type, Progress p) throws IOException {
        return upload(BASE + (AUDIO.equals(type) ? "uploadaudio.php" : "uploadimage.php"), file, p);
    }

    /**
     * Returns the server's reply, which goes into the file element.
     */
    static String upload(String url, File file, Progress p) throws IOException {
        String boundary = "----SyriaMedia" + System.currentTimeMillis();
        String name = System.currentTimeMillis() + file.getName().replaceAll("[^A-Za-z0-9._-]", "_");
        byte[] head = ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"fileToUpload\"; filename=\""
                + name + "\"\r\nContent-Type: application/octet-stream\r\n\r\n").getBytes("UTF-8");
        byte[] tail = ("\r\n--" + boundary + "--\r\n").getBytes("UTF-8");
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(20000);
            c.setReadTimeout(60000);
            c.setDoOutput(true);
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            c.setFixedLengthStreamingMode((int) (head.length + file.length() + tail.length));
            OutputStream out = c.getOutputStream();
            InputStream in = new FileInputStream(file);
            try {
                out.write(head);
                byte[] buf = new byte[4096];
                long sent = 0;
                for (int n; (n = in.read(buf)) != -1; ) {
                    out.write(buf, 0, n);
                    sent += n;
                    if (p != null) p.onProgress((int) (sent * 100 / Math.max(1, file.length())));
                }
                out.write(tail);
            } finally {
                in.close();
                out.close();
            }
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            ByteArrayOutputStream r = new ByteArrayOutputStream();
            InputStream rin = c.getInputStream();
            try {
                byte[] buf = new byte[1024];
                for (int n; (n = rin.read(buf)) != -1; ) r.write(buf, 0, n);
            } finally {
                rin.close();
            }
            String reply = r.toString("UTF-8").trim();
            if (reply.length() == 0 || reply.contains("error")) throw new IOException("upload failed: " + reply);
            return reply;
        } finally {
            c.disconnect();
        }
    }

    /**
     * Extra elements to append inside the outgoing message.
     */
    public static String xml(String fileName, String type) {
        return "<file>" + esc(fileName) + "</file><typefile>" + esc(type) + "</typefile>";
    }

    public static String downloadUrl(String fileName, String type) {
        return BASE + (AUDIO.equals(type) ? "uploadaudio/" : "upload/") + fileName;
    }

    public static boolean isAudioUrl(String url) {
        if (url == null) return false;
        String u = url.toLowerCase();
        int q = u.indexOf('?');
        if (q > 0) u = u.substring(0, q);
        return u.endsWith(".3gpp") || u.endsWith(".3gp") || u.endsWith(".amr")
                || u.endsWith(".mp3") || u.endsWith(".m4a") || u.endsWith(".ogg") || u.endsWith(".aac")
                || u.contains("/uploadaudio/");
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
