package com.safi.investorintelligence

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class SupabaseSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String
)

class SupabaseRepository(context: Context) {
    private val config = SupabaseConfig(context)
    private val prefs = context.getSharedPreferences("investor_intelligence_session", Context.MODE_PRIVATE)

    fun settings() = config.read()
    fun saveSettings(url: String, key: String) = config.save(url, key)
    fun clearSettings() = config.clear()

    fun session(): SupabaseSession? {
        val token = prefs.getString("access_token", null) ?: return null
        val userId = prefs.getString("user_id", null) ?: return null
        return SupabaseSession(
            token,
            prefs.getString("refresh_token", "").orEmpty(),
            userId,
            prefs.getString("email", "").orEmpty()
        )
    }

    fun signOut() {
        prefs.edit().clear().apply()
    }

    suspend fun signIn(email: String, password: String): SupabaseSession = withContext(Dispatchers.IO) {
        val settings = config.read()
        require(settings.isValid) { "Supabase URL aur Publishable key pehle configure karein." }
        val body = JSONObject().put("email", email.trim()).put("password", password)
        val result = request(
            "POST",
            "/auth/v1/token?grant_type=password",
            body,
            includeAuth = false
        )
        val user = result.optJSONObject("user") ?: error("Supabase ne user details return nahi ki.")
        val session = SupabaseSession(
            accessToken = result.getString("access_token"),
            refreshToken = result.optString("refresh_token"),
            userId = user.getString("id"),
            email = user.optString("email", email)
        )
        prefs.edit()
            .putString("access_token", session.accessToken)
            .putString("refresh_token", session.refreshToken)
            .putString("user_id", session.userId)
            .putString("email", session.email)
            .apply()
        session
    }

    suspend fun dashboardCounts(): JSONObject = withContext(Dispatchers.IO) {
        val leads = getArray("/rest/v1/leads?select=id")
        val projects = getArray("/rest/v1/projects?select=id")
        val followups = getArray("/rest/v1/followups?select=id&status=eq.pending")
        val qualified = getArray("/rest/v1/leads?select=id&score=gte.70")
        JSONObject()
            .put("leads", leads.length())
            .put("projects", projects.length())
            .put("followups", followups.length())
            .put("qualified", qualified.length())
    }

    suspend fun getLeads(): JSONArray = withContext(Dispatchers.IO) {
        getArray("/rest/v1/leads?select=*&order=created_at.desc")
    }

    suspend fun addLead(lead: JSONObject): JSONArray = withContext(Dispatchers.IO) {
        val payload = JSONObject(lead.toString())
        payload.put("user_id", requireSession().userId)
        requestArray("POST", "/rest/v1/leads", payload, prefer = "return=representation")
    }

    suspend fun getProjects(): JSONArray = withContext(Dispatchers.IO) {
        getArray("/rest/v1/projects?select=*&order=created_at.desc")
    }

    suspend fun addProject(project: JSONObject): JSONArray = withContext(Dispatchers.IO) {
        val payload = JSONObject(project.toString())
        payload.put("user_id", requireSession().userId)
        requestArray("POST", "/rest/v1/projects", payload, prefer = "return=representation")
    }

    suspend fun getFollowups(): JSONArray = withContext(Dispatchers.IO) {
        getArray("/rest/v1/followups?select=*&order=due_at.asc")
    }

    suspend fun addFollowup(item: JSONObject): JSONArray = withContext(Dispatchers.IO) {
        val payload = JSONObject(item.toString())
        payload.put("user_id", requireSession().userId)
        requestArray("POST", "/rest/v1/followups", payload, prefer = "return=representation")
    }

    suspend fun qualifyLead(lead: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        val result = request(
            "POST",
            "/functions/v1/qualify-investor",
            JSONObject().put("lead", lead),
            includeAuth = true
        )
        result.optJSONObject("assessment") ?: error(result.optString("error", "AI qualification failed."))
    }

    suspend fun discoverInvestors(query: String): JSONObject = withContext(Dispatchers.IO) {
        val result = request(
            "POST",
            "/functions/v1/discover-investors",
            JSONObject().put("query", query.trim()),
            includeAuth = true
        )
        val count = result.optJSONArray("prospects")?.length() ?: 0
        val history = JSONObject()
            .put("user_id", requireSession().userId)
            .put("query", query.trim())
            .put("results_count", count)
        request("POST", "/rest/v1/searches", history, includeAuth = true, prefer = "return=minimal")
        result
    }

    suspend fun saveDiscoveredLead(prospect: JSONObject): String = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("full_name", prospect.optString("name"))
            .put("organization", prospect.optString("organization"))
            .put("role", prospect.optString("role"))
            .put("country", prospect.optString("location"))
            .put("profile_url", prospect.optString("source_url"))
            .put("source", "Grounded public web research")
            .put("notes", prospect.optString("evidence") + "\n\nRelevance: " + prospect.optString("why_relevant"))
            .put("status", "new")
            .put("score", 0)
        val created = addLead(payload)
        val leadId = created.optJSONObject(0)?.optString("id").orEmpty()
        if (leadId.isBlank()) error("Lead was saved but its ID was not returned.")
        val source = JSONObject()
            .put("user_id", requireSession().userId)
            .put("lead_id", leadId)
            .put("source_name", "Google Search via Gemini")
            .put("source_url", prospect.optString("source_url"))
            .put("evidence", prospect.optString("evidence"))
        request("POST", "/rest/v1/lead_sources", source, includeAuth = true, prefer = "return=minimal")
        leadId
    }

    suspend fun saveLeadAssessment(leadId: String, assessment: JSONObject) = withContext(Dispatchers.IO) {
        val session = requireSession()
        val score = assessment.optInt("score", 0).coerceIn(0, 100)
        val leadUpdate = JSONObject()
            .put("score", score)
            .put("score_reason", assessment.optString("rationale"))
        leadUpdate.put("id", leadId).put("user_id", session.userId)
        request("POST", "/rest/v1/leads?on_conflict=id", leadUpdate, includeAuth = true, prefer = "resolution=merge-duplicates,return=minimal")
        val history = JSONObject()
            .put("user_id", session.userId)
            .put("lead_id", leadId)
            .put("score", score)
            .put("confidence", assessment.optString("confidence", "low"))
            .put("rationale", assessment.optString("rationale"))
            .put("missing_information", assessment.optJSONArray("missing_information") ?: JSONArray())
        request("POST", "/rest/v1/lead_scores", history, prefer = "return=minimal")
    }

    private fun getArray(path: String): JSONArray =
        requestArray("GET", path, null)

    private fun requestArray(method: String, path: String, body: JSONObject?, prefer: String? = null): JSONArray {
        val text = rawRequest(method, path, body, true, prefer)
        return if (text.isBlank()) JSONArray() else JSONArray(text)
    }

    private fun request(method: String, path: String, body: JSONObject?, includeAuth: Boolean = true, prefer: String? = null): JSONObject {
        val text = rawRequest(method, path, body, includeAuth, prefer)
        return if (text.isBlank()) JSONObject() else JSONObject(text)
    }

    private fun rawRequest(method: String, path: String, body: JSONObject?, includeAuth: Boolean, prefer: String? = null): String {
        val settings = config.read()
        require(settings.isValid) { "Supabase configuration missing hai." }
        val connection = (URL(settings.projectUrl + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20000
            readTimeout = 25000
            setRequestProperty("apikey", settings.publishableKey)
            setRequestProperty("Accept", "application/json")
            if (includeAuth) {
                val token = requireSession().accessToken
                setRequestProperty("Authorization", "Bearer $token")
            }
            if (prefer != null) setRequestProperty("Prefer", prefer)
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                body.toString().toByteArray(Charsets.UTF_8).let { bytes ->
                    connectionOutput(this, bytes)
                }
            }
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.use { input ->
                BufferedReader(InputStreamReader(input)).readText()
            }.orEmpty()
            if (code !in 200..299) {
                val message = try {
                    JSONObject(response).optString("message").ifBlank {
                        JSONObject(response).optString("msg")
                    }
                } catch (_: Exception) { response }
                throw IllegalStateException(message.ifBlank { "Supabase request failed ($code)." })
            }
            return response
        } finally {
            connection.disconnect()
        }
    }

    private fun connectionOutput(connection: HttpURLConnection, bytes: ByteArray) {
        connection.outputStream.use { it.write(bytes) }
    }

    private fun requireSession(): SupabaseSession =
        session() ?: throw IllegalStateException("Session expire ho gayi. Dobara login karein.")

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
