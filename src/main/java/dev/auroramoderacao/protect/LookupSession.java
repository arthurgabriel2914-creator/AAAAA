package dev.auroramoderacao.protect;

import java.util.List;

/** Resultado de uma busca guardado para paginacao (chat e menu). */
public record LookupSession(String title, Query query, List<Result> results) {
}
