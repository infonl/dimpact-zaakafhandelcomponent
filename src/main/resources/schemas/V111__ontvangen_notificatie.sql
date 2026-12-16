/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

-- A notification that ZAC received, stored before it is handled, so that a handler that fails is tried again and a
-- second delivery of the same notification is not handled again. See ADR 0031.
CREATE SEQUENCE ${schema}.sq_ontvangen_notificatie START WITH 1 INCREMENT BY 1;

CREATE TABLE ${schema}.ontvangen_notificatie
(
    id_ontvangen_notificatie BIGINT                   NOT NULL DEFAULT nextval('${schema}.sq_ontvangen_notificatie'),
    -- The identity of the delivery: source and id of a CloudEvent, or a fixed source and a hash of a classic
    -- notification.
    bron                     VARCHAR(1000)            NOT NULL,
    bericht_id               VARCHAR(1000)            NOT NULL,
    -- KLASSIEK or CLOUDEVENT. A classic notification and a CloudEvent of the same change are twins with the same
    -- wijzigingssleutel; the second of them is stored as TWEELING of the first and not handled.
    vorm                     VARCHAR(20)              NOT NULL,
    wijzigingssleutel        CHAR(64)                 NOT NULL,
    tweeling_van             BIGINT,
    kanaal                   VARCHAR(100)             NOT NULL,
    hoofd_object             VARCHAR(1000)            NOT NULL,
    resource                 VARCHAR(100)             NOT NULL,
    resource_url             VARCHAR(1000)            NOT NULL,
    actie                    VARCHAR(100)             NOT NULL,
    aanmaakdatum             TIMESTAMP WITH TIME ZONE NOT NULL,
    kenmerken                JSONB                    NOT NULL DEFAULT '{}'::JSONB,
    -- TE_VERWERKEN, VERWERKT, MISLUKT or TWEELING
    status                   VARCHAR(20)              NOT NULL,
    pogingen                 INTEGER                  NOT NULL DEFAULT 0,
    ontvangen_op             TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    volgende_poging_op       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    laatste_poging_op        TIMESTAMP WITH TIME ZONE,
    -- The lease of the ZAC instance that handles the notification; it expires when that instance stops.
    vergrendeld_tot          TIMESTAMP WITH TIME ZONE,
    -- The token of that lease. Every write of the worker checks it, so that an instance whose lease expired while a
    -- handler ran cannot overwrite the results of the instance that claimed the notification after it.
    vergrendeld_door         UUID,
    CONSTRAINT pk_ontvangen_notificatie PRIMARY KEY (id_ontvangen_notificatie),
    CONSTRAINT uq_ontvangen_notificatie_bron_bericht_id UNIQUE (bron, bericht_id),
    CONSTRAINT fk_ontvangen_notificatie_tweeling_van FOREIGN KEY (tweeling_van)
        REFERENCES ${schema}.ontvangen_notificatie (id_ontvangen_notificatie) ON DELETE SET NULL
);

CREATE INDEX idx_ontvangen_notificatie_status_volgende_poging_op
    ON ${schema}.ontvangen_notificatie (status, volgende_poging_op);
CREATE INDEX idx_ontvangen_notificatie_ontvangen_op ON ${schema}.ontvangen_notificatie (ontvangen_op);
CREATE INDEX idx_ontvangen_notificatie_wijzigingssleutel ON ${schema}.ontvangen_notificatie (wijzigingssleutel);
CREATE INDEX idx_ontvangen_notificatie_tweeling_van ON ${schema}.ontvangen_notificatie (tweeling_van);

-- A handler that applies to a received notification, with its own result, so that a retry runs only the handlers
-- that did not succeed yet.
CREATE TABLE ${schema}.ontvangen_notificatie_handler
(
    id_ontvangen_notificatie BIGINT                   NOT NULL,
    handler                  VARCHAR(100)             NOT NULL,
    -- TE_VERWERKEN, GESLAAGD or MISLUKT
    status                   VARCHAR(20)              NOT NULL,
    pogingen                 INTEGER                  NOT NULL DEFAULT 0,
    laatste_poging_op        TIMESTAMP WITH TIME ZONE,
    laatste_fout             VARCHAR(1000),
    CONSTRAINT pk_ontvangen_notificatie_handler PRIMARY KEY (id_ontvangen_notificatie, handler),
    CONSTRAINT fk_ontvangen_notificatie_handler_notificatie FOREIGN KEY (id_ontvangen_notificatie)
        REFERENCES ${schema}.ontvangen_notificatie (id_ontvangen_notificatie) ON DELETE CASCADE
);
