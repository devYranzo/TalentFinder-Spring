-- Registro de consultas de búsqueda (trazabilidad del uso de IA, EU AI Act; RGPD art. 5.2).
-- El texto de una consulta puede contener nombres de personas: es dato personal.
-- Hay que purgarlo pasado el plazo de retención (job de purga en una fase posterior).
-- Sin clave foránea a users a propósito, igual que audit_log; sí cae en cascada con la organización.
CREATE TABLE search_log
(
    id              BIGSERIAL PRIMARY KEY,
    organization_id BIGINT       NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    user_id         BIGINT,
    query           VARCHAR(500) NOT NULL,
    result_count    INT          NOT NULL CHECK (result_count >= 0),
    embedding_model VARCHAR(100) NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_search_log_org_time ON search_log (organization_id, created_at DESC);
CREATE INDEX idx_search_log_time ON search_log (created_at);