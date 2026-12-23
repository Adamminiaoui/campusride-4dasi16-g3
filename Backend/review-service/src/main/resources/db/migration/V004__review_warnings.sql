-- Avertissements deja transmis a User. Pas de cle etrangere : la trace survit a la suppression d'un avis.
CREATE TABLE IF NOT EXISTS review_warnings (
    report_id BIGINT NOT NULL PRIMARY KEY,
    user_id BIGINT NOT NULL
) ENGINE=InnoDB;
