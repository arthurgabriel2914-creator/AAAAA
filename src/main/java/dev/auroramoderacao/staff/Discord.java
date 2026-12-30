package dev.auroramoderacao.staff;

import dev.auroramoderacao.AuroraModeracao;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Envia avisos para um webhook do Discord, fora da thread principal. */
public final class Discord {

    private final AuroraModeracao plugin;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    // uma mensagem por vez; se a fila encher, descarta as mais antigas
    private final ThreadPoolExecutor queue = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(100), new ThreadPoolExecutor.DiscardOldestPolicy());

    public Discord(AuroraModeracao plugin) {
        this.plugin = plugin;
    }

    /** category: punishments, alerts, rollback ou chat-filter. */
    public void send(String category, String text) {
        String url = plugin.getConfig().getString("discord.webhook-url", "");
        if (url == null || url.isBlank() || queue.isShutdown()) return;
        if (!plugin.getConfig().getBoolean("discord.events." + category, true)) return;
        String content = text.length() > 1900 ? text.substring(0, 1900) : text;
        // allowed_mentions vazio: ninguem consegue marcar @everyone pelo motivo de uma punicao
        String body = "{\"content\":\"" + json(content) + "\",\"allowed_mentions\":{\"parse\":[]}}";
        queue.execute(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(url.trim()))
                        .timeout(Duration.ofSeconds(10))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build();
                int code = http.send(req, HttpResponse.BodyHandlers.discarding()).statusCode();
                if (code >= 300) plugin.getLogger().warning("Webhook do Discord respondeu " + code);
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                // nao registra a URL: ela e um segredo
                plugin.getLogger().warning("Falha no webhook do Discord: " + e.getClass().getSimpleName());
            }
        });
    }

    static String json(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c == '\n') b.append("\\n");
            else if (c < 0x20) b.append(' ');
            else b.append(c);
        }
        return b.toString();
    }

    public void shutdown() {
        queue.shutdown();
        try {
            queue.awaitTermination(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
