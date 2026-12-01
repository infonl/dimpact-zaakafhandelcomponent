/*
 * SPDX-FileCopyrightText: 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */
package nl.info.client.zgw.util

import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.checkUnnecessaryStub
import jakarta.json.bind.Jsonb
import jakarta.ws.rs.core.MediaType
import org.jboss.resteasy.client.jaxrs.internal.LocalResteasyProviderFactory
import org.jboss.resteasy.core.providerfactory.ResteasyProviderFactoryImpl
import java.net.URI

class SampleUriPayload {
    var url: URI? = null
}

class JsonbConfigurationTest : BehaviorSpec({
    val jsonbConfiguration = JsonbConfiguration()

    afterEach {
        checkUnnecessaryStub()
    }

    given("the JsonbConfiguration context resolver") {
        `when`("getContext is called for different types") {
            val jsonbForUri = jsonbConfiguration.getContext(SampleUriPayload::class.java)
            val jsonbForString = jsonbConfiguration.getContext(String::class.java)

            then("the same configured Jsonb instance is returned regardless of type") {
                (jsonbForUri === jsonbForString) shouldBe true
            }
        }

        `when`("a URI field is deserialized") {
            val jsonb = jsonbConfiguration.getContext(SampleUriPayload::class.java)
            val samplePayload = jsonb.fromJson("""{"url":"https://example.com/zaken/1"}""", SampleUriPayload::class.java)

            then("the UriJsonbDeserializer is used to parse it") {
                samplePayload.url shouldBe URI("https://example.com/zaken/1")
            }
        }
    }

    given("a ZGW client whose providers inherit the JSON-B configuration of the REST API of ZAC") {
        val restApiProviderFactory = ResteasyProviderFactoryImpl().apply {
            registerProvider(nl.info.zac.app.util.JsonbConfiguration::class.java)
        }
        val zgwClientProviderFactory = LocalResteasyProviderFactory(restApiProviderFactory).apply {
            registerProvider(JsonbConfiguration::class.java)
        }

        `when`("the client looks up the JSON-B configuration to read a response") {
            val contextResolvers = zgwClientProviderFactory.getContextResolvers(
                Jsonb::class.java,
                MediaType.APPLICATION_JSON_TYPE
            )

            then("the ZGW configuration comes first, so that ZGW responses are read with the ZGW configuration") {
                contextResolvers.first().shouldBeInstanceOf<JsonbConfiguration>()
            }
        }
    }
})
