package com.gps.warehouse.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import com.gps.warehouse.R
import java.io.File
import java.nio.ByteBuffer

@Composable
fun AppIconProd() {
    Image(
        painter = painterResource(id = R.mipmap.ic_background_prod_full_size),
        contentDescription = "Иконка приложения",
    )
}

@Composable
fun AppIconTest() {
    Image(
        painter = painterResource(id = R.mipmap.ic_background_test_full_size),
        contentDescription = "Иконка приложения",
    )
}

@SuppressLint("ResourceType", "LocalContextResourcesRead")
@Composable
fun AppIconCow(modifier: Modifier = Modifier) {
    val context = LocalContext.current

    // Читаем GIF из ресурсов и декодируем в AnimatedImageDrawable
    val drawable = remember(context) {
        try {
            // openRawResource читает байты напрямую из res/drawable
            context.resources.openRawResource(R.drawable.cow_flex_dev_cutter).use { inputStream ->
                val source = ImageDecoder.createSource(inputStream.readBytes().toByteBuffer())
                ImageDecoder.decodeDrawable(source) as? AnimatedImageDrawable
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    if (drawable != null) {
        Image(
            modifier = modifier,
            painter = rememberDrawablePainter(drawable = drawable),
            contentDescription = "animated cow",
            contentScale = ContentScale.Fit
        )
    } else {
        AppIconTest()
    }
}

// Утилита для конвертации ByteArray -> ByteBuffer
private fun ByteArray.toByteBuffer(): ByteBuffer {
    val buffer = ByteBuffer.allocateDirect(size)
    buffer.put(this)
    buffer.rewind()
    return buffer
}

@Preview
@Composable
fun PreviewAppIconProd(){
    AppIconProd()
}

@Preview
@Composable
fun PreviewAppIconTest(){
    AppIconTest()
}

@Preview
@Composable
fun PreviewAppIconCow(){
    AppIconCow()
}