package com.rta.dignify.feature.picks

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

/** 서버 계약: 정사각 1080px JPEG(5MB 이하). */
private const val COVER_SIDE = 1080

/**
 * 고른 사진을 가운데 정사각으로 잘라 1080px JPEG로 만든다. 큰 사진은 디코딩 때부터 줄여 메모리를 아낀다.
 *
 * ponytail: API 28 미만은 BitmapFactory라 EXIF 회전을 안 읽는다(세로 사진이 눕는 기기가 있을 수 있음).
 * minSdk 26·27 사용자가 의미 있게 있으면 androidx.exifinterface로 돌린다.
 */
fun squareCoverJpeg(context: Context, uri: Uri): ByteArray {
    val source = decode(context, uri)
    val side = min(source.width, source.height)
    val cropped = Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side)
    val scaled = Bitmap.createScaledBitmap(cropped, COVER_SIDE, COVER_SIDE, true)
    return ByteArrayOutputStream().use { out ->
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        out.toByteArray()
    }
}

private fun decode(context: Context, uri: Uri): Bitmap {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            // 짧은 변이 1080보다 크면 그 비율로 줄여 디코딩한다(회전은 ImageDecoder가 반영).
            val scale = max(1f, min(info.size.width, info.size.height) / COVER_SIDE.toFloat())
            decoder.setTargetSize((info.size.width / scale).toInt(), (info.size.height / scale).toInt())
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (min(bounds.outWidth, bounds.outHeight) / (sample * 2) >= COVER_SIDE) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) }
        ?: error("cannot decode $uri")
}
