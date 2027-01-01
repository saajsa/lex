package com.legumlex.client.data.team

import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.Field
import retrofit2.http.FieldMap
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.PartMap
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * The team in the client app (REQ-177): customers_api v1 `team…` (the counsel), `associate…` (a junior or clerk) and hide-a-case.
 * Which token each call takes is decided by its path (data/api/AuthInterceptor). Get it with ApiClient.team(context).
 * Every answer is the envelope {status, data} read by [teamCall].
 */
interface TeamApi {
    // --- The counsel (contact token) ---
    @GET("team") suspend fun team(): Map<String, Any?>
    /** [action] new | off. */
    @FormUrlEncoded @POST("team/link") suspend fun link(@Field("do") action: String): Map<String, Any?>
    @FormUrlEncoded @POST("team/accept") suspend fun accept(@Field("member") member: Int, @Field("role") role: String): Map<String, Any?>
    /** Each 1 or 0; all three are needed. */
    @FormUrlEncoded @POST("team/permissions") suspend fun permissions(@Field("member") member: Int, @Field("access") access: Int, @Field("list") list: Int, @Field("orders") orders: Int): Map<String, Any?>
    /** [answer] accept | speak | later; [lastDay] as shown; [laterDay] for later only. */
    @FormUrlEncoded @POST("team/resignation/{answer}") suspend fun resignationAnswer(@Path("answer") answer: String, @Field("member") member: Int, @Field("last_day") lastDay: String, @Field("later_day") laterDay: String? = null): Map<String, Any?>
    /** [kind] photo | cv. The caller closes the body. */
    @GET("team/file/{kind}/{person}") suspend fun teamFile(@Path("kind") kind: String, @Path("person") person: Int): ResponseBody
    /** [on] 1 | 0; answers {hidden_from_team}. */
    @FormUrlEncoded @POST("board/cases/{id}/hide") suspend fun hideCase(@Path("id") id: Int, @Field("on") on: Int): Map<String, Any?>

    // --- Signing in (no token) ---
    @Headers("X-Skip-Auth: 1") @GET("associate/config") suspend fun config(): Map<String, Any?>
    @Headers("X-Skip-Auth: 1") @FormUrlEncoded @POST("associate/sign_in/mobile") suspend fun signInMobile(@Field("mobile") mobile: String, @Field("state") state: String?): Map<String, Any?>
    @Headers("X-Skip-Auth: 1") @FormUrlEncoded @POST("associate/sign_in/email") suspend fun signInEmail(@Field("email") email: String, @Field("state") state: String?): Map<String, Any?>
    @Headers("X-Skip-Auth: 1") @FormUrlEncoded @POST("associate/sign_in/sms") suspend fun signInSms(@Field("state") state: String?): Map<String, Any?>
    @Headers("X-Skip-Auth: 1") @FormUrlEncoded @POST("associate/sign_in/verify") suspend fun signInVerify(@Field("state") state: String?, @Field("code") code: String): Map<String, Any?>
    @Headers("X-Skip-Auth: 1") @FormUrlEncoded @POST("associate/sign_in/google") suspend fun signInGoogle(@Field("id_token") idToken: String): Map<String, Any?>
    @POST("associate/sign_out") suspend fun signOut(): Map<String, Any?>

    // --- Workspaces and profile ---
    @GET("associate/me") suspend fun me(): Map<String, Any?>
    @GET("associate/profile") suspend fun profile(): Map<String, Any?>
    @Multipart @POST("associate/profile/photo") suspend fun profilePhoto(@Part file: MultipartBody.Part): Map<String, Any?>
    @FormUrlEncoded @POST("associate/profile/photo") suspend fun profilePhotoAway(@Field("do") action: String = "away"): Map<String, Any?>
    @Multipart @POST("associate/profile/cv") suspend fun profileCv(@Part file: MultipartBody.Part): Map<String, Any?>
    @FormUrlEncoded @POST("associate/profile/cv") suspend fun profileCvAway(@Field("do") action: String = "away"): Map<String, Any?>
    @FormUrlEncoded @POST("associate/profile/about") suspend fun profileAbout(@FieldMap fields: Map<String, String>): Map<String, Any?>
    @FormUrlEncoded @POST("associate/profile/mobile") suspend fun profileMobile(@Field("mobile") mobile: String, @Field("state") state: String?): Map<String, Any?>
    /** [step] verify | sms. */
    @FormUrlEncoded @POST("associate/mobile/{step}") suspend fun mobileStep(@Path("step") step: String, @Field("state") state: String?, @Field("code") code: String?): Map<String, Any?>
    @GET("associate/reading") suspend fun reading(): Map<String, Any?>
    @GET("associate/file/{kind}/{person}") suspend fun myFile(@Path("kind") kind: String, @Path("person") person: Int): ResponseBody
    @GET("associate/file/counsel/{client}") suspend fun counselPhoto(@Path("client") clientId: Int, @Query("link") link: String? = null): ResponseBody
    @FormUrlEncoded @POST("associate/withdraw") suspend fun withdraw(@Field("member") member: Int): Map<String, Any?>

    // --- Resigning ---
    @GET("associate/leave/{member}") suspend fun leave(@Path("member") member: Int, @Query("day") day: String? = null): Map<String, Any?>
    /** [step] give (day, note) | take_back | agree | keep (last_day, later_day as shown). */
    @FormUrlEncoded @POST("associate/leave/{member}/{step}") suspend fun leaveStep(@Path("member") member: Int, @Path("step") step: String, @FieldMap fields: Map<String, String>): Map<String, Any?>
    @POST("associate/leave/{member}/take_back") suspend fun takeBack(@Path("member") member: Int): Map<String, Any?>

    // --- Applying from a join link ---
    @FormUrlEncoded @POST("associate/join/{key}") suspend fun join(@Path("key") key: String, @Field("state") state: String?): Map<String, Any?>
    @FormUrlEncoded @POST("associate/join/{key}/{step}") suspend fun joinStep(@Path("key") key: String, @Path("step") step: String, @FieldMap fields: Map<String, String>): Map<String, Any?>
    @Multipart @POST("associate/join/{key}/{step}") suspend fun joinUpload(@Path("key") key: String, @Path("step") step: String, @PartMap fields: Map<String, @JvmSuppressWildcards RequestBody>, @Part file: MultipartBody.Part): Map<String, Any?>

    // --- Push, and deleting the account ---
    @GET("associate/push_token") suspend fun pushToken(): Map<String, Any?>
    @GET("associate/deletion") suspend fun deletion(): Map<String, Any?>
    @FormUrlEncoded @POST("associate/deletion") suspend fun askDeletion(@Field("reason") reason: String): Map<String, Any?>
    @POST("associate/deletion/cancel") suspend fun cancelDeletion(): Map<String, Any?>
}
