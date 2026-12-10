package com.apexinvest.app.api

import android.util.Log
import androidx.annotation.Keep
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@Keep
data class GeminiContent(
    @SerializedName("role") val role: String,
    @SerializedName("parts") val parts: List<GeminiPart>
)

@Keep
data class GeminiPart(
    @SerializedName("text") val text: String? = null,
    @SerializedName("functionCall") val functionCall: GeminiFunctionCall? = null,
    @SerializedName("functionResponse") val functionResponse: GeminiFunctionResponse? = null,
    @SerializedName("thought_signature") val thoughtSignature: String? = null,
    @SerializedName("thought") val thought: String? = null,
    @Transient var rawPartJson: JsonObject? = null
)

@Keep
data class GeminiFunctionCall(
    @SerializedName("name") val name: String,
    @SerializedName("args") val args: JsonObject? = null,
    @SerializedName("id") val id: String? = null
) {
    fun getArgString(key: String): String? {
        val elem = args?.get(key) ?: return null
        return if (elem.isJsonPrimitive) elem.asString else elem.toString()
    }
}

@Keep
data class GeminiFunctionResponse(
    @SerializedName("name") val name: String,
    @SerializedName("response") val response: JsonObject,
    @SerializedName("id") val id: String? = null
)

@Keep
data class GeminiTool(
    @SerializedName("functionDeclarations") val functionDeclarations: List<GeminiFunctionDeclaration>
)

@Keep
data class GeminiFunctionDeclaration(
    @SerializedName("name") val name: String,
    @SerializedName("description") val description: String,
    @SerializedName("parameters") val parameters: GeminiSchema? = null
)

@Keep
data class GeminiSchema(
    @SerializedName("type") val type: String = "OBJECT",
    @SerializedName("description") val description: String? = null,
    @SerializedName("properties") val properties: Map<String, GeminiSchemaProperty>? = null,
    @SerializedName("required") val required: List<String>? = null
)

@Keep
data class GeminiSchemaProperty(
    @SerializedName("type") val type: String,
    @SerializedName("description") val description: String? = null
)

@Keep
data class GeminiGenerateContentResponse(
    @SerializedName("candidates") val candidates: List<GeminiCandidate>? = null
) {
    val text: String?
        get() = candidates?.firstOrNull()?.content?.parts?.mapNotNull { it.text }?.joinToString("\n")?.ifBlank { null }

    val functionCalls: List<GeminiFunctionCall>?
        get() = candidates?.firstOrNull()?.content?.parts?.mapNotNull { it.functionCall }?.ifEmpty { null }
}

@Keep
data class GeminiCandidate(
    @SerializedName("content") val content: GeminiContent? = null,
    @SerializedName("finishReason") val finishReason: String? = null
)

class GeminiClient(
    private val apiKey: String,
    private val okHttpClient: OkHttpClient = OkHttpClient()
) {
    private val gson = Gson()
    private val mediaTypeJson = "application/json; charset=utf-8".toMediaType()

    suspend fun generateContent(
        model: String,
        contents: List<GeminiContent>,
        systemInstructionText: String? = null,
        tools: List<GeminiTool>? = null,
        temperature: Double = 0.2
    ): GeminiGenerateContentResponse = withContext(Dispatchers.IO) {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"

        val bodyMap = mutableMapOf<String, Any?>()

        if (!systemInstructionText.isNullOrBlank()) {
            bodyMap["systemInstruction"] = mapOf(
                "parts" to listOf(mapOf("text" to systemInstructionText))
            )
        }

        bodyMap["contents"] = contents.map { content ->
            mapOf(
                "role" to content.role,
                "parts" to content.parts.map { part ->
                    if (part.rawPartJson != null) {
                        part.rawPartJson
                    } else {
                        val partMap = mutableMapOf<String, Any?>()
                        if (part.text != null) {
                            partMap["text"] = part.text
                        }
                        if (part.functionCall != null) {
                            val fcMap = mutableMapOf<String, Any?>("name" to part.functionCall.name)
                            if (part.functionCall.args != null) {
                                fcMap["args"] = part.functionCall.args
                            }
                            if (part.functionCall.id != null) {
                                fcMap["id"] = part.functionCall.id
                            }
                            partMap["functionCall"] = fcMap
                        }
                        if (part.functionResponse != null) {
                            val frMap = mutableMapOf<String, Any?>(
                                "name" to part.functionResponse.name,
                                "response" to part.functionResponse.response
                            )
                            if (part.functionResponse.id != null) {
                                frMap["id"] = part.functionResponse.id
                            }
                            partMap["functionResponse"] = frMap
                        }
                        if (part.thoughtSignature != null) {
                            partMap["thought_signature"] = part.thoughtSignature
                        }
                        if (part.thought != null) {
                            partMap["thought"] = part.thought
                        }
                        partMap
                    }
                }
            )
        }

        if (!tools.isNullOrEmpty()) {
            bodyMap["tools"] = tools.map { tool ->
                mapOf(
                    "functionDeclarations" to tool.functionDeclarations.map { fd ->
                        val fdMap = mutableMapOf<String, Any?>(
                            "name" to fd.name,
                            "description" to fd.description
                        )
                        if (fd.parameters != null) {
                            val paramsMap = mutableMapOf<String, Any?>("type" to fd.parameters.type)
                            if (!fd.parameters.description.isNullOrBlank()) {
                                paramsMap["description"] = fd.parameters.description
                            }
                            if (fd.parameters.properties != null) {
                                paramsMap["properties"] = fd.parameters.properties.mapValues { (_, prop) ->
                                    val propMap = mutableMapOf<String, Any?>("type" to prop.type)
                                    if (!prop.description.isNullOrBlank()) {
                                        propMap["description"] = prop.description
                                    }
                                    propMap
                                }
                            }
                            if (!fd.parameters.required.isNullOrEmpty()) {
                                paramsMap["required"] = fd.parameters.required
                            }
                            fdMap["parameters"] = paramsMap
                        }
                        fdMap
                    }
                )
            }
        }

        bodyMap["generationConfig"] = mapOf("temperature" to temperature)

        val jsonBody = gson.toJson(bodyMap)

        val request = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(mediaTypeJson))
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            val responseText = response.body.string()
            if (!response.isSuccessful) {
                Log.e("GeminiClient", "API Error ($model - ${response.code}): $responseText")
                throw Exception("HTTP ${response.code}: $responseText")
            }

            try {
                val parsedResponse = gson.fromJson(responseText, GeminiGenerateContentResponse::class.java)

                // Attach raw part JsonObjects to preserve thought_signature and metadata across tool execution turns
                try {
                    val rootJson = gson.fromJson(responseText, JsonObject::class.java)
                    val candidatesArray = rootJson?.getAsJsonArray("candidates")
                    if (candidatesArray != null && candidatesArray.size() > 0) {
                        val candObj = candidatesArray.get(0).asJsonObject
                        val contentObj = candObj.getAsJsonObject("content")
                        if (contentObj != null) {
                            val partsArray = contentObj.getAsJsonArray("parts")
                            val modelParts = parsedResponse.candidates?.firstOrNull()?.content?.parts
                            if (partsArray != null && modelParts != null) {
                                for (i in 0 until minOf(partsArray.size(), modelParts.size)) {
                                    modelParts[i].rawPartJson = partsArray.get(i).asJsonObject
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w("GeminiClient", "Could not attach raw part JSON: ${e.message}")
                }

                parsedResponse
            } catch (e: Exception) {
                Log.e("GeminiClient", "Failed to parse Gemini response: ${e.message}", e)
                throw Exception("Failed to parse Gemini response: ${e.message}")
            }
        }
    }
}
