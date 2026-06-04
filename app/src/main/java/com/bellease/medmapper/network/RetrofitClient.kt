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
    // Alternatives (no adb reverse):
    //   EMULATOR:        "http://10.0.2.2:5000/"
    //   PHONE over LAN:  "http://<PC-LAN-IP>:5000/"  (e.g. 192.168.1.13 — note DHCP may change it)
    var baseUrl = "http://localhost:5000/"

    val instance: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}
