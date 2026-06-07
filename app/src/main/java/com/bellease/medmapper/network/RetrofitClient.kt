package com.bellease.medmapper.network

import android.os.Build
import android.util.Log
import com.google.gson.GsonBuilder
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object RetrofitClient {
    /**
     * Robust detection of Android Emulators.
     * 10.0.2.2 is the special IP that allows an emulator to connect to the host PC's localhost.
     */
    private val isEmulator = Build.FINGERPRINT.startsWith("generic")
            || Build.FINGERPRINT.startsWith("unknown")
            || Build.MODEL.contains("google_sdk")
            || Build.MODEL.contains("Emulator")
            || Build.MODEL.contains("Android SDK built for x86")
            || Build.MANUFACTURER.contains("Genymotion")
            || (Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic"))
            || "google_sdk" == Build.PRODUCT
            || Build.PRODUCT.contains("sdk_google")
            || Build.PRODUCT.contains("vbox86p")
            || Build.HARDWARE.contains("goldfish")
            || Build.HARDWARE.contains("ranchu")

    // Backend API address
    // Use 10.0.2.2 for emulator, or your PC's local IP for physical devices.
    val baseUrl = (if (isEmulator) "http://10.0.2.2:5000/" else "http://192.168.100.46:5000/").also {
        Log.d("MedMapper", "RetrofitClient: isEmulator=$isEmulator, baseUrl=$it")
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
