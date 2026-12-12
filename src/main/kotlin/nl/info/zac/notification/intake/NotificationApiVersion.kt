/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.zac.notification.intake

import jakarta.ws.rs.NameBinding
import jakarta.ws.rs.container.ContainerRequestContext
import jakarta.ws.rs.container.ContainerResponseContext
import jakarta.ws.rs.container.ContainerResponseFilter
import jakarta.ws.rs.ext.Provider

/**
 * The version of the consumer OAS of the Notificaties API that ZAC implements. VNG published the OAS as `1.0.0-rc1`;
 * Open Notificaties uses `1.0.0` for it, and the header names the API version, not the version of the document.
 */
const val NOTIFICATIES_CONSUMER_API_VERSION = "1.0.0"
const val API_VERSION_HEADER = "API-version"

/**
 * Marks a resource whose responses carry the `API-version` header of the consumer OAS of the Notificaties API.
 */
@NameBinding
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class NotificatiesConsumerApi

@Provider
@NotificatiesConsumerApi
class NotificatiesConsumerApiVersionFilter : ContainerResponseFilter {
    override fun filter(requestContext: ContainerRequestContext, responseContext: ContainerResponseContext) {
        responseContext.headers.putSingle(API_VERSION_HEADER, NOTIFICATIES_CONSUMER_API_VERSION)
    }
}
