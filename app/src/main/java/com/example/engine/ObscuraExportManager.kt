package com.example.engine

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.webkit.WebView
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExportedAsset(
    val fileName: String,
    val savedLocation: String,
    val shareUri: Uri
)

/**
 * Zero-permission Download & Export Manager (Play Policy compliant):
 * - Saves directly to Android Downloads/Obscura via MediaStore.Downloads (API 29+)
 *   or app Downloads directory (API 24-28) without requiring broad storage permissions.
 * - Opens Android Share Sheet via FileProvider / Content URI for instant access.
 */
object ObscuraExportManager {

    private fun exportsDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun timestamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun exportTextFile(
        context: Context,
        baseName: String,
        extension: String,
        mimeType: String,
        content: String
    ): Result<ExportedAsset> = runCatching {
        val safeBase = baseName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(36).ifBlank { "obscura_export" }
        val fileName = "${safeBase}_${timestamp()}.$extension"
        val bytes = content.toByteArray(Charsets.UTF_8)
        saveAndShareBytes(context, fileName, mimeType, bytes, "Download / Share $fileName")
    }

    fun captureSnapshotPng(
        context: Context,
        page: FetchedPage,
        webView: WebView?
    ): Result<ExportedAsset> = runCatching {
        val bitmap: Bitmap = if (webView != null && webView.width > 0 && webView.height > 0) {
            val w = webView.width.coerceIn(360, 1440)
            val h = webView.height.coerceIn(600, 2200)
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
                val canvas = Canvas(bmp)
                canvas.drawColor(Color.parseColor("#0B111C"))
                webView.draw(canvas)
            }
        } else {
            renderReportBitmap(page)
        }

        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 95, baos)
        val fileName = "obscura_snapshot_${timestamp()}.png"
        saveAndShareBytes(context, fileName, "image/png", baos.toByteArray(), "Share Obscura Snapshot (PNG)")
    }

    fun exportPdfReport(
        context: Context,
        page: FetchedPage
    ): Result<ExportedAsset> = runCatching {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val contentWidth = (pageWidth - margin * 2).toInt()

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0A0F18")
            style = Paint.Style.FILL
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 9.5f
            typeface = Typeface.MONOSPACE
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 10.5f
            typeface = Typeface.SANS_SERIF
        }

        val fullText = page.cleanMarkdown.ifBlank { page.title }
        val staticLayout = StaticLayout.Builder
            .obtain(fullText, 0, fullText.length, bodyPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(3f, 1.15f)
            .build()

        var lineIdx = 0
        var pageNum = 1
        val totalLines = staticLayout.lineCount

        while (lineIdx < totalLines && pageNum <= 15) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
            val pdfPage = pdf.startPage(pageInfo)
            val canvas = pdfPage.canvas
            canvas.drawColor(Color.WHITE)

            var yCursor = margin
            if (pageNum == 1) {
                canvas.drawRoundRect(margin, margin, pageWidth - margin, margin + 78f, 10f, 10f, headerPaint)
                canvas.drawText(page.title.take(64), margin + 14f, margin + 26f, titlePaint)
                canvas.drawText("URL: ${page.finalUrl.take(78)}", margin + 14f, margin + 46f, metaPaint)
                canvas.drawText(
                    "ENGINE: ${page.fetchSource.badge} | BLOCKED: ${page.blockedTrackersCount} | OBSCURA PDF",
                    margin + 14f,
                    margin + 63f,
                    metaPaint
                )
                yCursor = margin + 96f
            }

            val maxY = pageHeight - margin - 20f
            while (lineIdx < totalLines) {
                val lineHeight = (staticLayout.getLineBottom(lineIdx) - staticLayout.getLineTop(lineIdx)).toFloat()
                if (yCursor + lineHeight > maxY) break
                val start = staticLayout.getLineStart(lineIdx)
                val end = staticLayout.getLineEnd(lineIdx)
                val lineText = fullText.substring(start, end).trimEnd('\n', '\r')
                canvas.drawText(lineText, margin, yCursor + bodyPaint.textSize, bodyPaint)
                yCursor += lineHeight
                lineIdx++
            }

            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 8.5f
                typeface = Typeface.MONOSPACE
            }
            canvas.drawText("Obscura AI Browser · Page $pageNum", margin, pageHeight - 20f, footerPaint)
            pdf.finishPage(pdfPage)
            pageNum++
        }

        val baos = ByteArrayOutputStream()
        pdf.writeTo(baos)
        pdf.close()

        val fileName = "obscura_report_${timestamp()}.pdf"
        saveAndShareBytes(context, fileName, "application/pdf", baos.toByteArray(), "Save / Share Obscura PDF")
    }

    private fun saveAndShareBytes(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        chooserTitle: String
    ): ExportedAsset {
        var savedLocation = "Downloads/Obscura/$fileName"
        var publicUri: Uri? = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Obscura")
            }
            val resolver = context.contentResolver
            val insertedUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (insertedUri != null) {
                resolver.openOutputStream(insertedUri)?.use { out -> out.write(bytes) }
                publicUri = insertedUri
            }
        } else {
            val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: exportsDir(context)
            val obscuraDir = File(downloadsDir, "Obscura").apply { if (!exists()) mkdirs() }
            val outFile = File(obscuraDir, fileName)
            FileOutputStream(outFile).use { it.write(bytes) }
            savedLocation = outFile.absolutePath
        }

        // Also keep a FileProvider copy for universal share-sheet compatibility
        val cacheFile = File(exportsDir(context), fileName)
        FileOutputStream(cacheFile).use { it.write(bytes) }
        val shareUri = publicUri ?: FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            cacheFile
        )

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)

        return ExportedAsset(
            fileName = fileName,
            savedLocation = savedLocation,
            shareUri = shareUri
        )
    }

    private fun renderReportBitmap(page: FetchedPage): Bitmap {
        val width = 1080
        val height = 1600
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#070B12"))

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#131D2E")
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(48f, 48f, width - 48f, 230f, 24f, 24f, cardPaint)
        canvas.drawRoundRect(48f, 48f, width - 48f, 230f, 24f, 24f, borderPaint)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            textSize = 36f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val urlPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#10B981")
            textSize = 22f
            typeface = Typeface.MONOSPACE
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E5EEF8")
            textSize = 25f
            typeface = Typeface.SANS_SERIF
        }

        canvas.drawText("OBSCURA AI SNAPSHOT", 80f, 108f, titlePaint)
        canvas.drawText(page.finalUrl.take(64), 80f, 152f, urlPaint)
        canvas.drawText(
            "${page.fetchSource.badge}  ·  ${page.blockedTrackersCount} trackers stripped  ·  ${page.latencyMs}ms",
            80f,
            196f,
            urlPaint
        )

        val snippet = page.cleanMarkdown.take(2600)
        val layout = StaticLayout.Builder
            .obtain(snippet, 0, snippet.length, bodyPaint, width - 112)
            .setLineSpacing(8f, 1.15f)
            .build()
        canvas.save()
        canvas.translate(56f, 270f)
        layout.draw(canvas)
        canvas.restore()

        return bitmap
    }
}
