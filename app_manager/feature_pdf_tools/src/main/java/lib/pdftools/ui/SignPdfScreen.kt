package lib.pdftools.ui

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.AlertDialog
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppButton
import lib.compose.ui.views.AppTextButton
import lib.pdftools.R
import lib.pdftools.sign.FoundSignature
import lib.pdftools.sign.SignatureBox
import java.text.DateFormat
import kotlin.math.roundToInt

/** Dark blue, like a pen's, on any page. */
private val INK = Color(0xFF0D2A6B)

@Composable
internal fun SignPdfScreen(viewModel: SignPdfViewModel, onChoose: () -> Unit, onChooseCertificate: () -> Unit, onSave: () -> Unit, onOpen: (Uri) -> Unit) {
    val state by viewModel.state.collectAsState()

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (state.drawing) {
            SignaturePad(
                isFirst = state.signature == null,
                onCancel = viewModel::cancelDrawing,
                onDone = { strokes, size -> viewModel.saveSignature(strokes, size.width, size.height, INK.toArgb()) }
            )
        } else {
            Pages(state, viewModel, onChoose, onChooseCertificate, onSave, onOpen)
        }
    }
    if (state.asksPassword) CertificatePassword(state.wrongPassword, state.working, viewModel::givePassword, viewModel::forgetCertificate)
}

@Composable
private fun ColumnScope.Pages(state: SignState, viewModel: SignPdfViewModel, onChoose: () -> Unit, onChooseCertificate: () -> Unit, onSave: () -> Unit, onOpen: (Uri) -> Unit) {
    if (state.pages.isEmpty()) {
        Text(stringResource(R.string.pdf_sign_description), style = MaterialTheme.typography.body2, color = MaterialTheme.colors.colorTextSecondary)
    }
    Row {
        AppTextButton(title = R.string.pdf_choose, enabled = !state.working, onClick = onChoose)
        AppTextButton(title = if (state.signature == null) R.string.pdf_sign_draw_one else R.string.pdf_sign_redraw, enabled = !state.working, onClick = viewModel::redraw)
    }
    CertificateRow(state, onChooseCertificate, viewModel::forgetCertificate)
    if (state.working) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    state.error?.let { Text(stringResource(it), color = MaterialTheme.colors.error) }
    if (state.found.isNotEmpty()) FoundSignatures(state)
    val picture = state.picture
    val box = state.box
    val signature = state.signature
    if (picture != null && box != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppTextButton(title = R.string.pdf_sign_previous, enabled = state.page > 0 && !state.working) { viewModel.go(state.page - 1) }
            Text(stringResource(R.string.pdf_sign_page, state.page + 1, state.pages.size), modifier = Modifier.weight(1f), style = MaterialTheme.typography.body2)
            AppTextButton(title = R.string.pdf_sign_next, enabled = state.page < state.pages.lastIndex && !state.working) { viewModel.go(state.page + 1) }
        }
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            // The page as big as it fits, its shape kept
            val shape = picture.width.toFloat() / picture.height
            val width = if (maxWidth / maxHeight > shape) maxHeight * shape else maxWidth
            val height = width / shape
            val pageImage = remember(picture) { picture.asImageBitmap() }
            val signatureImage = remember(signature) { signature?.asImageBitmap() }
            val lines = remember(state.certificate) { state.certificate?.let { viewModel.lines(it) }.orEmpty() }
            var pageSize by remember { mutableStateOf(IntSize.Zero) }
            val currentBox by rememberUpdatedState(box)
            Box(modifier = Modifier.size(width, height).onSizeChanged { pageSize = it }) {
                Image(pageImage, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                val density = LocalDensity.current
                // Those already put on this page
                state.signed.filter { it.page == state.page }.forEach { signed ->
                    SignatureAt(signed.box, pageSize, density, Modifier.alpha(0.6f)) { Look(signatureImage, lines) }
                }
                SignatureAt(
                    box, pageSize, density,
                    Modifier
                        .border(1.dp, MaterialTheme.colors.primary)
                        .pointerInput(pageSize) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                if (pageSize.width > 0 && pageSize.height > 0) {
                                    viewModel.move(currentBox.moved(drag.x / pageSize.width, drag.y / pageSize.height))
                                }
                            }
                        }
                ) { Look(signatureImage, lines) }
                // Drag to make it bigger or smaller
                val handle = 24.dp
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                ((box.left + box.width) * pageSize.width).roundToInt() - handle.roundToPx() / 2,
                                ((box.top + box.height) * pageSize.height).roundToInt() - handle.roundToPx() / 2
                            )
                        }
                        .size(handle)
                        .background(MaterialTheme.colors.primary, CircleShape)
                        .pointerInput(pageSize) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                if (pageSize.width > 0) viewModel.move(currentBox.resized(drag.x / pageSize.width))
                            }
                        }
                )
            }
        }
        Text(stringResource(R.string.pdf_sign_hint), style = MaterialTheme.typography.caption, color = MaterialTheme.colors.colorTextSecondary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppTextButton(title = R.string.pdf_sign_place, enabled = !state.working && (signature != null || state.certificate != null), onClick = viewModel::place)
            if (state.signed.isNotEmpty()) AppTextButton(title = R.string.pdf_sign_remove, enabled = !state.working, onClick = viewModel::removeLast)
        }
        Text(
            stringResource(if (state.signed.isEmpty() && state.certificate != null) R.string.pdf_certificate_unseen else R.string.pdf_sign_count, state.signed.size),
            style = MaterialTheme.typography.body2
        )
        val saved = state.saved
        if (saved != null && !state.working) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.pdf_saved), modifier = Modifier.weight(1f), color = MaterialTheme.colors.primary)
                AppTextButton(title = R.string.pdf_open) { onOpen(saved) }
            }
        }
        AppButton(
            modifier = Modifier.align(Alignment.CenterHorizontally),
            titleResId = if (state.certificate == null) R.string.pdf_sign_save else R.string.pdf_certificate_save,
            enabled = (state.signed.isNotEmpty() || state.certificate != null) && !(state.certificate != null && state.isLocked) && !state.working,
            onClick = onSave
        )
    }
}

// The drawn signature as it goes on the page, with the certificate's lines below it
@Composable
private fun Look(signature: ImageBitmap?, lines: List<String>) = Column(modifier = Modifier.fillMaxSize()) {
    if (signature != null) {
        Image(
            signature, contentDescription = null, contentScale = if (lines.isEmpty()) ContentScale.FillBounds else ContentScale.Fit,
            alignment = Alignment.TopStart, modifier = Modifier.weight(1f).fillMaxWidth()
        )
    }
    lines.forEach { Text(it, color = Color.Black, fontSize = 7.sp, lineHeight = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
private fun CertificateRow(state: SignState, onChoose: () -> Unit, onForget: () -> Unit) {
    val certificate = state.certificate
    if (certificate == null) return AppTextButton(title = R.string.pdf_certificate_choose, enabled = !state.working, onClick = onChoose)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Text(stringResource(R.string.pdf_certificate_of, certificate.name), style = MaterialTheme.typography.body2)
            Text(
                stringResource(
                    if (certificate.isSelfSigned) R.string.pdf_certificate_self else R.string.pdf_certificate_by,
                    DateFormat.getDateInstance(DateFormat.MEDIUM).format(certificate.validUntil), certificate.issuer
                ),
                style = MaterialTheme.typography.caption, color = MaterialTheme.colors.colorTextSecondary
            )
        }
        AppTextButton(title = R.string.pdf_certificate_remove, enabled = !state.working, onClick = onForget)
    }
    if (state.isLocked) Text(stringResource(R.string.pdf_certificate_locked), color = MaterialTheme.colors.error, style = MaterialTheme.typography.body2)
}

// The signatures with certificates that the PDF came with
@Composable
private fun FoundSignatures(state: SignState) = Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
    state.found.forEach { found ->
        val isGood = found.state == FoundSignature.State.UNCHANGED || found.state == FoundSignature.State.ADDED_TO
        Text(
            stringResource(R.string.pdf_found_signed_by, found.name) + ". " + stringResource(
                when (found.state) {
                    FoundSignature.State.UNCHANGED -> R.string.pdf_found_unchanged
                    FoundSignature.State.ADDED_TO -> R.string.pdf_found_added
                    FoundSignature.State.BROKEN -> R.string.pdf_found_broken
                    FoundSignature.State.UNKNOWN -> R.string.pdf_found_unknown
                }
            ),
            style = MaterialTheme.typography.body2,
            color = if (isGood) MaterialTheme.colors.primary else MaterialTheme.colors.error
        )
    }
    // Drawing on it changes what the others signed
    if (state.certificate == null) {
        Text(stringResource(R.string.pdf_found_warning), style = MaterialTheme.typography.caption, color = MaterialTheme.colors.colorTextSecondary)
    }
}

@Composable
private fun CertificatePassword(isWrong: Boolean, isWorking: Boolean, onGive: (String) -> Unit, onCancel: () -> Unit) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.pdf_certificate_password)) },
        text = {
            Column {
                Text(stringResource(R.string.pdf_certificate_password_hint), style = MaterialTheme.typography.body2)
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    isError = isWrong,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onGive(password) }),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                if (isWrong) Text(stringResource(R.string.pdf_certificate_wrong), color = MaterialTheme.colors.error, style = MaterialTheme.typography.caption)
            }
        },
        confirmButton = { AppTextButton(title = R.string.pdf_certificate_use, enabled = !isWorking) { onGive(password) } },
        dismissButton = { AppTextButton(title = R.string.pdf_sign_cancel, onClick = onCancel) }
    )
}

@Composable
private fun SignatureAt(
    box: SignatureBox,
    page: IntSize,
    density: androidx.compose.ui.unit.Density,
    modifier: Modifier,
    content: @Composable () -> Unit
) {
    with(density) {
        Box(
            modifier = Modifier
                .offset { IntOffset((box.left * page.width).roundToInt(), (box.top * page.height).roundToInt()) }
                .size((box.width * page.width).toDp(), (box.height * page.height).toDp())
                .then(modifier)
        ) { content() }
    }
}

/** A white pad to draw the signature with a finger. */
@Composable
private fun SignaturePad(isFirst: Boolean, onCancel: () -> Unit, onDone: (List<List<Pair<Float, Float>>>, IntSize) -> Unit) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var size by remember { mutableStateOf(IntSize.Zero) }

    Text(stringResource(R.string.pdf_sign_draw), style = MaterialTheme.typography.body2, color = MaterialTheme.colors.colorTextSecondary)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .height(220.dp)
            .background(Color.White)
            .border(1.dp, MaterialTheme.colors.primary)
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { strokes.add(listOf(it)) },
                    onDrag = { change, _ ->
                        change.consume()
                        if (strokes.isNotEmpty()) strokes[strokes.lastIndex] = strokes.last() + change.position
                    }
                )
            }
    ) {
        strokes.forEach { stroke ->
            if (stroke.isEmpty()) return@forEach
            val path = Path().apply {
                moveTo(stroke[0].x, stroke[0].y)
                stroke.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(path, INK, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppTextButton(title = R.string.pdf_sign_clear, enabled = strokes.isNotEmpty()) { strokes.clear() }
        AppTextButton(title = if (isFirst) R.string.pdf_sign_undrawn else R.string.pdf_sign_cancel, onClick = onCancel)
        AppButton(modifier = Modifier.padding(start = 8.dp), titleResId = R.string.pdf_sign_keep, enabled = strokes.isNotEmpty()) {
            onDone(strokes.map { stroke -> stroke.map { it.x to it.y } }, size)
        }
    }
}
