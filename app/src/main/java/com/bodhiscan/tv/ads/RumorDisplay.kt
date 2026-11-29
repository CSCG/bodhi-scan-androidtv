package com.bodhiscan.tv.ads

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private val rumorHTTP = OkHttpClient.Builder().callTimeout(2500, TimeUnit.MILLISECONDS)
    .followRedirects(false).followSslRedirects(false).build()

@Composable
fun RumorDisplay(config: RumorConfig?, session: String) {
    var ad by remember(config, session) { mutableStateOf<JSONObject?>(null) }
    var counted by remember(config, session) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(config, session) {
        if (config?.valid() != true || !Regex("[a-zA-Z0-9_-]{1,200}").matches(config.displayPlacement.orEmpty())) return@LaunchedEffect
        ad = withContext(Dispatchers.IO) {
            try {
                val context = JSONObject().put("placement_id", config.displayPlacement).put("session_id", session).put("device", "tv")
                val body = JSONObject().put("requests", org.json.JSONArray().put(context)).toString()
                val request = Request.Builder().url(config.serverUrl+"/v1/decisions").post(body.toRequestBody("application/json".toMediaType())).build()
                rumorHTTP.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) null else JSONObject(response.body?.string().orEmpty()).optJSONArray("decisions")?.optJSONObject(0)
                }
            } catch (_: Exception) { null }
        }
    }
    val current = ad ?: return
    val asset = current.optJSONObject("asset") ?: return
    if (!asset.optString("url").startsWith("https://") || !asset.optString("mime").startsWith("image/")) return
    Column {
        Text("Advertisement")
        AsyncImage(model=asset.optString("url"), contentDescription="Sponsor advertisement", modifier=Modifier.fillMaxWidth().heightIn(max=72.dp),
            onSuccess={
                if (!counted && config != null) {
                    counted=true
                    scope.launch(Dispatchers.IO) {
                        try {
                            val body=JSONObject().put("token",current.getString("token")).put("type","impression").toString()
                            val request=Request.Builder().url(config.serverUrl+"/v1/events").post(body.toRequestBody("application/json".toMediaType())).build()
                            rumorHTTP.newCall(request).execute().close()
                        } catch (_: Exception) { }
                    }
                }
            })
    }
}
