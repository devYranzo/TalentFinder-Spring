package dev.enekoyranzo.talentfinder.search;

import dev.enekoyranzo.talentfinder.audit.AuditService;
import dev.enekoyranzo.talentfinder.common.RequestUtils;
import dev.enekoyranzo.talentfinder.security.AuthenticatedUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// ADMIN también pasa: la jerarquía de roles lo incluye.
@RestController
@RequestMapping("/search")
@PreAuthorize("hasRole('RECRUITER')")
public class SearchController {

    private final SearchService searchService;
    private final AuditService audit;

    public SearchController(SearchService searchService, AuditService audit) {
        this.searchService = searchService;
        this.audit = audit;
    }

    @PostMapping
    public SearchResponse search(@Valid @RequestBody SearchRequest body,
                                 @AuthenticationPrincipal AuthenticatedUser actor,
                                 HttpServletRequest request) {
        SearchResponse response = searchService.search(
                actor.organizationId(), actor.userId(), body.query(), body.limit());

        // La auditoría guarda solo números: el texto de la consulta puede contener nombres.
        audit.record(actor.organizationId(), actor.userId(), "SEARCH", "SUCCESS",
                RequestUtils.clientIp(request),
                "results=" + response.results().size() + ", discarded=" + response.discarded());

        return response;
    }
}