package com.rollinkxx.allhands.ui.conversation

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.rollinkxx.allhands.ui.format.RelativeTime
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ThumbnailKind { IMAGE, FILE }

object ImageDecodeSizes {
    const val THUMBNAIL_PX = 256
    const val BUBBLE_MIN_PX = 1080
    const val FULL_MAX_PX = 2048
    const val FULL_ORIGINAL_MAX_BYTES = 2 * 1024 * 1024

    fun bubblePx(screenWidthPx: Int): Int = maxOf(BUBBLE_MIN_PX, screenWidthPx)

    fun sampleSize(width: Int, height: Int, maxPx: Int): Int {
        var sample = 1
        while (width / sample > maxPx || height / sample > maxPx) {
            sample *= 2
        }
        return sample
    }
}

data class ImagePreviewRequest(
    val bitmap: ImageBitmap,
    val attachment: AttachmentInfo,
    val remoteLoader: suspend (String) -> ByteArray?,
)

fun thumbnailKind(contentType: String?, fileName: String?): ThumbnailKind {
    val type = contentType.orEmpty().lowercase()
    if (type.startsWith("image/")) return ThumbnailKind.IMAGE
    val name = fileName.orEmpty().lowercase()
    return if (listOf(".jpg", ".jpeg", ".png", ".webp", ".gif").any { name.endsWith(it) }) {
        ThumbnailKind.IMAGE
    } else {
        ThumbnailKind.FILE
    }
}

@Composable
fun AttachmentThumbnail(
    attachment: AttachmentInfo?,
    remoteLoader: suspend (String) -> ByteArray?,
    onOpenImage: (ImageBitmap) -> Unit,
    modifier: Modifier = Modifier,
) {
    val kind = thumbnailKind(attachment?.contentType, attachment?.fileName)
    val state = rememberAttachmentBitmapState(attachment, remoteLoader, kind)
    val bitmap = state.bitmap
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = attachment?.fileName,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(56.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { onOpenImage(bitmap!!) }
                .testTag(ConversationDetailTestTags.attachmentThumbnail(attachment?.fileName.orEmpty())),
        )
    } else {
        Text(
            text = if (kind == ThumbnailKind.IMAGE) "\uD83D\uDDBC" else "\uD83D\uDCCE",
            modifier = modifier
                .size(56.dp)
                .testTag(ConversationDetailTestTags.attachmentFallback(attachment?.fileName.orEmpty())),
        )
    }
}

data class AttachmentBitmapState(val bitmap: ImageBitmap?, val loading: Boolean)

@Composable
fun rememberAttachmentBitmapState(
    attachment: AttachmentInfo?,
    remoteLoader: suspend (String) -> ByteArray?,
    kind: ThumbnailKind = thumbnailKind(attachment?.contentType, attachment?.fileName),
    maxPx: Int = ImageDecodeSizes.THUMBNAIL_PX,
): AttachmentBitmapState {
    val context = LocalContext.current
    var bitmap by remember(attachment?.localUri, attachment?.relativePath, maxPx) {
        mutableStateOf<ImageBitmap?>(null)
    }
    var loading by remember(attachment?.localUri, attachment?.relativePath, maxPx) {
        mutableStateOf(kind == ThumbnailKind.IMAGE)
    }
    LaunchedEffect(attachment?.localUri, attachment?.relativePath, kind, maxPx) {
        if (kind != ThumbnailKind.IMAGE) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        bitmap = loadLocal(context, attachment?.localUri, maxPx)
        if (bitmap == null) {
            attachment?.relativePath?.let { path ->
                bitmap = remoteLoader(path)?.let { decodeBytes(it, maxPx) }
            }
        }
        loading = false
    }
    return AttachmentBitmapState(bitmap, loading)
}

@Composable
fun ImageAttachmentBubble(
    entry: ChatEntry,
    attachment: AttachmentInfo,
    fraction: Float?,
    remoteLoader: suspend (String) -> ByteArray?,
    onOpenImage: (ImageBitmap, AttachmentInfo) -> Unit,
    onRetry: () -> Unit,
) {
    val density = LocalDensity.current
    val screenWidthPx = with(density) {
        LocalConfiguration.current.screenWidthDp.dp.roundToPx()
    }
    val state = rememberAttachmentBitmapState(
        attachment = attachment,
        remoteLoader = remoteLoader,
        maxPx = ImageDecodeSizes.bubblePx(screenWidthPx),
    )
    val bitmap = state.bitmap
    val ratio = bitmap?.let { it.width.toFloat() / it.height.toFloat() } ?: (4f / 3f)
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
    ) {
        val width = maxWidth * 0.78f
        Box(
            modifier = Modifier
                .width(width)
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1B1B1B))
                .clickable(enabled = bitmap != null) { bitmap?.let { onOpenImage(it, attachment) } }
                .testTag(ConversationDetailTestTags.imageBubble(entry.id)),
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = attachment.fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(ConversationDetailTestTags.imageBubbleImage(entry.id)),
                )
            } else {
                Text(
                    text = if (state.loading) "Memuat…" else "Gambar tidak tersedia",
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .testTag(ConversationDetailTestTags.imageBubblePlaceholder(entry.id)),
                )
            }
            if (entry.state == EntryState.UPLOADING) {
                LinearProgressIndicator(
                    progress = { fraction ?: 0f },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .testTag(ConversationDetailTestTags.imageBubbleProgress(entry.id)),
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (entry.state) {
                    EntryState.UPLOADED, EntryState.UPLOADED_UNVERIFIED, EntryState.SENT -> {
                        Text(
                            text = "✓ Terkirim",
                            color = Color.White,
                            fontSize = 11.sp,
                            modifier = Modifier.testTag(ConversationDetailTestTags.imageBubbleSent(entry.id)),
                        )
                    }

                    EntryState.FAILED, EntryState.CANCELLED -> {
                        Text(
                            text = "Gagal",
                            color = Color(0xFFFFB4AB),
                            fontSize = 11.sp,
                            modifier = Modifier.testTag(ConversationDetailTestTags.imageBubbleFailed(entry.id)),
                        )
                        TextButton(
                            onClick = onRetry,
                            modifier = Modifier.testTag(ConversationDetailTestTags.imageBubbleRetry(entry.id)),
                        ) { Text("Coba lagi", color = Color.White, fontSize = 11.sp) }
                    }

                    else -> Unit
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = RelativeTime.clockLabel(parseEventInstant(entry.timestamp)),
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 11.sp,
                    modifier = Modifier.testTag(ConversationDetailTestTags.imageBubbleTime(entry.id)),
                )
            }
        }
    }
}

@Composable
fun ImagePreviewDialog(request: ImagePreviewRequest, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var bitmap by remember(request.attachment.localUri, request.attachment.relativePath) {
        mutableStateOf(request.bitmap)
    }
    LaunchedEffect(request.attachment.localUri, request.attachment.relativePath) {
        loadFullImage(context, request.attachment, request.remoteLoader)?.let { bitmap = it }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag(ConversationDetailTestTags.ImagePreview),
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offsetX,
                        translationY = offsetY,
                    )
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            offsetX += pan.x
                            offsetY += pan.y
                        }
                    },
            )
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .testTag(ConversationDetailTestTags.ImagePreviewClose),
            ) {
                Text("Tutup", color = Color.White)
            }
        }
    }
}

private suspend fun loadFullImage(
    context: Context,
    attachment: AttachmentInfo,
    remoteLoader: suspend (String) -> ByteArray?,
): ImageBitmap? {
    val localMax = if (attachment.sizeBytes in 1..ImageDecodeSizes.FULL_ORIGINAL_MAX_BYTES) {
        Int.MAX_VALUE
    } else {
        ImageDecodeSizes.FULL_MAX_PX
    }
    loadLocal(context, attachment.localUri, localMax)?.let { return it }
    val path = attachment.relativePath ?: return null
    val bytes = remoteLoader(path) ?: return null
    val remoteMax = if (bytes.size <= ImageDecodeSizes.FULL_ORIGINAL_MAX_BYTES) {
        Int.MAX_VALUE
    } else {
        ImageDecodeSizes.FULL_MAX_PX
    }
    return decodeBytes(bytes, remoteMax)
}

private suspend fun loadLocal(context: Context, localUri: String?, maxPx: Int): ImageBitmap? {
    if (localUri.isNullOrBlank()) return null
    return withContext(Dispatchers.IO) {
        runCatching {
            decodeStream({
                context.contentResolver.openInputStream(Uri.parse(localUri))
            }, maxPx)
        }.getOrNull()
    }
}

private fun decodeBytes(bytes: ByteArray, maxPx: Int): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val options = BitmapFactory.Options().apply {
        inSampleSize = ImageDecodeSizes.sampleSize(bounds.outWidth, bounds.outHeight, maxPx)
    }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
}.getOrNull()

private fun decodeStream(open: () -> InputStream?, maxPx: Int): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val options = BitmapFactory.Options().apply {
        inSampleSize = ImageDecodeSizes.sampleSize(bounds.outWidth, bounds.outHeight, maxPx)
    }
    return open()?.use { BitmapFactory.decodeStream(it, null, options)?.asImageBitmap() }
}
