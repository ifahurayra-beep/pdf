package com.example.pdf

import android.util.Xml
import com.example.model.PresentationContent
import com.example.model.PresentationSlide
import com.example.model.SlideTheme
import com.example.model.SpreadsheetContent
import com.example.model.SpreadsheetSheet
import com.example.model.WordBlock
import com.example.model.WordBlockType
import com.example.model.WordDocumentContent
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object OfficeAndFileCodec {

    // --- JSON codecs for structured Room persistence ---

    fun encodeWord(content: WordDocumentContent): String {
        val arr = JSONArray()
        for (b in content.blocks) {
            arr.put(
                JSONObject().apply {
                    put("id", b.id)
                    put("type", b.type.name)
                    put("text", b.text)
                },
            )
        }
        return JSONObject().put("blocks", arr).toString()
    }

    fun decodeWord(json: String): WordDocumentContent {
        if (json.isBlank()) return WordDocumentContent()
        val obj = JSONObject(json)
        val arr = obj.optJSONArray("blocks") ?: return WordDocumentContent()
        val list = mutableListOf<WordBlock>()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val type = runCatching {
                WordBlockType.valueOf(item.optString("type", WordBlockType.PARAGRAPH.name))
            }.getOrDefault(WordBlockType.PARAGRAPH)
            list.add(
                WordBlock(
                    id = item.optString("id", java.util.UUID.randomUUID().toString()),
                    type = type,
                    text = item.optString("text", ""),
                ),
            )
        }
        return WordDocumentContent(if (list.isEmpty()) WordDocumentContent().blocks else list)
    }

    fun encodeSpreadsheet(content: SpreadsheetContent): String {
        val sheetsArr = JSONArray()
        for (sheet in content.sheets) {
            val rowsArr = JSONArray()
            for (row in sheet.rows) {
                val rowArr = JSONArray()
                for (cell in row) rowArr.put(cell)
                rowsArr.put(rowArr)
            }
            sheetsArr.put(
                JSONObject().apply {
                    put("id", sheet.id)
                    put("name", sheet.name)
                    put("rows", rowsArr)
                },
            )
        }
        return JSONObject().put("sheets", sheetsArr).toString()
    }

    fun decodeSpreadsheet(json: String): SpreadsheetContent {
        if (json.isBlank()) return SpreadsheetContent.createEmpty()
        val obj = JSONObject(json)
        val sheetsArr = obj.optJSONArray("sheets") ?: return SpreadsheetContent.createEmpty()
        val sheets = mutableListOf<SpreadsheetSheet>()
        for (s in 0 until sheetsArr.length()) {
            val sObj = sheetsArr.getJSONObject(s)
            val rowsArr = sObj.optJSONArray("rows") ?: JSONArray()
            val rows = mutableListOf<List<String>>()
            for (r in 0 until rowsArr.length()) {
                val rArr = rowsArr.getJSONArray(r)
                val row = mutableListOf<String>()
                for (c in 0 until rArr.length()) row.add(rArr.optString(c, ""))
                rows.add(row)
            }
            sheets.add(
                SpreadsheetSheet(
                    id = sObj.optString("id", java.util.UUID.randomUUID().toString()),
                    name = sObj.optString("name", "Sheet${s + 1}"),
                    rows = if (rows.isEmpty()) listOf(List(6) { "" }) else rows,
                ),
            )
        }
        return SpreadsheetContent(if (sheets.isEmpty()) SpreadsheetContent.createEmpty().sheets else sheets)
    }

    fun encodePresentation(content: PresentationContent): String {
        val arr = JSONArray()
        for (slide in content.slides) {
            arr.put(
                JSONObject().apply {
                    put("id", slide.id)
                    put("title", slide.title)
                    put("body", slide.body)
                    put("theme", slide.theme.name)
                },
            )
        }
        return JSONObject().put("slides", arr).toString()
    }

    fun decodePresentation(json: String): PresentationContent {
        if (json.isBlank()) return PresentationContent()
        val obj = JSONObject(json)
        val arr = obj.optJSONArray("slides") ?: return PresentationContent()
        val list = mutableListOf<PresentationSlide>()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val theme = runCatching {
                SlideTheme.valueOf(item.optString("theme", SlideTheme.CLASSIC_WHITE.name))
            }.getOrDefault(SlideTheme.CLASSIC_WHITE)
            list.add(
                PresentationSlide(
                    id = item.optString("id", java.util.UUID.randomUUID().toString()),
                    title = item.optString("title", ""),
                    body = item.optString("body", ""),
                    theme = theme,
                ),
            )
        }
        return PresentationContent(if (list.isEmpty()) PresentationContent().slides else list)
    }

    // --- CSV parser & writer ---

    fun parseCsv(text: String, delimiter: Char = ','): SpreadsheetContent {
        val rows = mutableListOf<MutableList<String>>()
        var currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        cell.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    cell.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        currentRow.add(cell.toString())
                        cell.clear()
                    }
                    '\r' -> Unit
                    '\n' -> {
                        currentRow.add(cell.toString())
                        cell.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> cell.append(c)
                }
            }
            i++
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString())
            rows.add(currentRow)
        }
        val maxCols = maxOf(6, rows.maxOfOrNull { it.size } ?: 6)
        val minRows = maxOf(12, rows.size)
        val normalized = MutableList(minRows) { rIdx ->
            val src = rows.getOrNull(rIdx).orEmpty()
            List(maxCols) { cIdx -> src.getOrElse(cIdx) { "" } }
        }
        return SpreadsheetContent(listOf(SpreadsheetSheet(name = "Sheet1", rows = normalized)))
    }

    fun toCsv(content: SpreadsheetContent): String {
        val sheet = content.sheets.firstOrNull() ?: return ""
        val sb = StringBuilder()
        for (row in sheet.rows) {
            // Trim trailing empty cells per row cleanly while keeping structure
            val lastNonEmpty = row.indexOfLast { it.isNotEmpty() }
            if (lastNonEmpty < 0) continue
            for (c in 0..lastNonEmpty) {
                if (c > 0) sb.append(',')
                val valStr = row[c]
                if (valStr.contains(',') || valStr.contains('"') || valStr.contains('\n')) {
                    sb.append('"').append(valStr.replace("\"", "\"\"")).append('"')
                } else {
                    sb.append(valStr)
                }
            }
            sb.append('\n')
        }
        return sb.toString()
    }

    // --- OOXML DOCX Read & Write ---

    fun readZipEntries(input: InputStream): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var len: Int
                    while (zip.read(buf).also { len = it } > 0) {
                        out.write(buf, 0, len)
                    }
                    entries[entry.name] = out.toByteArray()
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return entries
    }

    fun parseDocxFromEntries(entries: Map<String, ByteArray>): WordDocumentContent {
        val docBytes = entries["word/document.xml"] ?: return WordDocumentContent()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(docBytes), "UTF-8")

        val blocks = mutableListOf<WordBlock>()
        var inParagraph = false
        var currentStyle = ""
        var isBullet = false
        val paraText = StringBuilder()
        var inText = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name
                    when (name) {
                        "p", "w:p" -> {
                            inParagraph = true
                            currentStyle = ""
                            isBullet = false
                            paraText.clear()
                        }
                        "pStyle", "w:pStyle" -> {
                            currentStyle = parser.getAttributeValue(null, "w:val")
                                ?: parser.getAttributeValue(null, "val")
                                ?: ""
                        }
                        "numPr", "w:numPr" -> isBullet = true
                        "t", "w:t" -> if (inParagraph) inText = true
                        "br", "w:br" -> if (inParagraph) paraText.append('\n')
                        "tab", "w:tab" -> if (inParagraph) paraText.append("    ")
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inParagraph && inText) {
                        paraText.append(parser.text ?: "")
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name
                    when (name) {
                        "t", "w:t" -> inText = false
                        "p", "w:p" -> {
                            inParagraph = false
                            val text = paraText.toString()
                            if (text.isNotBlank() || blocks.isEmpty()) {
                                val type = when {
                                    currentStyle.contains("Heading1", ignoreCase = true) ||
                                        currentStyle.equals("Title", ignoreCase = true) -> WordBlockType.HEADING_1
                                    currentStyle.contains("Heading", ignoreCase = true) ||
                                        currentStyle.equals("Subtitle", ignoreCase = true) -> WordBlockType.HEADING_2
                                    currentStyle.contains("Quote", ignoreCase = true) -> WordBlockType.QUOTE
                                    isBullet -> WordBlockType.BULLET
                                    else -> WordBlockType.PARAGRAPH
                                }
                                blocks.add(WordBlock(type = type, text = text))
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return WordDocumentContent(if (blocks.isEmpty()) WordDocumentContent().blocks else blocks)
    }

    fun writeDocxFile(content: WordDocumentContent, destFile: File) {
        val contentTypes = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
              <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
            </Types>
        """.trimIndent()

        val rootRels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
            </Relationships>
        """.trimIndent()

        val docRels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
            </Relationships>
        """.trimIndent()

        val stylesXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
                <w:name w:val="Normal"/>
                <w:rPr><w:sz w:val="22"/></w:rPr>
              </w:style>
              <w:style w:type="paragraph" w:styleId="Heading1">
                <w:name w:val="heading 1"/>
                <w:rPr><w:b/><w:sz w:val="36"/></w:rPr>
              </w:style>
              <w:style w:type="paragraph" w:styleId="Heading2">
                <w:name w:val="heading 2"/>
                <w:rPr><w:b/><w:sz w:val="28"/></w:rPr>
              </w:style>
              <w:style w:type="paragraph" w:styleId="Quote">
                <w:name w:val="Quote"/>
                <w:rPr><w:i/><w:color w:val="555555"/></w:rPr>
              </w:style>
            </w:styles>
        """.trimIndent()

        val bodyXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""")
            for (block in content.blocks) {
                val styleId = when (block.type) {
                    WordBlockType.HEADING_1 -> "Heading1"
                    WordBlockType.HEADING_2 -> "Heading2"
                    WordBlockType.QUOTE -> "Quote"
                    else -> "Normal"
                }
                val text = if (block.type == WordBlockType.BULLET) "• ${block.text}" else block.text
                append("<w:p>")
                append("""<w:pPr><w:pStyle w:val="$styleId"/></w:pPr>""")
                append("<w:r>")
                if (block.type == WordBlockType.HEADING_1 || block.type == WordBlockType.HEADING_2) {
                    append("<w:rPr><w:b/></w:rPr>")
                }
                append("""<w:t xml:space="preserve">${escapeXml(text)}</w:t>""")
                append("</w:r></w:p>")
            }
            append("""<w:sectPr/></w:body></w:document>""")
        }

        ZipOutputStream(FileOutputStream(destFile)).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", contentTypes)
            writeZipEntry(zip, "_rels/.rels", rootRels)
            writeZipEntry(zip, "word/_rels/document.xml.rels", docRels)
            writeZipEntry(zip, "word/styles.xml", stylesXml)
            writeZipEntry(zip, "word/document.xml", bodyXml)
        }
    }

    // --- OOXML XLSX Read & Write ---

    fun parseXlsxFromEntries(entries: Map<String, ByteArray>): SpreadsheetContent {
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) }.orEmpty()
        val sheetEntries = entries.keys
            .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
            .sortedBy { name ->
                name.removePrefix("xl/worksheets/sheet").removeSuffix(".xml").toIntOrNull() ?: 999
            }

        if (sheetEntries.isEmpty()) return SpreadsheetContent.createEmpty()

        val sheetNames = entries["xl/workbook.xml"]?.let { parseWorkbookSheetNames(it) }.orEmpty()
        val parsedSheets = sheetEntries.mapIndexed { idx, entryName ->
            val bytes = entries[entryName]!!
            val grid = parseWorksheetGrid(bytes, sharedStrings)
            val title = sheetNames.getOrElse(idx) { "Sheet${idx + 1}" }
            SpreadsheetSheet(name = title, rows = grid)
        }
        return SpreadsheetContent(parsedSheets)
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var inSi = false
        var inT = false
        val sb = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "si" -> {
                        inSi = true
                        sb.clear()
                    }
                    "t" -> if (inSi) inT = true
                }
                XmlPullParser.TEXT -> if (inSi && inT) sb.append(parser.text ?: "")
                XmlPullParser.END_TAG -> when (parser.name) {
                    "t" -> inT = false
                    "si" -> {
                        inSi = false
                        result.add(sb.toString())
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseWorkbookSheetNames(bytes: ByteArray): List<String> {
        val names = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "sheet") {
                val n = parser.getAttributeValue(null, "name")
                if (!n.isNullOrBlank()) names.add(n)
            }
            event = parser.next()
        }
        return names
    }

    private fun parseWorksheetGrid(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val cells = mutableMapOf<Pair<Int, Int>, String>()
        var maxRow = 0
        var maxCol = 0

        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var currentRow = 0
        var currentCol = 0
        var cellType = ""
        var inV = false
        var inT = false
        val valueBuf = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "c" -> {
                        val ref = parser.getAttributeValue(null, "r") ?: ""
                        cellType = parser.getAttributeValue(null, "t") ?: ""
                        val (r, c) = parseCellRef(ref)
                        currentRow = r
                        currentCol = c
                        valueBuf.clear()
                    }
                    "v" -> inV = true
                    "t" -> inT = true
                }
                XmlPullParser.TEXT -> if (inV || inT) valueBuf.append(parser.text ?: "")
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v" -> inV = false
                    "t" -> inT = false
                    "c" -> {
                        val raw = valueBuf.toString()
                        val resolved = when (cellType) {
                            "s" -> raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                            else -> raw
                        }
                        if (resolved.isNotEmpty()) {
                            cells[currentRow to currentCol] = resolved
                            maxRow = maxOf(maxRow, currentRow)
                            maxCol = maxOf(maxCol, currentCol)
                        }
                    }
                }
            }
            event = parser.next()
        }

        val totalRows = maxOf(14, maxRow + 2)
        val totalCols = maxOf(6, maxCol + 2)
        return List(totalRows) { r ->
            List(totalCols) { c -> cells[r to c] ?: "" }
        }
    }

    private fun parseCellRef(ref: String): Pair<Int, Int> {
        var col = 0
        var row = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
            } else if (ch.isDigit()) {
                row = row * 10 + (ch - '0')
            }
        }
        return (row - 1).coerceAtLeast(0) to (col - 1).coerceAtLeast(0)
    }

    fun colIndexToName(colIndex: Int): String {
        var idx = colIndex
        val sb = StringBuilder()
        while (idx >= 0) {
            sb.insert(0, ('A' + (idx % 26)))
            idx = idx / 26 - 1
        }
        return sb.toString()
    }

    fun writeXlsxFile(content: SpreadsheetContent, destFile: File) {
        val sheets = if (content.sheets.isEmpty()) SpreadsheetContent.createEmpty().sheets else content.sheets
        val sharedList = mutableListOf<String>()
        val sharedIndexMap = mutableMapOf<String, Int>()

        fun getSharedIndex(text: String): Int {
            return sharedIndexMap.getOrPut(text) {
                val idx = sharedList.size
                sharedList.add(text)
                idx
            }
        }

        val sheetXmls = sheets.map { sheet ->
            buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
                sheet.rows.forEachIndexed { rIdx, row ->
                    val hasAny = row.any { it.isNotEmpty() }
                    if (hasAny) {
                        append("""<row r="${rIdx + 1}">""")
                        row.forEachIndexed { cIdx, cellVal ->
                            if (cellVal.isNotEmpty()) {
                                val ref = "${colIndexToName(cIdx)}${rIdx + 1}"
                                val num = cellVal.toDoubleOrNull()
                                if (num != null && !cellVal.startsWith("0") || cellVal == "0") {
                                    append("""<c r="$ref"><v>$cellVal</v></c>""")
                                } else {
                                    val sIdx = getSharedIndex(cellVal)
                                    append("""<c r="$ref" t="s"><v>$sIdx</v></c>""")
                                }
                            }
                        }
                        append("</row>")
                    }
                }
                append("</sheetData></worksheet>")
            }
        }

        val sharedStringsXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${sharedList.size}" uniqueCount="${sharedList.size}">""")
            for (s in sharedList) {
                append("""<si><t xml:space="preserve">${escapeXml(s)}</t></si>""")
            }
            append("</sst>")
        }

        val sheetOverrides = sheets.indices.joinToString("\n") { i ->
            """<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
        }
        val contentTypes = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
              <Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
              $sheetOverrides
            </Types>
        """.trimIndent()

        val rootRels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
            </Relationships>
        """.trimIndent()

        val workbookRels = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
            sheets.indices.forEach { i ->
                append("""<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>""")
            }
            append("""<Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>""")
            append("</Relationships>")
        }

        val workbookXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""")
            sheets.forEachIndexed { i, sheet ->
                append("""<sheet name="${escapeXml(sheet.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""")
            }
            append("</sheets></workbook>")
        }

        ZipOutputStream(FileOutputStream(destFile)).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", contentTypes)
            writeZipEntry(zip, "_rels/.rels", rootRels)
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", workbookRels)
            writeZipEntry(zip, "xl/workbook.xml", workbookXml)
            writeZipEntry(zip, "xl/sharedStrings.xml", sharedStringsXml)
            sheetXmls.forEachIndexed { i, xml ->
                writeZipEntry(zip, "xl/worksheets/sheet${i + 1}.xml", xml)
            }
        }
    }

    // --- OOXML PPTX Read & Write ---

    fun parsePptxFromEntries(entries: Map<String, ByteArray>): PresentationContent {
        val slideEntries = entries.keys
            .filter { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }
            .sortedBy { name ->
                name.removePrefix("ppt/slides/slide").removeSuffix(".xml").toIntOrNull() ?: 999
            }
        if (slideEntries.isEmpty()) return PresentationContent()

        val slides = slideEntries.mapIndexed { idx, name ->
            val bytes = entries[name]!!
            val paragraphs = extractSlideTextParagraphs(bytes)
            val title = paragraphs.firstOrNull()?.ifBlank { null } ?: "Slide ${idx + 1}"
            val body = paragraphs.drop(1).joinToString("\n")
            PresentationSlide(title = title, body = body)
        }
        return PresentationContent(slides)
    }

    private fun extractSlideTextParagraphs(bytes: ByteArray): List<String> {
        val paragraphs = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var inP = false
        var inT = false
        val sb = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "p", "a:p" -> {
                        inP = true
                        sb.clear()
                    }
                    "t", "a:t" -> if (inP) inT = true
                }
                XmlPullParser.TEXT -> if (inP && inT) sb.append(parser.text ?: "")
                XmlPullParser.END_TAG -> when (parser.name) {
                    "t", "a:t" -> inT = false
                    "p", "a:p" -> {
                        inP = false
                        val text = sb.toString().trim()
                        if (text.isNotEmpty()) paragraphs.add(text)
                    }
                }
            }
            event = parser.next()
        }
        return paragraphs
    }

    fun writePptxFile(content: PresentationContent, destFile: File) {
        val slides = if (content.slides.isEmpty()) PresentationContent().slides else content.slides

        val slideOverrides = slides.indices.joinToString("\n") { i ->
            """<Override PartName="/ppt/slides/slide${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>"""
        }

        val contentTypes = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
              <Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>
              <Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>
              $slideOverrides
            </Types>
        """.trimIndent()

        val rootRels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
            </Relationships>
        """.trimIndent()

        val presRels = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
            append("""<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>""")
            slides.indices.forEach { i ->
                append("""<Relationship Id="rId${i + 2}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide${i + 1}.xml"/>""")
            }
            append("</Relationships>")
        }

        val presentationXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">""")
            append("""<p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst>""")
            append("<p:sldIdLst>")
            slides.indices.forEach { i ->
                append("""<p:sldId id="${256 + i}" r:id="rId${i + 2}"/>""")
            }
            append("</p:sldIdLst>")
            append("""<p:sldSz cx="9144000" cy="5143500" type="screen16x9"/><p:notesSz cx="6858000" cy="9144000"/></p:presentation>""")
        }

        val slideMaster = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
              <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
              <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>
              <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
            </p:sldMaster>
        """.trimIndent()

        val slideMasterRels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
            </Relationships>
        """.trimIndent()

        val slideLayout = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank" preserve="1">
              <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
            </p:sldLayout>
        """.trimIndent()

        val slideLayoutRels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
            </Relationships>
        """.trimIndent()

        val slideRels = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
            </Relationships>
        """.trimIndent()

        ZipOutputStream(FileOutputStream(destFile)).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", contentTypes)
            writeZipEntry(zip, "_rels/.rels", rootRels)
            writeZipEntry(zip, "ppt/_rels/presentation.xml.rels", presRels)
            writeZipEntry(zip, "ppt/presentation.xml", presentationXml)
            writeZipEntry(zip, "ppt/slideMasters/slideMaster1.xml", slideMaster)
            writeZipEntry(zip, "ppt/slideMasters/_rels/slideMaster1.xml.rels", slideMasterRels)
            writeZipEntry(zip, "ppt/slideLayouts/slideLayout1.xml", slideLayout)
            writeZipEntry(zip, "ppt/slideLayouts/_rels/slideLayout1.xml.rels", slideLayoutRels)

            slides.forEachIndexed { idx, slide ->
                val bgHex = String.format("%06X", slide.theme.bgColorArgb and 0xFFFFFFL)
                val titleHex = String.format("%06X", slide.theme.titleColorArgb and 0xFFFFFFL)
                val bodyHex = String.format("%06X", slide.theme.bodyColorArgb and 0xFFFFFFL)
                val bodyParas = slide.body.lines().joinToString("") { line ->
                    """<a:p><a:r><a:rPr lang="en-US" sz="2000"><a:solidFill><a:srgbClr val="$bodyHex"/></a:solidFill></a:rPr><a:t>${escapeXml(line)}</a:t></a:r></a:p>"""
                }
                val slideXml = """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
                      <p:cSld>
                        <p:bg><p:bgPr><a:solidFill><a:srgbClr val="$bgHex"/></a:solidFill><a:effectLst/></p:bgPr></p:bg>
                        <p:spTree>
                          <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
                          <p:grpSpPr/>
                          <p:sp>
                            <p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
                            <p:spPr><a:xfrm><a:off x="685800" y="457200"/><a:ext cx="7772400" cy="914400"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
                            <p:txBody><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang="en-US" sz="3200" b="1"><a:solidFill><a:srgbClr val="$titleHex"/></a:solidFill></a:rPr><a:t>${escapeXml(slide.title)}</a:t></a:r></a:p></p:txBody>
                          </p:sp>
                          <p:sp>
                            <p:nvSpPr><p:cNvPr id="3" name="Content"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
                            <p:spPr><a:xfrm><a:off x="685800" y="1554480"/><a:ext cx="7772400" cy="3000000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
                            <p:txBody><a:bodyPr/><a:lstStyle/>$bodyParas</p:txBody>
                          </p:sp>
                        </p:spTree>
                      </p:cSld>
                    </p:sld>
                """.trimIndent()
                writeZipEntry(zip, "ppt/slides/slide${idx + 1}.xml", slideXml)
                writeZipEntry(zip, "ppt/slides/_rels/slide${idx + 1}.xml.rels", slideRels)
            }
        }
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun escapeXml(input: String): String {
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
