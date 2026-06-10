package com.bellease.medmapper.network

import android.util.Log
import com.google.gson.GsonBuilder
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object RetrofitClient {
    // Backend API address
    // Pointing to your live Vercel production server
    // IMPORTANT: Ensure this matches your Vercel project's actual deployment URL
    val baseUrl = "https://midnightatlas-api.vercel.app/".also {
        Log.d("MedMapper", "RetrofitClient: Using Production URL=$it")
    }

    private val loggingInterceptor = Interceptor { chain ->
        val request = chain.request()
        Log.d("MedMapper-HTTP", ">> ${request.method} ${request.url}")
        val t1 = System.nanoTime()
        val response = chain.proceed(request)
        val durationMs = (System.nanoTime() - t1) / 1_000_000
        val body = response.peekBody(1024 * 1024) // peek up to 1 MB
        Log.d("MedMapper-HTTP", "<< ${response.code} ${response.message} (${durationMs}ms)")
        Log.d("MedMapper-HTTP", "<< Body: ${body.string()}")
        response
    }

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor)
        .build()

    private val gson = GsonBuilder()
        .registerTypeAdapter(NearbyResponse::class.java, NearbyResponseDeserializer())
        .create()

    val instance: ApiService by lazy {
        Log.d("MedMapper", "Building Retrofit instance with baseUrl=$baseUrl")
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(ApiService::class.java)
    }
}
