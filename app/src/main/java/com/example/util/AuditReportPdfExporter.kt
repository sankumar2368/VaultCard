package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.domain.AuditActionType
import com.example.domain.AuditLogEntry
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates a formatted, multi-page offline PDF Activity Audit Report using Android's native
 * [PdfDocument] API. Only masked card labels (•••• 1234), action types, authentication methods,
 * and timestamps are printed — full card numbers and CVVs never appear in reports.
 */
object AuditReportPdfExporter {

    private const val PAGE_WIDTH = 595 // Standard A4 postscript points
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f

    fun writePdfToStream(
        logs: List<AuditLogEntry>,
        totalCardsCount: Int,
        outputStream: OutputStream
    ) {
        val pdfDocument = PdfDocument()
        val dateFormat = SimpleDateFormat("MMM dd, yyyy HH:mm:ss", Locale.getDefault())
        val generatedAt = dateFormat.format(Date())

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(16, 42, 86)
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(71, 85, 105)
            textSize = 10f
        }
        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(232, 237, 245)
            style = Paint.Style.FILL
        }
        val tableHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rowTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            textSize = 9.5f
        }
        val dangerRowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(198, 40, 40)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(203, 213, 225)
            strokeWidth = 0.8f
        }

        val failedCount = logs.count { it.actionType == AuditActionType.AUTH_FAILED }
        val viewedCount = logs.count {
            it.actionType == AuditActionType.DETAILS_VIEWED ||
                it.actionType == AuditActionType.NUMBER_COPIED ||
                it.actionType == AuditActionType.CVV_COPIED
        }

        val rowsPerPage = 26
        val chunks = if (logs.isEmpty()) listOf(emptyList()) else logs.chunked(rowsPerPage)

        try {
            chunks.forEachIndexed { pageIndex, pageLogs ->
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIndex + 1).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas: Canvas = page.canvas

                var y = MARGIN + 14f

                // Header
                canvas.drawText("VaultCard · Encrypted Security & Activity Audit Report", MARGIN, y, titlePaint)
                y += 18f
                canvas.drawText(
                    "Generated Offline: $generatedAt   |   App v${BuildConfig.VERSION_NAME}   |   Page ${pageIndex + 1} of ${chunks.size}",
                    MARGIN,
                    y,
                    subtitlePaint
                )
                y += 16f
                canvas.drawText(
                    "Total Cards in Vault: $totalCardsCount   |   Audit Events in Report: ${logs.size}   |   Reveals/Copies: $viewedCount   |   Failed Auth Attempts: $failedCount",
                    MARGIN,
                    y,
                    subtitlePaint
                )
                y += 16f

                // Table Column Header Bar
                canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f, headerBgPaint)
                val colTimeX = MARGIN + 8f
                val colActionX = MARGIN + 140f
                val colCardX = MARGIN + 275f
                val colAuthX = MARGIN + 425f

                canvas.drawText("DATE & TIME", colTimeX, y + 15f, tableHeaderPaint)
                canvas.drawText("ACTIVITY TYPE", colActionX, y + 15f, tableHeaderPaint)
                canvas.drawText("CARD / TARGET", colCardX, y + 15f, tableHeaderPaint)
                canvas.drawText("AUTH METHOD", colAuthX, y + 15f, tableHeaderPaint)
                y += 34f

                if (pageLogs.isEmpty()) {
                    canvas.drawText("No activity events matched the selected filters.", colTimeX, y + 12f, rowTextPaint)
                } else {
                    pageLogs.forEach { entry ->
                        val isAlert = entry.actionType == AuditActionType.AUTH_FAILED ||
                            entry.actionType == AuditActionType.SCAN_FAILED ||
                            entry.actionType == AuditActionType.CARD_DELETED
                        val paintToUse = if (isAlert) dangerRowPaint else rowTextPaint

                        val timeStr = dateFormat.format(Date(entry.timestampMillis))
                        val actionStr = ellipsize(entry.actionType.displayLabel, 22)
                        val cardStr = ellipsize(entry.cardLabel, 25)
                        val authStr = ellipsize(entry.authMethod, 16)

                        canvas.drawText(timeStr, colTimeX, y, rowTextPaint)
                        canvas.drawText(actionStr, colActionX, y, paintToUse)
                        canvas.drawText(cardStr, colCardX, y, rowTextPaint)
                        canvas.drawText(authStr, colAuthX, y, rowTextPaint)

                        y += 8f
                        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, dividerPaint)
                        y += 16f
                    }
                }

                // Footer watermark
                canvas.drawText(
                    "VaultCard 100% Offline Hardware-Encrypted Vault · Made with love by Sandeep 2027 · Zero full card numbers are printed in audit reports.",
                    MARGIN,
                    PAGE_HEIGHT - 24f,
                    subtitlePaint
                )

                pdfDocument.finishPage(page)
            }

            pdfDocument.writeTo(outputStream)
        } finally {
            pdfDocument.close()
        }
    }

    fun exportAndSharePdfReport(
        context: Context,
        logs: List<AuditLogEntry>,
        totalCardsCount: Int
    ): String {
        return try {
            val reportsDir = File(context.cacheDir, "exported_reports").apply { mkdirs() }
            val pdfFile = File(reportsDir, "VaultCard_Audit_Report.pdf")
            pdfFile.outputStream().use { out ->
                writePdfToStream(logs = logs, totalCardsCount = totalCardsCount, outputStream = out)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "VaultCard Security Audit Report")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Export / Share PDF Audit Report"))
            "PDF Audit Report generated (${logs.size} events)"
        } catch (e: Exception) {
            "Failed to export PDF report: ${e.message ?: "Unknown error"}"
        }
    }

    private fun ellipsize(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        return text.take(maxChars - 1) + "…"
    }
}
