package com.shnyak.viewpie

data class DeviceProfile(
    val name: String,
    val host: String,
    val port: String = "8080",
    val token: String = ""
)
