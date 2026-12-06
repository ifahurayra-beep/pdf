package com.example.pdf

import com.example.model.AnnotationItem
import com.example.model.BlankPageStyle
import com.example.model.BookmarkItem
import com.example.model.NormPoint
import com.example.model.PageSource
import com.example.model.PageSpec
import com.example.model.ShapeKind
import org.json.JSONArray
import org.json.JSONObject

object PdfJsonCodec {

    fun encodePages(pages: List<PageSpec>): String {
        val arr = JSONArray()
        for (page in pages) {
            val obj = JSONObject()
            obj.put("pageId", page.pageId)
            obj.put("rotation", page.rotationDegrees)
            when (val src = page.source) {
                is PageSource.OriginalPage -> {
                    obj.put("type", "original")
                    obj.put("path", src.sourcePdfPath)
                    obj.put("index", src.sourcePageIndex)
                }
                is PageSource.BlankPage -> {
                    obj.put("type", "blank")
                    obj.put("style", src.style.name)
                    obj.put("w", src.widthPt)
                    obj.put("h", src.heightPt)
                }
                is PageSource.ImagePage -> {
                    obj.put("type", "image")
                    obj.put("path", src.imagePath)
                    obj.put("w", src.widthPt)
                    obj.put("h", src.heightPt)
                }
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodePages(json: String): List<PageSpec> {
        if (json.isBlank()) return emptyList()
        val result = mutableListOf<PageSpec>()
        val arr = JSONArray(json)
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val pageId = obj.getString("pageId")
            val rotation = obj.optInt("rotation", 0)
            val source = when (obj.getString("type")) {
                "original" -> PageSource.OriginalPage(
                    sourcePdfPath = obj.getString("path"),
                    sourcePageIndex = obj.getInt("index"),
                )
                "blank" -> PageSource.BlankPage(
                    style = BlankPageStyle.valueOf(obj.optString("style", BlankPageStyle.PLAIN.name)),
                    widthPt = obj.optInt("w", 595),
                    heightPt = obj.optInt("h", 842),
                )
                "image" -> PageSource.ImagePage(
                    imagePath = obj.getString("path"),
                    widthPt = obj.optInt("w", 595),
                    heightPt = obj.optInt("h", 842),
                )
                else -> continue
            }
            result.add(PageSpec(pageId = pageId, source = source, rotationDegrees = rotation))
        }
        return result
    }

    fun encodeAnnotations(map: Map<String, List<AnnotationItem>>): String {
        val root = JSONObject()
        for ((pageId, list) in map) {
            if (list.isEmpty()) continue
            val arr = JSONArray()
            for (item in list) {
                arr.put(encodeAnnotationItem(item))
            }
            root.put(pageId, arr)
        }
        return root.toString()
    }

    fun decodeAnnotations(json: String): Map<String, List<AnnotationItem>> {
        if (json.isBlank()) return emptyMap()
        val root = JSONObject(json)
        val result = mutableMapOf<String, List<AnnotationItem>>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val pageId = keys.next()
            val arr = root.getJSONArray(pageId)
            val items = mutableListOf<AnnotationItem>()
            for (i in 0 until arr.length()) {
                decodeAnnotationItem(arr.getJSONObject(i))?.let { items.add(it) }
            }
            if (items.isNotEmpty()) {
                result[pageId] = items
            }
        }
        return result
    }

    private fun encodeAnnotationItem(item: AnnotationItem): JSONObject {
        val obj = JSONObject()
        obj.put("id", item.id)
        when (item) {
            is AnnotationItem.InkStroke -> {
                obj.put("kind", "ink")
                obj.put("color", item.colorArgb)
                obj.put("width", item.strokeWidthNorm.toDouble())
                obj.put("highlighter", item.isHighlighter)
                obj.put("points", encodePoints(item.points))
            }
            is AnnotationItem.TextNote -> {
                obj.put("kind", "text")
                obj.put("x", item.x.toDouble())
                obj.put("y", item.y.toDouble())
                obj.put("text", item.text)
                obj.put("color", item.colorArgb)
                obj.put("fontSize", item.fontSizeNorm.toDouble())
                obj.put("bg", item.hasBackground)
            }
            is AnnotationItem.ShapeAnnotation -> {
                obj.put("kind", "shape")
                obj.put("shape", item.kind.name)
                obj.put("sx", item.startX.toDouble())
                obj.put("sy", item.startY.toDouble())
                obj.put("ex", item.endX.toDouble())
                obj.put("ey", item.endY.toDouble())
                obj.put("color", item.colorArgb)
                obj.put("width", item.strokeWidthNorm.toDouble())
                obj.put("filled", item.filled)
            }
            is AnnotationItem.SignatureAnnotation -> {
                obj.put("kind", "signature")
                obj.put("sigId", item.signatureId)
                obj.put("strokes", encodeStrokeList(item.strokes))
                obj.put("x", item.x.toDouble())
                obj.put("y", item.y.toDouble())
                obj.put("w", item.width.toDouble())
                obj.put("h", item.height.toDouble())
                obj.put("color", item.colorArgb)
            }
            is AnnotationItem.StampAnnotation -> {
                obj.put("kind", "stamp")
                obj.put("label", item.label)
                obj.put("color", item.colorArgb)
                obj.put("x", item.x.toDouble())
                obj.put("y", item.y.toDouble())
                obj.put("w", item.width.toDouble())
                obj.put("h", item.height.toDouble())
            }
            is AnnotationItem.ImageOverlayAnnotation -> {
                obj.put("kind", "imageOverlay")
                obj.put("path", item.imagePath)
                obj.put("x", item.x.toDouble())
                obj.put("y", item.y.toDouble())
                obj.put("w", item.width.toDouble())
                obj.put("h", item.height.toDouble())
            }
        }
        return obj
    }

    private fun decodeAnnotationItem(obj: JSONObject): AnnotationItem? {
        val id = obj.getString("id")
        return when (obj.optString("kind")) {
            "ink" -> AnnotationItem.InkStroke(
                id = id,
                points = decodePoints(obj.getJSONArray("points")),
                colorArgb = obj.getLong("color"),
                strokeWidthNorm = obj.getDouble("width").toFloat(),
                isHighlighter = obj.optBoolean("highlighter", false),
            )
            "text" -> AnnotationItem.TextNote(
                id = id,
                x = obj.getDouble("x").toFloat(),
                y = obj.getDouble("y").toFloat(),
                text = obj.getString("text"),
                colorArgb = obj.getLong("color"),
                fontSizeNorm = obj.optDouble("fontSize", 0.026).toFloat(),
                hasBackground = obj.optBoolean("bg", true),
            )
            "shape" -> AnnotationItem.ShapeAnnotation(
                id = id,
                kind = ShapeKind.valueOf(obj.optString("shape", ShapeKind.RECTANGLE.name)),
                startX = obj.getDouble("sx").toFloat(),
                startY = obj.getDouble("sy").toFloat(),
                endX = obj.getDouble("ex").toFloat(),
                endY = obj.getDouble("ey").toFloat(),
                colorArgb = obj.getLong("color"),
                strokeWidthNorm = obj.optDouble("width", 0.0045).toFloat(),
                filled = obj.optBoolean("filled", false),
            )
            "signature" -> AnnotationItem.SignatureAnnotation(
                id = id,
                signatureId = obj.optString("sigId", ""),
                strokes = decodeStrokeList(obj.getJSONArray("strokes")),
                x = obj.getDouble("x").toFloat(),
                y = obj.getDouble("y").toFloat(),
                width = obj.optDouble("w", 0.28).toFloat(),
                height = obj.optDouble("h", 0.10).toFloat(),
                colorArgb = obj.getLong("color"),
            )
            "stamp" -> AnnotationItem.StampAnnotation(
                id = id,
                label = obj.getString("label"),
                colorArgb = obj.getLong("color"),
                x = obj.getDouble("x").toFloat(),
                y = obj.getDouble("y").toFloat(),
                width = obj.optDouble("w", 0.24).toFloat(),
                height = obj.optDouble("h", 0.075).toFloat(),
            )
            "imageOverlay" -> AnnotationItem.ImageOverlayAnnotation(
                id = id,
                imagePath = obj.getString("path"),
                x = obj.getDouble("x").toFloat(),
                y = obj.getDouble("y").toFloat(),
                width = obj.optDouble("w", 0.28).toFloat(),
                height = obj.optDouble("h", 0.20).toFloat(),
            )
            else -> null
        }
    }

    fun encodeStrokeList(strokes: List<List<NormPoint>>): JSONArray {
        val arr = JSONArray()
        for (stroke in strokes) {
            arr.put(encodePoints(stroke))
        }
        return arr
    }

    fun decodeStrokeList(arr: JSONArray): List<List<NormPoint>> {
        val list = mutableListOf<List<NormPoint>>()
        for (i in 0 until arr.length()) {
            list.add(decodePoints(arr.getJSONArray(i)))
        }
        return list
    }

    fun encodeStrokeListString(strokes: List<List<NormPoint>>): String =
        encodeStrokeList(strokes).toString()

    fun decodeStrokeListString(json: String): List<List<NormPoint>> =
        if (json.isBlank()) emptyList() else decodeStrokeList(JSONArray(json))

    private fun encodePoints(points: List<NormPoint>): JSONArray {
        val arr = JSONArray()
        for (p in points) {
            arr.put(p.x.toDouble())
            arr.put(p.y.toDouble())
        }
        return arr
    }

    private fun decodePoints(arr: JSONArray): List<NormPoint> {
        val list = ArrayList<NormPoint>(arr.length() / 2)
        var i = 0
        while (i + 1 < arr.length()) {
            list.add(NormPoint(arr.getDouble(i).toFloat(), arr.getDouble(i + 1).toFloat()))
            i += 2
        }
        return list
    }

    fun encodeBookmarks(bookmarks: List<BookmarkItem>): String {
        val arr = JSONArray()
        for (b in bookmarks) {
            val obj = JSONObject()
            obj.put("id", b.id)
            obj.put("pageId", b.pageId)
            obj.put("pageNum", b.pageNumberOneBased)
            obj.put("label", b.label)
            obj.put("createdAt", b.createdAt)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeBookmarks(json: String): List<BookmarkItem> {
        if (json.isBlank()) return emptyList()
        val arr = JSONArray(json)
        val result = mutableListOf<BookmarkItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            result.add(
                BookmarkItem(
                    id = obj.getString("id"),
                    pageId = obj.getString("pageId"),
                    pageNumberOneBased = obj.getInt("pageNum"),
                    label = obj.getString("label"),
                    createdAt = obj.optLong("createdAt", 0L),
                ),
            )
        }
        return result
    }
}
