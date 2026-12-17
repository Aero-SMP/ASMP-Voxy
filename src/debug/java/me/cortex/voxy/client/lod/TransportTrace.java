package me.cortex.voxy.client.lod;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.SocketException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/** Local-only Voxy QUIC diagnostics. Never record addresses, session tokens or packet contents. */
final class TransportTrace {
    private static final Path LOG = Path.of("logs", "voxy-transport.log");
    private static final AtomicLong SECTIONS = new AtomicLong();
    private static final AtomicReference<String> NOTICE = new AtomicReference<>();
    private static long attempt, started, previousNotice;
    private static boolean initialized;
    private TransportTrace() {}

    static DatagramSocket socket() throws SocketException {
        return new TransportDebugTelemetry.Socket();
    }
    static void section() { SECTIONS.incrementAndGet(); }
    static String notice() { return NOTICE.getAndSet(null); }

    static synchronized void event(String phase, Throwable failure) {
        long now = System.nanoTime();
        if (phase.equals("connecting")) {
            started = now;
            attempt++;
        }
        var text = new StringBuilder(Instant.now().toString()).append(" attempt=").append(attempt)
                .append(" phase=").append(phase)
                .append(" elapsedMs=").append(started == 0 ? 0 : TimeUnit.NANOSECONDS.toMillis(now - started))
                .append(" sections=").append(SECTIONS.get())
                .append(TransportDebugTelemetry.snapshot());
        if (failure != null) {
            Throwable current = failure;
            for (int depth = 0; depth < 8; depth++) {
                text.append(System.lineSeparator()).append("  ").append(summary(current));
                var stack = current.getStackTrace();
                for (int n = 0; n < Math.min(5, stack.length); n++)
                    text.append(System.lineSeparator()).append("    ").append(stack[n]);
                if (current.getCause() == null || current.getCause() == current) break;
                current = current.getCause();
            }
            if (previousNotice == 0 || now - previousNotice > TimeUnit.SECONDS.toNanos(60)) {
                previousNotice = now;
                NOTICE.set("Voxy " + phase + " / " + summary(current) + " (logs/voxy-transport.log)");
            }
        }
        try {
            Files.createDirectories(LOG.getParent());
            if (!initialized || !Files.exists(LOG, LinkOption.NOFOLLOW_LINKS) || Files.size(LOG) > 1024 * 1024) {
                Files.writeString(LOG, "Voxy 0.2.274 transport debug" + System.lineSeparator(),
                        LinkOption.NOFOLLOW_LINKS, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
                initialized = true;
            }
            Files.writeString(LOG, text.append(System.lineSeparator()), LinkOption.NOFOLLOW_LINKS,
                    StandardOpenOption.APPEND);
        } catch (IOException | SecurityException ignored) {
            // Diagnostics must not interrupt the connection or its cleanup.
        }
    }

    private static String summary(Throwable error) {
        String message = String.valueOf(error.getMessage()).replace('\n', ' ').replace('\r', ' ');
        if (message.length() > 200) message = message.substring(0, 200);
        return error.getClass().getSimpleName() + " " + message.replaceAll("(?i)[a-f0-9]{32,}", "[redacted]");
    }
}
