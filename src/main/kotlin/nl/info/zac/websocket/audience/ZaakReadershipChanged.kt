/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.websocket.audience

import java.util.UUID

/**
 * A synchronous CDI event, fired by every write that can change who may read the zaak, such as a change of its
 * behandelaar or its zaakspecifiek geautoriseerde medewerkers, so that the next screen event of the zaak is routed
 * with the new facts.
 */
data class ZaakReadershipChanged(val zaakUuid: UUID)
