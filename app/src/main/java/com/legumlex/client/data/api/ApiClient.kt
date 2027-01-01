package com.legumlex.client.data.api

import android.content.Context
import com.legumlex.client.BuildConfig
import com.legumlex.client.data.auth.TokenStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {
    @Volatile private var service: ApiService? = null
    @Volatile private var teamService: com.legumlex.client.data.team.TeamApi? = null
    @Volatile private var retrofit: Retrofit? = null

    /** The team's routes (REQ-177), on the same client. */
    fun team(context: Context): com.legumlex.client.data.team.TeamApi = teamService ?: synchronized(this) {
        get(context)
        teamService ?: retrofit!!.create(com.legumlex.client.data.team.TeamApi::class.java).also { teamService = it }
    }

    fun get(context: Context): ApiService = service ?: synchronized(this) {
        service ?: build(context.applicationContext).also { service = it }
    }

    private fun build(appContext: Context): ApiService {
        val moshi = Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()

        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY
                    else HttpLoggingInterceptor.Level.NONE
        }

        val http = OkHttpClient.Builder()
            // A call marked `X-Long-Call: 1` waits up to two minutes for its
            // answer: an identity document is read on the server while the
            // call is open, and that can take more than a minute.
            .addInterceptor { chain ->
                val req = chain.request()
                // A call marked `X-Read-Timeout: <seconds>` waits that long for its answer (the desk's AI calls are given a longer budget by the server).
                val readSeconds = req.header("X-Read-Timeout")?.toIntOrNull()
                if (readSeconds != null) {
                    chain.withReadTimeout(readSeconds, TimeUnit.SECONDS)
                        .proceed(req.newBuilder().removeHeader("X-Read-Timeout").build())
                } else if (req.header("X-Long-Call") == "1") {
                    chain.withReadTimeout(120, TimeUnit.SECONDS).withWriteTimeout(120, TimeUnit.SECONDS)
                        .proceed(req.newBuilder().removeHeader("X-Long-Call").build())
                } else chain.proceed(req)
            }
            // REQ-103: a 402 `board_wall` from any board route puts the Counsel wall up (the body is only peeked; the caller still reads it).
            .addInterceptor { chain ->
                val res = chain.proceed(chain.request())
                if (res.code == 402 && chain.request().url.encodedPath.contains("/board/")) {
                    val body = runCatching { res.peekBody(16_384).string() }.getOrDefault("")
                    if ("\"board_wall\"" in body) com.legumlex.client.feature.board.BoardHub.markWall()
                }
                res
            }
            // REQ-151: the last failed request (path and code only) goes with a problem report.
            .addInterceptor { chain ->
                val res = chain.proceed(chain.request())
                if (!res.isSuccessful) com.legumlex.client.feature.reports.Reports.failed(chain.request().url.encodedPath, res.code)
                res
            }
            .addInterceptor(AuthInterceptor(TokenStore(appContext), com.legumlex.client.data.team.AssociateStore(appContext)))
            .addInterceptor(logging)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(http)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .also { retrofit = it }
            .create(ApiService::class.java)
    }
}
