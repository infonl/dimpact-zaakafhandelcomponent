/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

-- A signalering e-mail that a change in another system caused, so that a second notification of the same change
-- sends no second e-mail. The key is a SHA-256 of the signaleringtype, the target and the URLs of the changed
-- resources. The rows are removed after 2 days, when no notification of the change can arrive any more.
CREATE TABLE ${schema}.signalering_mail_verzonden
(
    sleutel      CHAR(64)                 NOT NULL,
    verzonden_op TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT pk_signalering_mail_verzonden PRIMARY KEY (sleutel)
);

CREATE INDEX idx_signalering_mail_verzonden_verzonden_op ON ${schema}.signalering_mail_verzonden (verzonden_op);
