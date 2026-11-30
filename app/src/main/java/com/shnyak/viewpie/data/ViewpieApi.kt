package com.shnyak.viewpie.data

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

interface ViewpieApi {
    @GET("api/status") suspend fun status(): StatusDto
    @GET("api/panels") suspend fun panels(): PanelsResponse
    @GET("api/panels/{id}") suspend fun panel(@Path("id") id: String): PanelDetailDto
    @POST("api/panels") suspend fun createPanel(@Body panel: PanelCreateMutation)
    @PUT("api/panels/{id}") suspend fun updatePanel(@Path("id") id: String, @Body panel: PanelMutation)
    @DELETE("api/panels/{id}") suspend fun deletePanel(@Path("id") id: String)
    @PUT("api/panels/order") suspend fun reorderPanels(@Body order: PanelOrderMutation)
    @GET("api/cameras") suspend fun cameras(): List<CameraDto>
    @POST("api/cameras") suspend fun createCamera(@Body camera: CameraMutation)
    @PUT("api/cameras/{name}") suspend fun updateCamera(@Path("name") name: String, @Body camera: CameraMutation)
    @DELETE("api/cameras/{name}") suspend fun deleteCamera(@Path("name") name: String)
    @GET("api/settings") suspend fun settings(): SettingsDto
    @PUT("api/settings") suspend fun updateSettings(@Body patch: Map<String, Any>)
    @POST("api/cameras/{name}/test") suspend fun testCamera(@Path("name") name: String): CameraTestDto
    @POST("api/restart") suspend fun restart(@Header("Authorization") authorization: String)
    @POST("api/pause") suspend fun pause()
    @POST("api/resume") suspend fun resume()
    @POST("api/grid") suspend fun grid()
    @POST("api/reload") suspend fun reload()
    @POST("api/panels/{id}/activate") suspend fun activatePanel(@Path("id") id: String)
    @POST("api/fullscreen") suspend fun fullscreen(@Body body: Map<String, Any>)
    @GET("api/update/check") suspend fun checkUpdate(): UpdateCheckDto
    @GET("api/update/status") suspend fun updateStatus(): UpdateStatusDto
    @POST("api/update/install") suspend fun installUpdate(@Header("Authorization") authorization: String)
}
