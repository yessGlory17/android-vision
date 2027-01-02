package dev.kurucan.vision

import android.content.Context
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Only explicitly requested text is transmitted. No device context or microphone audio. */
object AssistantClient {
    data class Config(val endpoint: String, val token: String)
    data class Answer(val text: String, val success: Boolean, val expression:String="neutral")
    private fun prefs(context: Context) = context.getSharedPreferences("cosmodex_assistant", Context.MODE_PRIVATE)
    private fun validEndpoint(endpoint: String): Boolean = runCatching {
        val u = URL(endpoint)
        u.protocol == "https" && u.host.isNotBlank() && u.path.endsWith("/ask") &&
            u.userInfo == null && u.ref == null && u.query == null
    }.getOrDefault(false)
    private fun validToken(token: String) = token.length in 32..256 && token.all { it.isLetterOrDigit() || it in "-_." }
    fun config(context: Context): Config? {
        val p = prefs(context)
        val endpoint = p.getString("endpoint", "") ?: ""
        val token = p.getString("token", "") ?: ""
        return if (validEndpoint(endpoint) && validToken(token)) Config(endpoint, token) else null
    }
    fun save(context: Context, endpoint: String, token: String): Boolean {
        val url = endpoint.trim()
        val key = token.trim()
        if (!validEndpoint(url) || !validToken(key)) return false
        prefs(context).edit().putString("endpoint", url).putString("token", key).apply()
        return true
    }
    fun clear(context: Context) { prefs(context).edit().clear().apply() }

    /** Speech is requested through the same server; provider credentials never reach Android. */
    fun synthesize(config: Config, raw: String): ByteArray? {
        var connection: HttpsURLConnection? = null
        return try {
            require(validEndpoint(config.endpoint) && validToken(config.token))
            val text = raw.trim().take(2200)
            require(text.isNotEmpty())
            val speakUrl = URL(URL(config.endpoint), "speak")
            val c = speakUrl.openConnection() as HttpsURLConnection
            connection = c
            c.instanceFollowRedirects = false
            c.connectTimeout = 10000
            c.readTimeout = 55000
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Authorization", "Bearer " + config.token)
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            val data = JSONObject().put("text", text).toString().toByteArray(Charsets.UTF_8)
            c.setFixedLengthStreamingMode(data.size)
            c.outputStream.use { it.write(data) }
            if (c.responseCode != 200 || !c.contentType.orEmpty().startsWith("audio/mpeg")) return null
            val bytes = c.inputStream.use { it.readNBytes(8 * 1024 * 1024 + 1) }
            bytes.takeIf { it.isNotEmpty() && it.size <= 8 * 1024 * 1024 }
        } catch (_: Exception) { null }
        finally { connection?.disconnect() }
    }

    fun ask(config: Config, question: String, history:org.json.JSONArray=org.json.JSONArray(), spatial:JSONObject?=null): Answer {
        var connection: HttpsURLConnection? = null
        return try {
            require(validEndpoint(config.endpoint) && validToken(config.token))
            val c = URL(config.endpoint).openConnection() as HttpsURLConnection
            connection = c
            c.instanceFollowRedirects = false
            c.connectTimeout = 10000
            c.readTimeout = 45000
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Authorization", "Bearer " + config.token)
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            val data = JSONObject().put("question", question.take(1000)).put("expressive",true).put("history",history).apply{if(spatial!=null)put("spatial",spatial)}.toString().toByteArray(Charsets.UTF_8)
            c.setFixedLengthStreamingMode(data.size)
            c.outputStream.use { it.write(data) }
            when (c.responseCode) {
                200 -> {
                    val text = c.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                        val out = CharArray(16384)
                        var total = 0
                        while (total < out.size) {
                            val n = reader.read(out, total, out.size - total)
                            if (n < 0) break
                            total += n
                        }
                        require(total < out.size)
                        String(out, 0, total)
                    }
                    val parsed=JSONObject(text)
                    val answer = parsed.optString("answer").trim()
                    val expression=parsed.optString("expression","neutral").takeIf{it in setOf("neutral","happy","curious","shy","concerned","greeting")} ?: "neutral"
                    if (answer.isBlank()) Answer("A IA não retornou texto.", false)
                    else Answer(if (answer.length > 2200) answer.take(2200) + "…" else answer, true, expression)
                }
                401, 403 -> Answer("Acesso recusado. Confira o token do servidor.", false)
                429 -> Answer("Limite de consultas atingido. Tente mais tarde.", false)
                else -> Answer("Servidor indisponível (HTTP " + c.responseCode + ").", false)
            }
        } catch (_: Exception) {
            Answer("Não foi possível consultar a IA. Confira a conexão e o servidor.", false)
        } finally { connection?.disconnect() }
    }
}
