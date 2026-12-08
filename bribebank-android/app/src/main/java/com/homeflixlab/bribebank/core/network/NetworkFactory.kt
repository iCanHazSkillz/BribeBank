package com.homeflixlab.bribebank.core.network

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Call
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.time.Instant
import java.time.LocalDate

/**
 * Builds the JSON and Retrofit configuration shared by the app (via Hilt) and tests.
 *
 * Encoding rules matter for the BribeBank API: on update endpoints a *missing* field means
 * "keep the current value" while an explicit `null` means "clear it" (e.g. removing a task
 * deadline). Request DTOs therefore declare nullable fields **without** defaults so `null`
 * is always sent, and `explicitNulls` stays on. Response DTOs give every optional field a
 * default so missing keys decode fine.
 */
object NetworkFactory {

    fun createJson(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = true
        encodeDefaults = false
    }

    fun createRetrofit(client: OkHttpClient, json: Json): Retrofit = createRetrofit(client as Call.Factory, json)

    /** With a [callFactory] that can build the real client late (see NetworkModule). */
    fun createRetrofit(callFactory: Call.Factory, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl(BaseUrlInterceptor.placeholder)
        .callFactory(callFactory)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
}

/** Calendar dates as `YYYY-MM-DD` (family-timezone days from the API). */
object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("java.time.LocalDate", PrimitiveKind.STRING)
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
}

/** ISO-8601 timestamps as produced by Prisma/`Date.toJSON()`, e.g. `2026-12-02T03:14:42.110Z`. */
object InstantSerializer : KSerializer<Instant> {
    override val descriptor = PrimitiveSerialDescriptor("java.time.Instant", PrimitiveKind.STRING)
    override fun deserialize(decoder: Decoder): Instant = Instant.parse(decoder.decodeString())
    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeString(value.toString())
}
