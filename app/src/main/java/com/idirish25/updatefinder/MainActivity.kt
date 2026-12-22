package com.idirish25.updatefinder

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var queryInput: EditText
    private lateinit var searchButton: Button
    private lateinit var statusText: TextView
    private lateinit var progress: ProgressBar
    private lateinit var results: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(16))
            setBackgroundColor(0xFFF7F8FC.toInt())
        }

        val title = TextView(this).apply {
            text = "Update Finder"
            textSize = 28f
            setTextColor(0xFF172033.toInt())
            setTypeface(null, Typeface.BOLD)
        }
        root.addView(title)

        val subtitle = TextView(this).apply {
            text = "Find the latest GitHub releases for any app or project."
            textSize = 14f
            setTextColor(0xFF5D6678.toInt())
            setPadding(0, dp(6), 0, dp(18))
        }
        root.addView(subtitle)

        queryInput = EditText(this).apply {
            hint = "Search app name (e.g. Firefox)"
            setSingleLine(true)
            textSize = 16f
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(0xFFFFFFFF.toInt())
        }
        root.addView(queryInput, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(52)
        ))

        searchButton = Button(this).apply {
            text = "Search GitHub"
            isAllCaps = false
            setOnClickListener { search() }
        }
        root.addView(searchButton, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(52)
        ).apply { topMargin = dp(10) })

        progress = ProgressBar(this).apply { visibility = View.GONE }
        root.addView(progress, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)
        ).apply { gravity = Gravity.CENTER_HORIZONTAL })

        statusText = TextView(this).apply {
            text = "Enter an app name to search public GitHub repositories."
            textSize = 14f
            setTextColor(0xFF5D6678.toInt())
            setPadding(0, dp(12), 0, dp(8))
        }
        root.addView(statusText)

        val scroll = ScrollView(this)
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(results)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val note = TextView(this).apply {
            text = "GitHub only: results depend on public repositories and published releases. This does not check Google Play or other app stores."
            textSize = 11f
            setTextColor(0xFF747D8D.toInt())
            setPadding(0, dp(10), 0, 0)
        }
        root.addView(note)
        setContentView(root)
    }

    private fun search() {
        val query = queryInput.text.toString().trim()
        if (query.isEmpty()) {
            queryInput.error = "Enter an app name"
            return
        }

        searchButton.isEnabled = false
        progress.visibility = View.VISIBLE
        statusText.text = "Searching GitHub and checking recent releases…"
        results.removeAllViews()

        executor.execute {
            try {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val searchJson = getJson(
                    "https://api.github.com/search/repositories?q=$encoded&sort=stars&order=desc&per_page=10"
                )
                val repos = searchJson.optJSONArray("items") ?: JSONArray()
                val found = ArrayList<ReleaseResult>()

                for (i in 0 until repos.length()) {
                    val repo = repos.optJSONObject(i) ?: continue
                    val fullName = repo.optString("full_name")
                    if (fullName.isBlank()) continue
                    val release = try {
                        val releases = getJsonArray(
                            "https://api.github.com/repos/$fullName/releases?per_page=5"
                        )
                        if (releases.length() > 0) {
                            val selected = releases.optJSONObject(0) ?: JSONObject()
                            ReleaseResult(
                                name = fullName,
                                description = repo.optString("description"),
                                stars = repo.optInt("stargazers_count"),
                                version = selected.optString("tag_name", "Release"),
                                date = selected.optString("published_at"),
                                releaseUrl = selected.optString("html_url"),
                                assets = selected.optJSONArray("assets") ?: JSONArray(),
                                hasRelease = true
                            )
                        } else {
                            val tags = getJsonArray(
                                "https://api.github.com/repos/$fullName/tags?per_page=1"
                            )
                            val tag = if (tags.length() > 0) tags.optJSONObject(0)?.optString("name") else null
                            ReleaseResult(
                                name = fullName,
                                description = repo.optString("description"),
                                stars = repo.optInt("stargazers_count"),
                                version = tag ?: "No release or tag",
                                date = "",
                                releaseUrl = repo.optString("html_url"),
                                assets = JSONArray(),
                                hasRelease = false
                            )
                        }
                    } catch (_: Exception) {
                        ReleaseResult(
                            name = fullName,
                            description = repo.optString("description"),
                            stars = repo.optInt("stargazers_count"),
                            version = "Could not load release",
                            date = "",
                            releaseUrl = repo.optString("html_url"),
                            assets = JSONArray(),
                            hasRelease = false
                        )
                    }
                    found.add(release)
                }

                runOnUiThread {
                    progress.visibility = View.GONE
                    searchButton.isEnabled = true
                    if (found.isEmpty()) {
                        statusText.text = "No matching public repositories found."
                    } else {
                        statusText.text = "Found ${found.size} repositories. Check the project name before downloading."
                        found.forEach { addResultCard(it) }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    progress.visibility = View.GONE
                    searchButton.isEnabled = true
                    statusText.text = "Search failed: ${e.message ?: "network error"}. Try again later."
                }
            }
        }
    }

    private fun addResultCard(item: ReleaseResult) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(0xFFFFFFFF.toInt())
        }
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) }

        val name = TextView(this).apply {
            text = item.name
            textSize = 17f
            setTextColor(0xFF172033.toInt())
            setTypeface(null, Typeface.BOLD)
        }
        card.addView(name)

        val version = TextView(this).apply {
            text = "Latest: ${item.version}"
            textSize = 15f
            setTextColor(0xFF2457B2.toInt())
            setPadding(0, dp(6), 0, dp(3))
        }
        card.addView(version)

        val details = TextView(this).apply {
            val date = item.date.takeIf { it.isNotBlank() }?.let { formatDate(it) } ?: "Date unavailable"
            text = "★ ${item.stars}   •   $date"
            textSize = 12f
            setTextColor(0xFF697386.toInt())
        }
        card.addView(details)

        if (item.description.isNotBlank() && item.description != "null") {
            card.addView(TextView(this).apply {
                text = item.description
                textSize = 13f
                setTextColor(0xFF3F4858.toInt())
                setPadding(0, dp(7), 0, dp(5))
            })
        }

        if (item.hasRelease && item.assets.length() > 0) {
            for (i in 0 until item.assets.length()) {
                val asset = item.assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name")
                val downloadUrl = asset.optString("browser_download_url")
                if (downloadUrl.endsWith(".apk", true)) {
                    val button = Button(this).apply {
                        text = "Open APK: $assetName"
                        isAllCaps = false
                        setOnClickListener { openUrl(downloadUrl) }
                    }
                    card.addView(button)
                }
            }
        }

        val open = Button(this).apply {
            text = if (item.hasRelease) "View GitHub release" else "Open GitHub repository"
            isAllCaps = false
            setOnClickListener { openUrl(item.releaseUrl) }
        }
        card.addView(open)
        results.addView(card, params)
    }

    private fun getJson(url: String): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15000
            connection.readTimeout = 15000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", "Update-Finder-Android")
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream.bufferedReader().use { it.readText() }
            if (code !in 200..299) throw Exception("GitHub API returned HTTP $code")
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun getJsonArray(url: String): JSONArray {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15000
            connection.readTimeout = 15000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", "Update-Finder-Android")
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream.bufferedReader().use { it.readText() }
            if (code !in 200..299) throw Exception("GitHub API returned HTTP $code")
            return JSONArray(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun openUrl(url: String) {
        if (url.isBlank()) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(this, "Cannot open this link", Toast.LENGTH_SHORT).show()
        }
    }

    private fun formatDate(raw: String): String = try {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        val date = parser.parse(raw)
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(date!!)
    } catch (_: Exception) { raw.take(10) }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    data class ReleaseResult(
        val name: String,
        val description: String,
        val stars: Int,
        val version: String,
        val date: String,
        val releaseUrl: String,
        val assets: JSONArray,
        val hasRelease: Boolean
    )
}
