package com.inventory.e2e;

import org.testcontainers.containers.PostgreSQLContainer;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * The real system under test: a throwaway PostgreSQL, the packaged API and the built client.
 * Started once per test run and stopped when the JVM exits.
 */
final class Stack {
    static final String ADMIN = "e2e-admin";
    static final String PASSWORD = "e2e-password-123";

    private static final Path ROOT = Path.of("..").toAbsolutePath().normalize();
    private static final Path LOGS = Path.of("target", "e2e-artifacts").toAbsolutePath();
    private static String url;
    private static RuntimeException startFailure;

    private Stack() {
    }

    static synchronized String url() {
        if (startFailure != null) throw startFailure; // start once: a retry would only repeat the wait
        if (url == null) {
            try {
                url = start();
            } catch (RuntimeException e) {
                startFailure = e;
                throw e;
            }
        }
        return url;
    }

    private static String start() {
        var jar = require(ROOT.resolve("backend/target/inventory-api-0.1.0-SNAPSHOT.jar"),
                "mvn -B -f backend/pom.xml package -DskipTests");
        var frontend = ROOT.resolve("frontend");
        require(frontend.resolve("dist/index.html"), "npm ci && npm run build   (in frontend/)");
        var vite = require(frontend.resolve("node_modules/vite/bin/vite.js"), "npm ci   (in frontend/)");

        var database = new PostgreSQLContainer<>("postgres:18-alpine");
        database.start();
        try {
            Files.createDirectories(LOGS);
            int apiPort = freePort();
            int webPort = freePort();
            var java = Path.of(System.getProperty("java.home"), "bin", "java").toString();

            var api = launch("backend.log", ROOT, List.of(java, "-jar", jar.toString(), "--server.port=" + apiPort), Map.of(
                    "DB_URL", database.getJdbcUrl(),
                    "DB_USERNAME", database.getUsername(),
                    "DB_PASSWORD", database.getPassword(),
                    "APP_BOOTSTRAP_ADMIN_USERNAME", ADMIN,
                    "APP_BOOTSTRAP_ADMIN_PASSWORD", PASSWORD,
                    "SESSION_COOKIE_SECURE", "false"));
            var web = launch("frontend.log", frontend,
                    List.of("node", vite.toString(), "preview", "--port", String.valueOf(webPort), "--strictPort", "--bypass-lock"),
                    Map.of("API_URL", "http://127.0.0.1:" + apiPort));

            var base = "http://127.0.0.1:" + webPort;
            awaitReady(base + "/api/v1/auth/csrf", api, web); // answers only once both client and API are up
            return base;
        } catch (IOException e) {
            throw new IllegalStateException("Could not start the application under test", e);
        }
    }

    private static Path require(Path file, String howToBuild) {
        if (!Files.exists(file)) {
            throw new IllegalStateException(file + " is missing. Build it first: " + howToBuild);
        }
        return file;
    }

    private static int freePort() throws IOException {
        try (var socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static Process launch(String log, Path directory, List<String> command, Map<String, String> environment)
            throws IOException {
        var builder = new ProcessBuilder(command).directory(directory.toFile())
                .redirectErrorStream(true).redirectOutput(LOGS.resolve(log).toFile());
        builder.environment().putAll(environment);
        var process = builder.start();
        Runtime.getRuntime().addShutdownHook(new Thread(process::destroy));
        return process;
    }

    private static void awaitReady(String address, Process... processes) {
        // HTTP/1.1 only: the default HTTP/2 upgrade request is never answered by the preview server.
        var client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
        var request = HttpRequest.newBuilder(URI.create(address)).timeout(Duration.ofSeconds(5)).build();
        var deadline = Instant.now().plusSeconds(120);
        while (Instant.now().isBefore(deadline) && Arrays.stream(processes).allMatch(Process::isAlive)) {
            try {
                if (client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() == 200) return;
            } catch (IOException notYetListening) {
                // keep waiting
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalStateException("The application did not start; see the logs in " + LOGS);
    }
}
