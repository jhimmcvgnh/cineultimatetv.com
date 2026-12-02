package com.nuvio.tv.core.network

import com.nuvio.tv.BuildConfig

object CineBackendConfig {
    private const val DEFAULT_VERCEL_API_URL = "https://cine-ultimate-app.vercel.app"
    private const val DEFAULT_SUPABASE_URL = "https://ivtpdmkyywoojbqnyusj.supabase.co"
    private const val DEFAULT_SUPABASE_ANON_KEY =
        "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Iml2dHBkbWt5eXdvb2picW55dXNqIiwicm9sZSI6ImFub24iLCJpYXQiOjE3ODIwODUwNDgsImV4cCI6MjA5NzY2MTA0OH0.KZZ0MrtFp7bAzb2cBq0ysOXnQEUtvcGy0mof6hErAvg"

    val baseUrl: String
        get() = BuildConfig.CINE_BACKEND_URL
            .trim()
            .removeSuffix("/")
            .ifBlank { DEFAULT_VERCEL_API_URL }

    val checkoutUrl: String
        get() = baseUrl

    val supabaseUrl: String
        get() = BuildConfig.SUPABASE_URL
            .trim()
            .removeSuffix("/")
            .ifBlank { DEFAULT_SUPABASE_URL }

    val supabaseAnonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY
            .trim()
            .ifBlank { DEFAULT_SUPABASE_ANON_KEY }
}
