package org.telegram.messenger.ygram;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** A single writer runs on the export worker. No HTML or JSON buffer grows with chat history. */
public final class ChatArchive implements Closeable {
    private final File htmlFile, jsonFile;
    private final Writer html, json;
    private final ZipOutputStream zip;
    private final byte[] buffer = new byte[65536];
    private final SimpleDateFormat date = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
    private int count;

    private static Writer writer(File f) throws IOException {
        return new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8));
    }

    public ChatArchive(File directory, OutputStream output, String name, long id, String type) throws IOException {
        date.setTimeZone(TimeZone.getTimeZone("UTC"));
        htmlFile = new File(directory, "messages.html");
        jsonFile = new File(directory, "result.json");
        zip = new ZipOutputStream(new BufferedOutputStream(output));
        zip.setLevel(1);
        Writer h = null, j = null;
        try {
            h = writer(htmlFile);
            j = writer(jsonFile);
            h.write("<!doctype html><html><head><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'>"
                    + "<meta http-equiv=Content-Security-Policy content=\"default-src 'none'; style-src 'unsafe-inline'; img-src 'self'; media-src 'self'\">"
                    + "<title>" + escape(name) + "</title><style>body{color-scheme:light dark;font:16px system-ui;max-width:46rem;margin:auto;padding:1rem;overflow-wrap:anywhere}"
                    + "article{padding:1rem 0;border-bottom:1px solid #8886}time,small{opacity:.7;font-size:.82rem}p{white-space:pre-wrap}img,video{max-width:100%;max-height:32rem}a{color:#339feb}</style></head><body><h1>"
                    + escape(name) + "</h1><small>YGram · Newest first · UTC</small>");
            j.write("{\"name\":" + quote(name) + ",\"type\":" + quote(type) + ",\"id\":" + id + ",\"messages\":[");
            html = h;
            json = j;
        } catch (IOException ex) {
            if (h != null) try { h.close(); } catch (IOException ignored) {}
            if (j != null) try { j.close(); } catch (IOException ignored) {}
            zip.close();
            throw ex;
        }
    }

    public static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    static String quote(String s) {
        StringBuilder value = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') value.append('\\').append(c);
            else if (c < 32 || Character.isSurrogate(c)) value.append(String.format(Locale.US, "\\u%04x", (int) c));
            else value.append(c);
        }
        return value.append('"').toString();
    }

    private void copy(File input, String name) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        try (InputStream stream = new FileInputStream(input)) {
            int size;
            while ((size = stream.read(buffer)) != -1) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                zip.write(buffer, 0, size);
            }
        }
        zip.closeEntry();
    }

    public String media(int id, File file, String extension) throws IOException {
        if (id <= 0 || !extension.matches("[a-z0-9]{1,8}")) throw new IOException("Invalid media entry");
        String path = "media/" + id + "." + extension;
        copy(file, path);
        return path;
    }

    public void message(int id, int seconds, String sender, String senderId, String text, String kind,
                        String file, String fileName, int reply, int edited) throws IOException {
        String stamp = date.format(new Date(seconds * 1000L));
        if (count++ != 0) json.write(',');
        json.write("\n{\"id\":" + id + ",\"type\":\"message\",\"date\":" + quote(stamp) + ",\"date_unixtime\":"
                + quote(Integer.toString(seconds)) + ",\"from\":" + quote(sender) + ",\"from_id\":" + quote(senderId)
                + ",\"text\":" + quote(text));
        html.write("<article id='message" + id + "'><b dir=auto>" + escape(sender) + "</b> <time>" + stamp + "</time>");
        if (reply > 0) {
            json.write(",\"reply_to_message_id\":" + reply);
            html.write(" <a href='#message" + reply + "'>↩ " + reply + "</a>");
        }
        if (edited > 0) {
            json.write(",\"edited\":" + quote(date.format(new Date(edited * 1000L))));
            html.write(" <small>edited</small>");
        }
        html.write("<p dir=auto>" + escape(text) + "</p>");
        if (!kind.isEmpty()) {
            json.write(",\"media_type\":" + quote(kind));
            if (file != null) {
                if (!file.matches("media/[0-9]+[.][a-z0-9]{1,8}")) throw new IOException("Invalid media path");
                json.write(",\"file\":" + quote(file) + ",\"file_name\":" + quote(fileName));
                if ("photo".equals(kind)) html.write("<img loading=lazy alt='Photo' src='" + file + "'><br>");
                else if ("video".equals(kind)) html.write("<video controls preload=none src='" + file + "'></video><br>");
                else if ("voice".equals(kind) || "audio".equals(kind)) html.write("<audio controls preload=none src='" + file + "'></audio><br>");
                html.write("<a download href='" + file + "'>" + escape(fileName.isEmpty() ? kind : fileName) + "</a>");
            } else {
                html.write("<small>" + escape(kind) + " · attachment not included</small>");
            }
        }
        html.write("</article>\n");
        json.write('}');
    }

    public void finish() throws IOException {
        html.write("</body></html>");
        json.write("]}");
        json.close();
        html.close();
        zip.setLevel(6);
        copy(htmlFile, "messages.html");
        copy(jsonFile, "result.json");
        zip.finish();
    }

    @Override public void close() throws IOException {
        try (Writer h = html; Writer j = json; ZipOutputStream z = zip) {
            // Close all streams even after a cancellation or a failed write.
        } finally {
            htmlFile.delete();
            jsonFile.delete();
        }
    }
}
