package com.nca.sistema_miiase_app.config;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nca.sistema_miiase_app.service.extraction.ExtractionIngestionService;
import com.nca.sistema_miiase_app.service.extraction.NormalizedExtractionReader;

/**
 * One-off batch load of a pipeline JSONL through the same ingestion used by POST /api/admin/extracoes.
 * Usage: --sidpb.import.jsonl=/data/file.jsonl [--sidpb.import.limit=1] --spring.main.web-application-type=none
 */
@Configuration
@ConditionalOnProperty("sidpb.import.jsonl")
public class ExtractionImportRunner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ExtractionImportRunner.class);
    private final ExtractionIngestionService ingestion;
    private final Environment environment;
    private final ConfigurableApplicationContext context;

    public ExtractionImportRunner(ExtractionIngestionService ingestion, Environment environment, ConfigurableApplicationContext context) {
        this.ingestion = ingestion;
        this.environment = environment;
        this.context = context;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        Path file = Path.of(environment.getRequiredProperty("sidpb.import.jsonl"));
        int limit = environment.getProperty("sidpb.import.limit", Integer.class, Integer.MAX_VALUE);
        ObjectMapper json = new ObjectMapper();
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        int processed = 0, created = 0, empty = 0, failed = 0;
        log.info("[importacao] arquivo={} linhas={} limite={}", file.getFileName(), lines.size(), limit == Integer.MAX_VALUE ? "todas" : limit);
        for (String line : lines) {
            if (line.isBlank()) continue;
            if (processed >= limit) break;
            processed++;
            try {
                JsonNode node = json.readTree(line);
                // Normalized delivery (pipeline v2) or the legacy {"id","model","sumarization"} envelope.
                var outcome = NormalizedExtractionReader.isNormalized(node) ? ingestion.ingestNormalized(line)
                        : ingestion.ingest(new ExtractionIngestionService.Payload(
                                node.path("id").asText(null), node.path("model").asText(null), node.get("sumarization")));
                if (outcome.created()) created++;
                if (outcome.submissionId() == null) empty++;
                log.info("[importacao] {} submissao={} qualidade={} ocorrencias={} locais={} id={}",
                        outcome.created() ? "NOVA" : outcome.submissionId() == null ? "SEM_OCORRENCIAS" : "JA_EXISTIA",
                        outcome.submissionId(), outcome.quality(),
                        outcome.occurrences(), outcome.byPrecision(), abbreviate(outcome.externalId()));
            } catch (Exception error) {
                failed++;
                log.warn("[importacao] ERRO linha {}: {}", processed, describe(error));
            }
        }
        log.info("[importacao] fim: processadas={} novas={} sem_ocorrencias={} erros={}", processed, created, empty, failed);
        if (environment.getProperty("sidpb.import.exit", Boolean.class, true)) {
            System.exit(org.springframework.boot.SpringApplication.exit(context, () -> 0));
        }
    }

    /**
     * What went wrong, without the content of the line: JSON and database messages can quote it
     * ("Failing row contains ..."), so only the type, the JSON position or the SQL state are logged.
     */
    private static String describe(Exception error) {
        if (error instanceof JsonProcessingException invalid) {
            var where = invalid.getLocation();
            return "JSON invalido" + (where == null ? "" : " (coluna " + where.getColumnNr() + ")");
        }
        if (error instanceof org.springframework.web.server.ResponseStatusException rejected) {
            return rejected.getStatusCode() + " " + rejected.getReason(); // messages written by the ingestion itself
        }
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof java.sql.SQLException sql) return error.getClass().getSimpleName() + " (SQLState " + sql.getSQLState() + ")";
        }
        return error.getClass().getSimpleName();
    }

    private static String abbreviate(String value) {
        return value == null || value.length() <= 90 ? value : value.substring(0, 87) + "...";
    }
}
