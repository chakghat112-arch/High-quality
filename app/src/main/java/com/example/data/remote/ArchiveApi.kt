package com.example.data.remote

import com.squareup.moshi.FromJson
import com.squareup.moshi.Json
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.ToJson
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

data class FlexibleText(val text: String)

data class FlexibleStringList(val items: List<String>)

class ArchiveJsonAdapters {
    @FromJson
    fun fromJsonText(reader: JsonReader): FlexibleText {
        return when (reader.peek()) {
            JsonReader.Token.BEGIN_ARRAY -> {
                val parts = mutableListOf<String>()
                reader.beginArray()
                while (reader.hasNext()) {
                    when (reader.peek()) {
                        JsonReader.Token.STRING -> parts.add(reader.nextString())
                        JsonReader.Token.NUMBER -> parts.add(reader.nextString())
                        else -> reader.skipValue()
                    }
                }
                reader.endArray()
                FlexibleText(parts.joinToString(", "))
            }
            JsonReader.Token.STRING, JsonReader.Token.NUMBER -> FlexibleText(reader.nextString())
            JsonReader.Token.NULL -> {
                reader.nextNull<Unit>()
                FlexibleText("")
            }
            else -> {
                reader.skipValue()
                FlexibleText("")
            }
        }
    }

    @ToJson
    fun toJsonText(writer: JsonWriter, value: FlexibleText?) {
        writer.value(value?.text)
    }

    @FromJson
    fun fromJsonList(reader: JsonReader): FlexibleStringList {
        return when (reader.peek()) {
            JsonReader.Token.BEGIN_ARRAY -> {
                val list = mutableListOf<String>()
                reader.beginArray()
                while (reader.hasNext()) {
                    when (reader.peek()) {
                        JsonReader.Token.STRING -> list.add(reader.nextString())
                        JsonReader.Token.NUMBER -> list.add(reader.nextString())
                        else -> reader.skipValue()
                    }
                }
                reader.endArray()
                FlexibleStringList(list)
            }
            JsonReader.Token.STRING -> FlexibleStringList(listOf(reader.nextString()))
            JsonReader.Token.NULL -> {
                reader.nextNull<Unit>()
                FlexibleStringList(emptyList())
            }
            else -> {
                reader.skipValue()
                FlexibleStringList(emptyList())
            }
        }
    }

    @ToJson
    fun toJsonList(writer: JsonWriter, value: FlexibleStringList?) {
        writer.beginArray()
        value?.items?.forEach { writer.value(it) }
        writer.endArray()
    }
}

data class ArchiveSearchResponse(
    val response: ArchiveSearchBody? = null
)

data class ArchiveSearchBody(
    val numFound: Int = 0,
    val docs: List<ArchiveDocDto> = emptyList()
)

data class ArchiveDocDto(
    val identifier: String = "",
    val title: FlexibleText? = null,
    val creator: FlexibleText? = null,
    val description: FlexibleText? = null,
    val downloads: Long? = 0L,
    val publicdate: FlexibleText? = null,
    val format: FlexibleStringList? = null
)

data class ArchiveMetadataResponse(
    val metadata: ArchiveMetadataInfo? = null,
    val files: List<ArchiveFileDto> = emptyList()
)

data class ArchiveMetadataInfo(
    val identifier: String? = null,
    val title: FlexibleText? = null,
    val creator: FlexibleText? = null,
    val description: FlexibleText? = null,
    @Json(name = "licenseurl") val licenseUrl: FlexibleText? = null
)

data class ArchiveFileDto(
    val name: String = "",
    val source: String? = null,
    val format: String? = null,
    val title: String? = null,
    val size: String? = null,
    val length: String? = null,
    val bitrate: String? = null
)

interface ArchiveApi {
    @GET("advancedsearch.php")
    suspend fun searchAudio(
        @Query("q") query: String,
        @Query("fl[]") fields: List<String> = listOf(
            "identifier",
            "title",
            "creator",
            "description",
            "downloads",
            "publicdate",
            "format"
        ),
        @Query("sort[]") sort: String = "downloads desc",
        @Query("rows") rows: Int = 25,
        @Query("page") page: Int = 1,
        @Query("output") output: String = "json"
    ): ArchiveSearchResponse

    @GET("metadata/{identifier}")
    suspend fun getItemMetadata(
        @Path("identifier") identifier: String
    ): ArchiveMetadataResponse
}
