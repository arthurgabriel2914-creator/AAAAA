package dev.auroramoderacao.protect;

import dev.auroramoderacao.util.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Filtros de uma busca / rollback (u: t: r: a: i: e: w:). */
public final class Query {

    public List<String> users = new ArrayList<>();
    /** Epoch ms do inicio da janela; 0 = sem limite de tempo. */
    public long since;
    public String world;
    public int cx;
    public int cy;
    public int cz;
    /** -1 = sem limite de raio. */
    public int radius = -1;
    /** null = blocos + containers. */
    public Category category;
    /** Acoes de bloco aceitas (null = todas). */
    public Set<Integer> blockActions;
    /** Container: 0 retirou / 1 guardou. Sessao: 0 saiu / 1 entrou. -1 = ambos. */
    public int dir = -1;
    public List<String> include = new ArrayList<>();
    public List<String> exclude = new ArrayList<>();
    /** null = qualquer, 0 = nao revertido, 1 = revertido. */
    public Integer rolled;
    public List<Long> blockIds;
    public List<Long> itemIds;
    public int limit = 500;

    public Query copy() {
        Query q = new Query();
        q.users = new ArrayList<>(users);
        q.since = since;
        q.world = world;
        q.cx = cx;
        q.cy = cy;
        q.cz = cz;
        q.radius = radius;
        q.category = category;
        q.blockActions = blockActions;
        q.dir = dir;
        q.include = new ArrayList<>(include);
        q.exclude = new ArrayList<>(exclude);
        q.rolled = rolled;
        q.blockIds = blockIds;
        q.itemIds = itemIds;
        q.limit = limit;
        return q;
    }

    /** Texto curto com os filtros ativos (para titulos e lores). */
    public String describe() {
        List<String> parts = new ArrayList<>();
        if (!users.isEmpty()) parts.add("jogador " + String.join(",", users));
        if (since > 0) parts.add("últimos " + Text.formatDuration(System.currentTimeMillis() - since));
        if (radius >= 0) parts.add("raio " + radius);
        else if (world != null) parts.add("mundo " + world);
        else parts.add("global");
        if (category != null) parts.add(category.label);
        if (!include.isEmpty()) parts.add("só " + String.join(",", include));
        if (!exclude.isEmpty()) parts.add("sem " + String.join(",", exclude));
        return String.join(" · ", parts);
    }
}
