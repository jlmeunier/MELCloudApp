package com.example.data.remote

import com.example.data.model.AtaDeviceDto
import com.example.data.model.BuildingDto
import com.example.data.model.ClientLoginRequest
import com.example.data.model.ClientLoginResponse
import com.example.data.model.SetAtaRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query

interface MelCloudApi {
  @POST("Login/ClientLogin")
  suspend fun login(@Body request: ClientLoginRequest): Response<ClientLoginResponse>

  @GET("User/ListDevices")
  suspend fun listDevices(
    @Header("X-MitsContextKey") contextKey: String
  ): Response<List<BuildingDto>>

  @GET("Device/Get")
  suspend fun getDevice(
    @Header("X-MitsContextKey") contextKey: String,
    @Query("id") deviceId: Long,
    @Query("buildingID") buildingId: Long,
  ): Response<AtaDeviceDto>

  @POST("Device/SetAta")
  suspend fun setAta(
    @Header("X-MitsContextKey") contextKey: String,
    @Body request: SetAtaRequest,
  ): Response<AtaDeviceDto>
}
