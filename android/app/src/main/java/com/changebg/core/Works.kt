package com.changebg.core

import android.content.Context
import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Work(
    val id: Long,
    val title: String,
    val cutPath: String,
    val srcPath: String?,
    val kindId: String,
    val kindLabel: String,
    val createdAt: Long,
    val bgColor: Int? = null,
    val typeLabel: String = "透明底",
) {
    val timeLabel: String
        get() {
            val fmt = SimpleDateFormat("MM月dd日 HH:mm", Locale.CHINA)
            return fmt.format(Date(createdAt))
        }
}

/**
 * 作品库：结果图与工程文件都留在 App 私有目录，索引写入 SharedPreferences。
 * 对应设计稿 S12「我的作品」，可再次进入编辑。
 */
object WorksRepo {

    private const val PREF = "cherry_works"
    private const val KEY = "index"

    fun load(context: Context): List<Work> {
        val raw = context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Work(
                    id = o.getLong("id"),
                    title = o.getString("title"),
                    cutPath = o.getString("cut"),
                    srcPath = o.optString("src").takeIf { it.isNotEmpty() },
                    kindId = o.optString("kindId", "u2netp"),
                    kindLabel = o.optString("kindLabel", "快速档"),
                    createdAt = o.getLong("at"),
                    bgColor = if (o.has("bg")) o.getInt("bg") else null,
                    typeLabel = o.optString("type", "透明底"),
                )
            }.filter { File(it.cutPath).exists() }
        } catch (t: Throwable) {
            emptyList()
        }
    }

    private fun persist(context: Context, list: List<Work>) {
        val arr = JSONArray()
        list.forEach { w ->
            arr.put(
                JSONObject().apply {
                    put("id", w.id)
                    put("title", w.title)
                    put("cut", w.cutPath)
                    put("src", w.srcPath ?: "")
                    put("kindId", w.kindId)
                    put("kindLabel", w.kindLabel)
                    put("at", w.createdAt)
                    put("type", w.typeLabel)
                    if (w.bgColor != null) put("bg", w.bgColor)
                }
            )
        }
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }

    fun add(
        context: Context,
        cut: Bitmap,
        srcPath: String?,
        kind: ModelKind,
        title: String,
        bgColor: Int? = null,
        typeLabel: String = "透明底",
    ): Work {
        val id = System.currentTimeMillis()
        val cutFile = File(context.filesDir, "works/${id}_cut.png")
        ImageUtils.savePng(cut, cutFile)
        val work = Work(
            id = id,
            title = title,
            cutPath = cutFile.absolutePath,
            srcPath = srcPath,
            kindId = kind.id,
            kindLabel = kind.title.substringBefore(" "),
            createdAt = id,
            bgColor = bgColor,
            typeLabel = typeLabel,
        )
        val list = (listOf(work) + load(context)).take(40)
        persist(context, list)
        return work
    }

    fun clear(context: Context) {
        persist(context, emptyList())
    }

    fun remove(context: Context, work: Work) {
        File(work.cutPath).delete()
        persist(context, load(context).filterNot { it.id == work.id })
    }
}
