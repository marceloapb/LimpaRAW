package br.com.bloise.limparaw

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

data class DriveFile(
    val id: String,
    val name: String,
    val size: Long,
    val modified: String,
    val canTrash: Boolean,
)

class DriveException(val code: Int) : IOException("Drive respondeu HTTP $code")

object DriveApi {
    private const val BASE = "https://www.googleapis.com/drive/v3/files"
    private val EXTENSIONS = listOf(".nef", ".raw")
    private val client = OkHttpClient()

    /**
     * O operador "name contains" da API só casa prefixo do nome, então não serve
     * para extensão. Percorremos todos os arquivos próprios e filtramos aqui.
     */
    suspend fun listRaw(token: String, onProgress: (Int, Int) -> Unit): List<DriveFile> =
        withContext(Dispatchers.IO) {
            val found = mutableListOf<DriveFile>()
            var scanned = 0
            var page: String? = null
            do {
                val url = BASE.toHttpUrl().newBuilder()
                    .addQueryParameter(
                        "q",
                        "trashed = false and 'me' in owners and " +
                            "mimeType != 'application/vnd.google-apps.folder'"
                    )
                    .addQueryParameter("pageSize", "1000")
                    .addQueryParameter(
                        "fields",
                        "nextPageToken,files(id,name,size,modifiedTime,capabilities/canTrash)"
                    )
                    .apply { page?.let { addQueryParameter("pageToken", it) } }
                    .build()

                val json = JSONObject(execute(Request.Builder().url(url), token))
                val files = json.getJSONArray("files")
                for (i in 0 until files.length()) {
                    val f = files.getJSONObject(i)
                    val name = f.getString("name")
                    if (EXTENSIONS.any { name.endsWith(it, ignoreCase = true) }) {
                        found += DriveFile(
                            id = f.getString("id"),
                            name = name,
                            size = f.optLong("size"),
                            modified = f.optString("modifiedTime").take(10),
                            canTrash = f.optJSONObject("capabilities")
                                ?.optBoolean("canTrash") ?: false,
                        )
                    }
                }
                scanned += files.length()
                onProgress(scanned, found.size)
                page = json.optString("nextPageToken").ifEmpty { null }
            } while (page != null)
            found.sortedBy { it.name.lowercase() }
        }

    /** Move para a lixeira (reversível). Não usa DELETE de propósito. */
    suspend fun trash(token: String, id: String) {
        withContext(Dispatchers.IO) {
            val body = """{"trashed":true}""".toRequestBody("application/json".toMediaType())
            val url = BASE.toHttpUrl().newBuilder().addPathSegment(id).build()
            execute(Request.Builder().url(url).patch(body), token)
        }
    }

    private fun execute(builder: Request.Builder, token: String): String {
        val request = builder.header("Authorization", "Bearer $token").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw DriveException(response.code)
            return response.body?.string().orEmpty()
        }
    }
}
