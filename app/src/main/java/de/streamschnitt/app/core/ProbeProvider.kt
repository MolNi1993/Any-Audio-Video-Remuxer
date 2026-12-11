package de.streamschnitt.app.core

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import org.json.JSONObject

/** Runs native FFprobe outside the UI process. A native fault cannot terminate the Activity. */
class ProbeProvider : ContentProvider() {
    private class ProbeError(val code: String, message: String) : Exception(message)

    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val answer = Bundle()
        try {
            val source = Uri.parse(requireNotNull(extras?.getString("uri")))
            val saf = FFmpegKitConfig.getSafParameterForRead(requireNotNull(context), source)
            val args = when (method) {
                "analyze" -> arrayOf("-v", "error", "-show_format", "-show_streams", "-show_chapters", "-show_data_hash", "sha256", "-of", "json", saf)
                "boundary" -> {
                    val stream = extras.getInt("stream")
                    val start = extras.getDouble("start")
                    arrayOf("-v", "error", "-select_streams", stream.toString(), "-read_intervals", "${TimeText.ff(start)}%+122",
                        "-show_packets", "-show_entries", "packet=pts_time,flags", "-of", "json", saf)
                }
                else -> throw ProbeError("unknown", "unknown probe operation $method")
            }
            val session = FFprobeKit.executeWithArguments(args)
            if (!ReturnCode.isSuccess(session.returnCode))
                throw ProbeError("unreadable", session.allLogsAsString.takeLast(600).trim())
            val output = session.output ?: "{}"
            if (method == "analyze") answer.putString("json", output)
            else {
                val wanted = extras.getDouble("wanted")
                val video = extras.getBoolean("video")
                val packets = JSONObject(output).optJSONArray("packets") ?: throw ProbeError("no_packets", "no packets in probe output")
                var found = false
                for (i in 0 until packets.length()) {
                    val packet = packets.getJSONObject(i)
                    val pts = packet.optString("pts_time").toDoubleOrNull() ?: continue
                    if (pts + 0.0000005 >= wanted && (!video || packet.optString("flags").contains("K"))) {
                        answer.putDouble("pts", pts)
                        found = true
                        break
                    }
                }
                if (!found) throw ProbeError("no_keyframe", "no keyframe/packet at or after ${TimeText.ff(wanted)} within 120 s")
            }
        } catch (e: ProbeError) {
            answer.putString("code", e.code)
            answer.putString("error", e.message ?: e.code)
        } catch (e: Throwable) {
            answer.putString("code", "failed")
            answer.putString("error", "${e.javaClass.simpleName}: ${e.message ?: ""}")
        }
        return answer
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
