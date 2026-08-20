package com.apexinvest.app.api.util

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object YahooAuthManager {
    private const val TAG = "YahooAuthManager"
    private const val PREF_NAME = "yahoo_auth_prefs"
    private const val KEY_CRUMB = "cached_crumb"
    private const val KEY_TIMESTAMP = "last_crumb_time"
    private const val KEY_COOKIES = "cached_cookies"

    private var cachedCrumb: String? = null
    private var lastCrumbTime: Long = 0
    private var prefs: SharedPreferences? = null
    private val mutex = Mutex()
    private val gson = Gson()

    private val cookieJar = object : CookieJar {
        private val cookieStore = mutableMapOf<String, List<Cookie>>()

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            if (cookies.isNotEmpty()) {
                cookieStore[url.host] = cookies
                persistCookies()
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            return cookieStore[url.host] ?: emptyList()
        }

        fun restoreCookies(serialized: String) {
            try {
                val type = object : TypeToken<Map<String, List<String>>>() {}.type
                val data: Map<String, List<String>> = gson.fromJson(serialized, type)
                data.forEach { (host, cookieStrings) ->
                    val url = "https://$host".toHttpUrl()
                    cookieStore[host] = cookieStrings.mapNotNull { Cookie.parse(url, it) }
                }
                Log.d(TAG, "Restored cookies for ${cookieStore.keys.size} hosts")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to restore cookies", e)
            }
        }

        private fun persistCookies() {
            try {
                val data = cookieStore.mapValues { entry -> 
                    entry.value.map { it.toString() } 
                }
                prefs?.edit()?.putString(KEY_COOKIES, gson.toJson(data))?.apply()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to persist cookies", e)
            }
        }
    }

    private val authClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36")
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8")
                .build()
            chain.proceed(request)
        }
        .build()

    /**
     * Initialize the manager with context to enable disk persistence.
     * Should be called from Application.onCreate()
     */
    fun initialize(context: Context) {
        if (prefs != null) return
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        
        // Load from disk
        cachedCrumb = prefs?.getString(KEY_CRUMB, null)
        lastCrumbTime = prefs?.getLong(KEY_TIMESTAMP, 0) ?: 0
        
        val savedCookies = prefs?.getString(KEY_COOKIES, null)
        if (!savedCookies.isNullOrBlank()) {
            cookieJar.restoreCookies(savedCookies)
        }
        
        Log.i(TAG, "Initialized YahooAuthManager. Crumb present: ${cachedCrumb != null}")
    }

    suspend fun getCrumb(): String? = mutex.withLock {
        val now = System.currentTimeMillis()
        
        // Crumb is valid for a long time (approx 24h). We cache for 12 hours on disk.
        if (cachedCrumb != null && (now - lastCrumbTime < 12 * 3600_000)) {
            Log.d(TAG, "Using cached crumb: $cachedCrumb (Age: ${(now - lastCrumbTime)/60000} mins)")
            return cachedCrumb
        }

        return withContext(Dispatchers.IO) {
            try {
                val baseUrl = "https://finance.yahoo.com".toHttpUrl()
                
                // If we have no cookies, we MUST perform Step 1
                if (cookieJar.loadForRequest(baseUrl).isEmpty()) {
                    Log.d(TAG, "Step 1: Fetching new session cookies...")
                    val initRequest = Request.Builder()
                        .url("https://finance.yahoo.com/quote/AAPL")
                        .build()
                    
                    authClient.newCall(initRequest).execute().use { response ->
                        if (!response.isSuccessful) Log.e(TAG, "Failed to get cookies: ${response.code}")
                    }
                }

                Log.d(TAG, "Step 2: Fetching new crumb...")
                val crumbRequest = Request.Builder()
                    .url("https://query1.finance.yahoo.com/v1/test/getcrumb")
                    .build()

                authClient.newCall(crumbRequest).execute().use { response ->
                    if (response.isSuccessful) {
                        val crumb = response.body.string().trim()
                        if (crumb.isNotBlank() && !crumb.contains("<html>")) {
                            Log.d(TAG, "Successfully retrieved new crumb: $crumb")
                            
                            // Save to memory and disk
                            cachedCrumb = crumb
                            lastCrumbTime = now
                            prefs?.edit()?.apply {
                                putString(KEY_CRUMB, crumb)
                                putLong(KEY_TIMESTAMP, now)
                                apply()
                            }
                            return@withContext crumb
                        }
                    }
                    Log.e(TAG, "Failed to get crumb: ${response.code} ${response.message}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching Yahoo crumb", e)
            }
            null
        }
    }

    /**
     * Non-blocking getter for crumb.
     */
    fun getCrumbAsync(): String? = cachedCrumb

    fun getCookieJar(): CookieJar = cookieJar
    
    /**
     * Clear all cached auth data if a 401 error is detected
     */
    fun clearCache() {
        cachedCrumb = null
        lastCrumbTime = 0
        prefs?.edit()?.clear()?.apply()
        Log.w(TAG, "Auth cache cleared due to invalidation")
    }
}
