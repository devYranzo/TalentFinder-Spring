package dev.enekoyranzo.talentfinder.indexing;

import dev.enekoyranzo.talentfinder.audit.AuditService;
import dev.enekoyranzo.talentfinder.common.RequestUtils;
import dev.enekoyranzo.talentfinder.security.AuthenticatedUser;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

// ADMIN también pasa: la jerarquía de roles lo incluye.
@RestController
@RequestMapping("/indexing")
@PreAuthorize("hasRole('RECRUITER')")
public class IndexingController {

    public record StatusResponse(long pending, long indexing, long indexed, long failed, String embeddingModel) {
    }

    public record QueuedResponse(int queued) {
    }

    private final IndexingControlService control;
    private final TextEmbedder embedder;
    private final AuditService audit;

    public IndexingController(IndexingControlService control, TextEmbedder embedder, AuditService audit) {
        this.control = control;
        this.embedder = embedder;
        this.audit = audit;
    }

    @GetMapping("/status")
    public StatusResponse status(@AuthenticationPrincipal AuthenticatedUser actor) {
        IndexingControlService.Status s = control.status(actor.organizationId());
        return new StatusResponse(s.pending(), s.indexing(), s.indexed(), s.failed(), embedder.modelId());
    }

    /** Reindexa un documento (por ejemplo, tras un fallo). Es asíncrono: responde 202 y lo hace el trabajador. */
    @PostMapping("/documents/{id}")
    public ResponseEntity<Map<String, String>> reindexDocument(@PathVariable Long id,
                                                               @AuthenticationPrincipal AuthenticatedUser actor,
                                                               HttpServletRequest request) {
        control.reindexDocument(actor.organizationId(), id);

        audit.record(actor.organizationId(), actor.userId(), "INDEX_REINDEX", "SUCCESS",
                RequestUtils.clientIp(request), "document=" + id);

        return ResponseEntity.accepted().body(Map.of("indexStatus", "PENDING"));
    }

    /** Reindexa todos los documentos de la organización. Solo administradores. */
    @PostMapping("/reindex-all")
    @PreAuthorize("hasRole('ADMIN')")
    public QueuedResponse reindexAll(@AuthenticationPrincipal AuthenticatedUser actor, HttpServletRequest request) {
        int queued = control.reindexAll(actor.organizationId());

        audit.record(actor.organizationId(), actor.userId(), "INDEX_REINDEX_ALL", "SUCCESS",
                RequestUtils.clientIp(request), "queued=" + queued);

        return new QueuedResponse(queued);
    }
}