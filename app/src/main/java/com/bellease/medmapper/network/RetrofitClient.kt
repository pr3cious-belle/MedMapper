package com.bellease.medmapper.network

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object RetrofitClient {
    private const val BASE_URL = "https://roapatwzyplftsuthbmm.supabase.co/functions/v1/" // Placeholder if actual root is different, based on Supabase URL provided
    // Wait, the API routes provided are for a Flask app. 
    // Usually, local development is http://10.0.2.2:5000/
    // I'll use a configurable base URL or the one implied.
    
    var baseUrl = "http://10.214.63.198:5000/"

    val instance: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}
