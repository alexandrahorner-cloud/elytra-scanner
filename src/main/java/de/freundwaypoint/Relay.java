package de.freundwaypoint;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Schickt kurze Texte an alle mit demselben Freundes-Code, ohne den Minecraft-Chat.
 * Die Vermittlung läuft über öffentliche MQTT-Server. Sie sehen nur verschlüsselte Daten (AES-GCM),
 * Schlüssel und Kanalname werden aus dem Code berechnet.
 */
public final class Relay implements AutoCloseable {
    // beide gleichzeitig, damit es weiterläuft, wenn einer ausfällt
    private static final List<URI> SERVERS = List.of(
            URI.create("wss://broker.emqx.io:8084/mqtt"), URI.create("wss://broker.hivemq.com:8884/mqtt"));
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int NONCE = 12, MAX_PACKET = 4096;

    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "Freund-Waypoint");
        thread.setDaemon(true);
        return thread;
    });
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private final Consumer<String> receiver;
    private volatile List<Link> links = List.of();
    private volatile boolean closed;
    private SecretKeySpec key;
    private byte[] topic;

    public Relay(String code, Consumer<String> receiver) {
        this.receiver = receiver;
        worker.execute(() -> {
            try {
                byte[] raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(
                        code.toCharArray(), "freund-waypoint".getBytes(StandardCharsets.UTF_8), 200_000, 512)).getEncoded();
                key = new SecretKeySpec(raw, 0, 32, "AES");
                byte[] hash = MessageDigest.getInstance("SHA-256").digest(Arrays.copyOfRange(raw, 32, 64));
                topic = ("freundwp/" + HexFormat.of().formatHex(hash, 0, 16)).getBytes(StandardCharsets.US_ASCII);
                links = SERVERS.stream().map(Link::new).toList();
                worker.scheduleWithFixedDelay(() -> links.forEach(Link::check), 0, 5, TimeUnit.SECONDS);
            } catch (Exception e) {
                FreundWaypoint.LOGGER.error("Verschlüsselung nicht verfügbar", e);
            }
        });
    }

    public boolean connected() {
        return links.stream().anyMatch(link -> link.ready);
    }

    public void send(String text) {
        if (closed || !connected()) return;
        worker.execute(() -> {
            try {
                byte[] packet = packet(0x30, field(topic), encrypt(text));
                links.forEach(link -> link.write(packet));
            } catch (Exception e) {
                FreundWaypoint.LOGGER.warn("Position nicht gesendet: {}", e.toString());
            }
        });
    }

    @Override
    public void close() {
        closed = true;
        links.forEach(Link::drop);
        worker.shutdownNow();
        http.shutdownNow();
    }

    private byte[] encrypt(String text) throws Exception {
        byte[] nonce = new byte[NONCE];
        RANDOM.nextBytes(nonce);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
        return join(nonce, cipher.doFinal(text.getBytes(StandardCharsets.UTF_8)));
    }

    /** null, wenn es nicht mit unserem Code verschlüsselt oder verändert wurde. */
    private String decrypt(byte[] data) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, data, 0, NONCE));
            return new String(cipher.doFinal(data, NONCE, data.length - NONCE), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- MQTT 3.1.1

    private static byte[] join(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) out.writeBytes(part);
        return out.toByteArray();
    }

    private static byte[] field(byte[] text) {
        return join(new byte[]{(byte) (text.length >> 8), (byte) text.length}, text);
    }

    private static byte[] packet(int type, byte[]... parts) {
        byte[] body = join(parts);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(type);
        int left = body.length;
        do {
            int digit = left % 128;
            left /= 128;
            out.write(left > 0 ? digit | 128 : digit);
        } while (left > 0);
        out.writeBytes(body);
        return out.toByteArray();
    }

    private final class Link implements WebSocket.Listener {
        private final URI server;
        private volatile WebSocket socket;
        private volatile boolean ready;
        private volatile long lastData;
        private boolean connecting;
        private int failures;
        private long nextTry;
        private byte[] buffer = new byte[0];

        Link(URI server) {
            this.server = server;
        }

        /** Alle 5 Sekunden: verbinden oder Lebenszeichen schicken. */
        void check() {
            long now = System.currentTimeMillis();
            if (socket != null) {
                if (now - lastData > 40_000) drop();
                else if (ready) write(new byte[]{(byte) 0xC0, 0});
                return;
            }
            if (connecting || closed || now < nextTry) return;
            connecting = true;
            http.newWebSocketBuilder().subprotocols("mqtt").connectTimeout(Duration.ofSeconds(8))
                    .buildAsync(server, this).whenComplete((ws, error) -> worker.execute(() -> {
                        connecting = false;
                        if (error != null) {
                            failures++;
                            nextTry = System.currentTimeMillis() + Math.min(60_000, 5_000L * failures);
                            FreundWaypoint.LOGGER.info("{} nicht erreichbar", server.getHost());
                            return;
                        }
                        buffer = new byte[0];
                        lastData = System.currentTimeMillis();
                        socket = ws;
                        byte[] id = new byte[8];
                        RANDOM.nextBytes(id);
                        write(packet(0x10, field("MQTT".getBytes(StandardCharsets.US_ASCII)), new byte[]{4, 2, 0, 60},
                                field(("fw" + HexFormat.of().formatHex(id)).getBytes(StandardCharsets.US_ASCII))));
                    }));
        }

        void write(byte[] packet) {
            WebSocket ws = socket;
            if (ws == null) return;
            try {
                ws.sendBinary(ByteBuffer.wrap(packet), true).get(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                drop();
            }
        }

        void drop() {
            WebSocket ws = socket;
            socket = null;
            ready = false;
            if (ws != null) ws.abort();
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket ws, ByteBuffer data, boolean last) {
            byte[] bytes = new byte[data.remaining()];
            data.get(bytes);
            ws.request(1);
            if (!closed) worker.execute(() -> read(bytes));
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket ws, int status, String reason) {
            if (socket == ws) drop();
            return null;
        }

        @Override
        public void onError(WebSocket ws, Throwable error) {
            if (socket == ws) drop();
        }

        private void read(byte[] bytes) {
            lastData = System.currentTimeMillis();
            buffer = join(buffer, bytes);
            while (buffer.length >= 2) {
                int length = 0, shift = 0, at = 1;
                boolean complete = false;
                while (at < buffer.length && at <= 4) {
                    int digit = buffer[at++] & 255;
                    length |= (digit & 127) << shift;
                    shift += 7;
                    if (digit < 128) {
                        complete = true;
                        break;
                    }
                }
                if (length > MAX_PACKET || !complete && at > 4) {
                    drop();
                    return;
                }
                if (!complete || buffer.length < at + length) return;
                byte[] body = Arrays.copyOfRange(buffer, at, at + length);
                int type = buffer[0] >> 4 & 15;
                buffer = Arrays.copyOfRange(buffer, at + length, buffer.length);
                handle(type, body);
            }
        }

        private void handle(int type, byte[] body) {
            if (type == 2) { // CONNACK
                if (body.length < 2 || body[1] != 0) {
                    drop();
                    return;
                }
                write(packet(0x82, new byte[]{0, 1}, field(topic), new byte[]{0}));
            } else if (type == 9) { // SUBACK
                failures = 0;
                ready = true;
            } else if (type == 3 && body.length > 2) { // PUBLISH, QoS 0
                int start = 2 + ((body[0] & 255) << 8 | body[1] & 255);
                if (body.length <= start + NONCE) return;
                String text = decrypt(Arrays.copyOfRange(body, start, body.length));
                if (text != null) receiver.accept(text);
            }
        }
    }
}
