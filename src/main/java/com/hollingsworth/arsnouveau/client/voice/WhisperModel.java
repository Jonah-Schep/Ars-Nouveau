package com.hollingsworth.arsnouveau.client.voice;

import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;

/**
 * The speech model file. It is too large to ship in the mod, so players download it once with a command.
 */
public final class WhisperModel {
    public static final int SIZE_MB = 78;
    private static final String FILE_NAME = "ggml-tiny.en.bin";
    // Pinned to a commit so the file always matches the checksum.
    private static final URI SOURCE = URI.create("https://huggingface.co/ggerganov/whisper.cpp/resolve/5359861c739e955e79d9a303bcbc70fb988958b1/" + FILE_NAME);
    private static final String SHA_256 = "921e4cf8686fdd993dcd081a5da5b6c365bfde1162e72b08d75ac75289920b1f";

    private WhisperModel() {
    }

    public static Path path() {
        return FMLPaths.GAMEDIR.get().resolve("ars_nouveau").resolve("voice").resolve(FILE_NAME);
    }

    public static boolean isInstalled() {
        return Files.isRegularFile(path());
    }

    public static void download() throws IOException, InterruptedException {
        Files.createDirectories(path().getParent());
        Path partial = Files.createTempFile(path().getParent(), FILE_NAME, ".part");
        try (HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(20))
                .build()) {
            HttpResponse<InputStream> response = client.send(HttpRequest.newBuilder(SOURCE).build(), HttpResponse.BodyHandlers.ofInputStream());
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream body = new DigestInputStream(response.body(), digest)) {
                if (response.statusCode() != 200) {
                    throw new IOException("Server returned status " + response.statusCode());
                }
                Files.copy(body, partial, StandardCopyOption.REPLACE_EXISTING);
            }
            if (!HexFormat.of().formatHex(digest.digest()).equals(SHA_256)) {
                throw new IOException("Downloaded file did not match the expected checksum");
            }
            Files.move(partial, path(), StandardCopyOption.REPLACE_EXISTING);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        } finally {
            Files.deleteIfExists(partial);
        }
    }
}
