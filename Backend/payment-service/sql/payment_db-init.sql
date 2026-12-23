-- =============================================================================
-- Script d'initialisation de la base de données payment_db
-- CampusRide — payment-service
-- =============================================================================
-- Ce script est fourni à des fins de documentation de l'équipe.
-- Il ne doit PAS être exécuté tel quel en production sans révision.
-- Le mot de passe ci-dessous est FICTIF : remplacer <MOT_DE_PASSE> par la
-- valeur réelle avant tout déploiement. Ne JAMAIS committer le mot de passe réel.
-- =============================================================================

-- Création de la base (si elle n'existe pas déjà)
CREATE DATABASE IF NOT EXISTS payment_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

-- Création de l'utilisateur applicatif avec droits limités
-- (jamais root pour l'application en production)
CREATE USER IF NOT EXISTS 'payment_svc'@'localhost' IDENTIFIED BY '<MOT_DE_PASSE>';

-- Droits limités : SELECT, INSERT, UPDATE, DELETE uniquement sur payment_db
GRANT SELECT, INSERT, UPDATE, DELETE ON payment_db.* TO 'payment_svc'@'localhost';

FLUSH PRIVILEGES;

-- =============================================================================
-- Table refunds (créée automatiquement par Hibernate ddl-auto=update en dev)
-- Fournie ici pour référence et vérification manuelle.
-- =============================================================================
USE payment_db;

CREATE TABLE IF NOT EXISTS refunds (
    id          BIGINT          NOT NULL AUTO_INCREMENT,
    payment_id  BIGINT          NOT NULL,
    amount      DECIMAL(10, 2)  NOT NULL,
    reason      VARCHAR(255)    NULL,
    refunded_by VARCHAR(255)    NULL,
    refunded_at DATETIME(6)     NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_refunds_payment_id UNIQUE (payment_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;
