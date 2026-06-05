package com.bellease.medmapper.network

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object RetrofitClient {
    // The provided API is a local Flask app (MidnightAtlas-API).
    //
    // PHYSICAL DEVICE (recommended for testing): keep this as localhost and run
    //   adb reverse tcp:5000 tcp:5000
    // once per adb session. adb tunnels the phone's localhost:5000 to the PC's
    // Flask server, so it's immune to DHCP IP changes, Wi-Fi client isolation,
    // and the Windows firewall.
    //
    // PUBLIC PRODUCTION URL (Supabase)
    var baseUrl = "https://roapatwzyplftsuthbmm.supabase.co/functions/v1/"

    val instance: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}
