package com.example.taskmanagerapp

import android.content.Context
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.common.Scopes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

object DriveSyncManager {
    private const val DRIVE_FILE_NAME = "taskmanager_data.json"
    private val client = OkHttpClient()

    private suspend fun getAccessToken(context: Context): String? = withContext(Dispatchers.IO) {
        try {
            val acct = GoogleSignIn.getLastSignedInAccount(context)
            val accountName = acct?.account?.name ?: return@withContext null
            val scope = "oauth2:${Scopes.DRIVE_FILE}"
            return@withContext GoogleAuthUtil.getToken(context, accountName, scope)
        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext null
        }
    }

    private suspend fun findFileId(token: String): String? = withContext(Dispatchers.IO) {
        val url = "https://www.googleapis.com/drive/v3/files?q=name='${DRIVE_FILE_NAME}'+and+trashed=false&fields=files(id,name,modifiedTime)&spaces=drive"
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $token")
            .get()
            .build()

        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@withContext null
            val body = res.body?.string() ?: return@withContext null
            val json = JSONObject(body)
            val files: JSONArray = json.optJSONArray("files") ?: return@withContext null
            if (files.length() == 0) return@withContext null
            return@withContext files.getJSONObject(0).optString("id")
        }
    }

    suspend fun downloadJson(context: Context): String? {
        val token = getAccessToken(context) ?: return null
        val fileId = findFileId(token) ?: return null
        return withContext(Dispatchers.IO) {
            val url = "https://www.googleapis.com/drive/v3/files/$fileId?alt=media"
            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()

            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                return@withContext res.body?.string()
            }
        }
    }

    suspend fun uploadJson(context: Context, jsonContent: String): Boolean {
        val token = getAccessToken(context) ?: return false
        val fileId = findFileId(token)

        return withContext(Dispatchers.IO) {
            try {
                val mediaType = "application/json; charset=utf-8".toMediaType()
                if (fileId != null) {
                    // Update existing file (uploadType=media)
                    val url = "https://www.googleapis.com/upload/drive/v3/files/$fileId?uploadType=media"
                    val reqBody = jsonContent.toRequestBody(mediaType)
                    val req = Request.Builder()
                        .url(url)
                        .addHeader("Authorization", "Bearer $token")
                        .patch(reqBody)
                        .build()

                    client.newCall(req).execute().use { res ->
                        return@withContext res.isSuccessful
                    }
                } else {
                    // Create new file using multipart (metadata + media)
                    val url = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart"
                    val metadata = JSONObject().apply {
                        put("name", DRIVE_FILE_NAME)
                        put("mimeType", "application/json")
                    }.toString()

                    val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
                        .addFormDataPart("metadata", null, metadata.toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .addFormDataPart("file", DRIVE_FILE_NAME, jsonContent.toRequestBody(mediaType))
                        .build()

                    val req = Request.Builder()
                        .url(url)
                        .addHeader("Authorization", "Bearer $token")
                        .post(multipart)
                        .build()

                    client.newCall(req).execute().use { res ->
                        return@withContext res.isSuccessful
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                return@withContext false
            }
        }
    }
}
