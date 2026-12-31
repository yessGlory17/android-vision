package dev.kurucan.vision

import android.content.Context
import org.json.JSONObject
import org.json.JSONArray
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Only explicitly requested text is transmitted. No device context or microphone audio. */
object AssistantClient {
    data class Config(val endpoint: String, val token: String)
    private fun prefs(context: Context) = context.getSharedPreferences("cosmodex_assistant", Context.MODE_PRIVATE)
    private fun validEndpoint(endpoint: String): Boolean = runCatching {
        val u = URL(endpoint)
        u.protocol == "https" && u.host.isNotBlank() && u.userInfo == null && u.ref == null && u.query == null
    }.getOrDefault(false)
    private fun validToken(token: String) = token.length in 24..256 && token.all { it.isLetterOrDigit() || it in "-_." }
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

    data class Reply(val text: String, val success: Boolean)
    fun ask(config: Config, question: String): String = askResult(config, question).text

    fun askResult(config: Config, question: String, history: List<ConversationBuffer.Exchange> = emptyList()): Reply {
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
            val payload = JSONObject().put("question", question.take(1000))
            if (history.isNotEmpty()) {
                val context = JSONArray()
                history.takeLast(2).forEach {
                    context.put(JSONObject().put("question", it.question.take(1000)).put("answer", it.answer.take(1500)))
                }
                payload.put("history", context)
            }
            val data = payload.toString().toByteArray(Charsets.UTF_8)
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
                    val answer = JSONObject(text).optString("answer").trim()
                    if (answer.isBlank()) Reply("A IA não retornou texto.", false)
                    else Reply(if (answer.length > 2200) answer.take(2200) + "…" else answer, true)
                }
                401, 403 -> Reply("Acesso recusado. Confira o token do servidor.", false)
                429 -> Reply("Limite de consultas atingido. Tente mais tarde.", false)
                else -> Reply("Servidor indisponível (HTTP " + c.responseCode + ").", false)
            }
        } catch (_: Exception) {
            Reply("Não foi possível consultar a IA. Confira a conexão e o servidor.", false)
        } finally { connection?.disconnect() }
    }
}
