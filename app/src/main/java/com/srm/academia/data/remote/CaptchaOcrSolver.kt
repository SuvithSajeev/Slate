/*
- Copyright (c) 2026 Suvith Sajeev Nair
- Slate (com.suvith.slate) — Independent Student Productivity App
- All rights reserved.
 */
package com.srm.academia.data.remote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit

class CaptchaOcrModuleUnavailableException(message: String) : Exception(message)

/**
 * Multi-pass on-device ML Kit OCR solver for sp.srmist.edu.in SCaptchaServlet images.
 * Combines 3x upscaling, white-border padding, 3x3 median line-noise removal, and
 * adaptive Otsu thresholding to decode noisy portal CAPTCHAs offline.
 */
object CaptchaOcrSolver {

    @Volatile
    private var sharedRecognizer: TextRecognizer? = null

    private fun getRecognizer(): TextRecognizer {
        return sharedRecognizer ?: synchronized(this) {
            sharedRecognizer ?: TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                .also { sharedRecognizer = it }
        }
    }

    fun solve(captchaBytes: ByteArray): String? {
        if (captchaBytes.isEmpty()) return null
        val original = BitmapFactory.decodeByteArray(captchaBytes, 0, captchaBytes.size) ?: return null
        val recognizer = getRecognizer()

        val variants = mutableListOf<Bitmap>()
        return try {
            val paddedUpscaled = upscaleAndPad(original, scale = 3, padPx = 24)
            variants += paddedUpscaled

            // Pass 1: Contrast-stretched anti-aliased grayscale (preserves thin glyph edges)
            val grayscaleContrast = buildContrastGrayscale(paddedUpscaled)
            variants += grayscaleContrast
            val pass1 = runOcrPass(recognizer, grayscaleContrast)

            // Pass 2: 3x3 median-filtered adaptive Otsu binary (strips thin crossing noise lines)
            val otsuDenoised = buildDenoisedBinary(paddedUpscaled, biasOffset = 0)
            variants += otsuDenoised
            val pass2 = runOcrPass(recognizer, otsuDenoised)

            // Fast consensus: if grayscale and denoised Otsu agree, return immediately
            if (pass1 != null && pass1.equals(pass2, ignoreCase = false)) {
                return pass1
            }

            // Pass 3: Darker ink bias (isolates primary text when strikethrough lines are medium-gray)
            val darkInkBinary = buildDenoisedBinary(paddedUpscaled, biasOffset = -22)
            variants += darkInkBinary
            val pass3 = runOcrPass(recognizer, darkInkBinary)

            val candidates = listOfNotNull(pass2, pass1, pass3)
            if (candidates.isEmpty()) return null

            // Prefer majority agreement, then 5-6 char length (standard SCaptchaServlet length)
            val consensus = candidates.groupingBy { it }.eachCount().maxByOrNull { it.value }
            if (consensus != null && consensus.value >= 2) {
                consensus.key
            } else {
                candidates.firstOrNull { it.length in 5..6 } ?: candidates.first()
            }
        } finally {
            variants.forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
            if (!original.isRecycled) original.recycle()
        }
    }

    private fun runOcrPass(recognizer: TextRecognizer, bitmap: Bitmap): String? {
        return try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val result = Tasks.await(recognizer.process(image), 8, TimeUnit.SECONDS)
            val sanitized = result.text
                .replace(Regex("[^A-Za-z0-9]"), "")
                .trim()
            sanitized.takeIf { it.length in 4..7 }
        } catch (ex: ExecutionException) {
            val mlKitCause = ex.cause as? MlKitException
            if (mlKitCause?.errorCode == MlKitException.UNAVAILABLE) {
                throw CaptchaOcrModuleUnavailableException("ML Kit OCR module is unavailable.")
            }
            null
        } catch (ex: MlKitException) {
            if (ex.errorCode == MlKitException.UNAVAILABLE) {
                throw CaptchaOcrModuleUnavailableException("ML Kit OCR module is unavailable.")
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun upscaleAndPad(src: Bitmap, scale: Int, padPx: Int): Bitmap {
        val scaledW = (src.width * scale).coerceAtLeast(1)
        val scaledH = (src.height * scale).coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, scaledW, scaledH, true)
        val out = Bitmap.createBitmap(scaledW + padPx * 2, scaledH + padPx * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(scaled, padPx.toFloat(), padPx.toFloat(), null)
        if (scaled !== src) scaled.recycle()
        return out
    }

    private fun buildContrastGrayscale(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val contrast = 2.1f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val cm = ColorMatrix().apply {
            setSaturation(0f)
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    private fun buildDenoisedBinary(src: Bitmap, biasOffset: Int): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val lum = IntArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            lum[i] = ((299 * Color.red(p) + 587 * Color.green(p) + 114 * Color.blue(p)) / 1000)
                .coerceIn(0, 255)
        }

        // 3x3 median filter suppresses thin random crossing lines while keeping thick character strokes
        val filtered = lum.copyOf()
        val window = IntArray(9)
        for (y in 1 until h - 1) {
            val rowOffset = y * w
            for (x in 1 until w - 1) {
                var k = 0
                for (dy in -1..1) {
                    val r = (y + dy) * w
                    for (dx in -1..1) {
                        window[k++] = lum[r + x + dx]
                    }
                }
                window.sort()
                filtered[rowOffset + x] = window[4]
            }
        }

        val threshold = (computeOtsuThreshold(filtered) + biasOffset).coerceIn(60, 215)
        val outPixels = IntArray(w * h)
        for (i in filtered.indices) {
            outPixels[i] = if (filtered[i] < threshold) Color.BLACK else Color.WHITE
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(outPixels, 0, w, 0, 0, w, h)
        }
    }

    private fun computeOtsuThreshold(lum: IntArray): Int {
        val hist = IntArray(256)
        for (v in lum) hist[v]++

        val total = lum.size
        var sum = 0L
        for (i in 0..255) sum += i.toLong() * hist[i]

        var sumB = 0L
        var wB = 0
        var maxVariance = -1.0
        var bestThreshold = 140

        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break

            sumB += t.toLong() * hist[t]
            val mB = sumB.toDouble() / wB
            val mF = (sum - sumB).toDouble() / wF
            val variance = wB.toDouble() * wF.toDouble() * (mB - mF) * (mB - mF)
            if (variance > maxVariance) {
                maxVariance = variance
                bestThreshold = t
            }
        }
        return bestThreshold
    }
}