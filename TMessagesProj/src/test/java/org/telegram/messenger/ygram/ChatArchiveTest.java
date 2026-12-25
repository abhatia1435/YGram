package org.telegram.messenger.ygram;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipFile;

import static org.junit.Assert.*;

public class ChatArchiveTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    private static String read(ZipFile z, String entry) throws IOException {
        try (InputStream in = z.getInputStream(z.getEntry(entry))) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test public void separateArchivesNeverMixIdenticalMessageIdsAfterRetry() throws Exception {
        ExportBatch batch = new ExportBatch(1, 23L, java.util.Arrays.asList(5L, -6L));
        File first = tmp.newFile("first.zip");
        File second = tmp.newFile("second.zip");
        writeChat(first, 5L, "first-only");
        batch.commit(5L);
        byte[] original = Files.readAllBytes(first.toPath());
        // Simulate returning from cancellation after the first archive was published.
        java.util.List<Long> remaining = batch.remaining(1, 23L);
        assertEquals(java.util.Collections.singletonList(-6L), remaining);
        writeChat(second, remaining.get(0), "second-only");
        batch.commit(remaining.get(0));
        assertArrayEquals(original, Files.readAllBytes(first.toPath()));
        try (ZipFile a = new ZipFile(first); ZipFile b = new ZipFile(second)) {
            for (String entry : new String[]{"messages.html", "result.json"}) {
                assertTrue(read(a, entry).contains("first-only"));
                assertFalse(read(a, entry).contains("second-only"));
                assertTrue(read(b, entry).contains("second-only"));
                assertFalse(read(b, entry).contains("first-only"));
            }
        }
    }

    private void writeChat(File archive, long dialog, String body) throws IOException {
        try (ChatArchive writer = new ChatArchive(tmp.newFolder(), new FileOutputStream(archive),
                "Same title", dialog, dialog > 0 ? "personal_chat" : "group")) {
            writer.message(20, 10, "QA", "1", body, "", null, "", 0, 0);
            writer.finish();
        }
    }

    @Test public void largeArchivePreservesMediaAcrossBufferBoundaries() throws Exception {
        File archive = tmp.newFile("large.zip");
        File media = tmp.newFile("payload");
        byte[] payload = new byte[131071];
        new java.util.Random(122).nextBytes(payload);
        Files.write(media.toPath(), payload);
        try (ChatArchive writer = new ChatArchive(tmp.getRoot(), new FileOutputStream(archive), "QA", -1L, "group")) {
            for (int i = 1; i <= 10000; i++) {
                String path = i % 500 == 0 ? writer.media(i, media, "jpg") : null;
                writer.message(i, i, "QA", "1", "row " + i, path == null ? "" : "photo", path, "", i - 1, 0);
            }
            writer.finish();
        }
        try (ZipFile z = new ZipFile(archive)) {
            assertEquals(22, z.size());
            assertEquals(10000, read(z, "messages.html").split("<article ", -1).length - 1);
            assertEquals(10000, read(z, "result.json").split("\\\"type\\\":\\\"message\\\"", -1).length - 1);
            for (int i = 500; i <= 10000; i += 500) {
                try (InputStream input = z.getInputStream(z.getEntry("media/" + i + ".jpg"))) {
                    assertArrayEquals(payload, input.readAllBytes());
                }
            }
        }
    }

    @Test public void roundTripWithMediaAndUntrustedText() throws Exception {
        File archive = tmp.newFile("test.zip");
        File media = tmp.newFile("sample");
        Files.write(media.toPath(), "synthetic".getBytes(StandardCharsets.UTF_8));
        try (ChatArchive writer = new ChatArchive(tmp.getRoot(), new FileOutputStream(archive), "<chat>", -123L, "group")) {
            String path = writer.media(43, media, "jpg");
            writer.message(43, 1, "A&B", "22", "🧪\"\\\n<script>", "photo", path, "../<img>.jpg", 7, 2);
            writer.message(7, 0, "Sender", "22", "مرحبا", "", null, "", 0, 0);
            writer.finish();
        }
        try (ZipFile z = new ZipFile(archive)) {
            assertEquals(3, z.size());
            assertEquals("synthetic", read(z, "media/43.jpg"));
            String json = read(z, "result.json");
            assertTrue(json.contains("\"text\":\"\\ud83e\\uddea\\\"\\\\\\u000a<script>\""));
            assertTrue(json.contains("\"reply_to_message_id\":7"));
            assertTrue(json.contains("},\n{\"id\":7"));
            assertTrue(json.endsWith("}]}"));
            String html = read(z, "messages.html");
            assertTrue(html.contains("A&amp;B"));
            assertTrue(html.contains("مرحبا"));
            assertTrue(html.contains("1970-01-01T00:00:01Z"));
            assertTrue(html.contains("&lt;script&gt;"));
            assertFalse(html.contains("<script>"));
            assertTrue(html.contains("href='media/43.jpg'"));
            assertTrue(html.contains("href='#message7'"));
        }
        assertEquals(2, tmp.getRoot().list().length);
    }

    @Test public void emptyArchiveAndCleanup() throws Exception {
        File archive = tmp.newFile();
        try (ChatArchive writer = new ChatArchive(tmp.getRoot(), new FileOutputStream(archive), "Chat", 2, "personal_chat")) {
            writer.finish();
        }
        try (ZipFile z = new ZipFile(archive)) {
            assertEquals("{\"name\":\"Chat\",\"type\":\"personal_chat\",\"id\":2,\"messages\":[]}", read(z, "result.json"));
        }
        assertEquals(1, tmp.getRoot().list().length);
    }

    @Test public void invalidZipPathsAndCancellationRemoveScratchFiles() throws Exception {
        try (ChatArchive writer = new ChatArchive(tmp.getRoot(), new ByteArrayOutputStream(), "Test", 1, "channel")) {
            try {
                writer.media(1, tmp.getRoot(), "../../foo");
                fail("unsafe zip entry");
            } catch (IOException e) {
                assertEquals("Invalid media entry", e.getMessage());
            }
            writer.message(1, 0, "", "", "", "", null, "", 0, 0);
        }
        assertEquals(0, tmp.getRoot().list().length);
    }
}