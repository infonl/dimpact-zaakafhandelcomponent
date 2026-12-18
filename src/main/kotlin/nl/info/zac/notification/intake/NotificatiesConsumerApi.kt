/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import jakarta.ws.rs.NameBinding

/**
 * Marks a resource of the consumer OAS of the Notificaties API: it is called with the secret of Open Notificaties,
 * and its responses carry the `API-version` header of that OAS.
 */
@NameBinding
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class NotificatiesConsumerApi
