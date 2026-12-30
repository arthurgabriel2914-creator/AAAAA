package dev.auroramoderacao.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Utilidades de texto: MiniMessage, duracoes, small caps. */
public final class Text {

    public static final MiniMessage MM = MiniMessage.miniMessage();
    private static final Pattern DURATION = Pattern.compile("(\\d+)(mo|y|w|d|h|m|s)", Pattern.CASE_INSENSITIVE);
    private static final String NORMAL = "abcdefghijklmnopqrstuvwxyz";
    private static final String SMALL = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";

    private Text() {
    }

    public static Component mm(String input, TagResolver... resolvers) {
        return MM.deserialize(input, resolvers);
    }

    /** Remove o italico padrao de nomes/lores de itens. */
    public static Component plain(Component c) {
        return c.decoration(TextDecoration.ITALIC, false);
    }

    public static String toPlain(Component c) {
        return PlainTextComponentSerializer.plainText().serialize(c);
    }

    private static String stripAccents(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }

    private static char smallChar(char ch) {
        int i = NORMAL.indexOf(ch);
        return i >= 0 ? SMALL.charAt(i) : ch;
    }

    /** Converte para letras pequenas (ᴀʙᴄ). Acentos sao removidos (small caps nao tem acento). */
    public static String small(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (char ch : stripAccents(s).toLowerCase().toCharArray()) {
            sb.append(smallChar(ch));
        }
        return sb.toString();
    }

    /** Small caps em um texto MiniMessage, sem mexer dentro das tags (<#hex>, <player>...). */
    public static String smallMm(String mm) {
        StringBuilder sb = new StringBuilder(mm.length());
        boolean inTag = false;
        for (char ch : stripAccents(mm).toCharArray()) {
            if (ch == '<') inTag = true;
            if (inTag) {
                sb.append(ch);
            } else {
                sb.append(smallChar(Character.toLowerCase(ch)));
            }
            if (ch == '>') inTag = false;
        }
        return sb.toString();
    }

    /**
     * Converte "30m", "2h", "7d", "1d12h", "perm".
     * @return duracao em ms; 0 = permanente; -1 = invalido
     */
    public static long parseDuration(String s) {
        if (s == null || s.isEmpty()) return -1;
        String l = s.toLowerCase();
        if (l.equals("perm") || l.equals("permanent") || l.equals("perma") || l.equals("permanente")) {
            return 0;
        }
        Matcher m = DURATION.matcher(l);
        long total = 0;
        int end = 0;
        while (m.find()) {
            if (m.start() != end) return -1;
            end = m.end();
            long n = Long.parseLong(m.group(1));
            total += n * unit(m.group(2));
        }
        if (end != l.length() || total <= 0) return -1;
        return total;
    }

    private static long unit(String u) {
        return switch (u) {
            case "s" -> 1000L;
            case "m" -> 60_000L;
            case "h" -> 3_600_000L;
            case "d" -> 86_400_000L;
            case "w" -> 604_800_000L;
            case "mo" -> 2_592_000_000L;
            case "y" -> 31_536_000_000L;
            default -> 0L;
        };
    }

    public static boolean looksLikeDuration(String s) {
        return parseDuration(s) >= 0;
    }

    /** Duracao legivel: "2d 3h". */
    public static String formatDuration(long ms) {
        if (ms <= 0) return "permanente";
        long s = ms / 1000;
        long d = s / 86400;
        long h = (s % 86400) / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        StringBuilder sb = new StringBuilder();
        if (d > 0) sb.append(d).append("d ");
        if (h > 0) sb.append(h).append("h ");
        if (m > 0 && d == 0) sb.append(m).append("m ");
        if (sec > 0 && d == 0 && h == 0) sb.append(sec).append("s ");
        String out = sb.toString().trim();
        return out.isEmpty() ? "0s" : out;
    }

    public static String formatDate(long epochMs) {
        return new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date(epochMs));
    }
}
