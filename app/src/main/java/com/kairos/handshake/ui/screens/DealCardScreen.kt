package com.kairos.handshake.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.material3.SuggestionChip
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import com.kairos.handshake.camera.PhotoCamera
import com.kairos.handshake.camera.PhotoPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kairos.handshake.AppContainer
import com.kairos.handshake.R
import com.kairos.handshake.data.DealStatus
import com.kairos.handshake.deal.CardStatus
import com.kairos.handshake.link.DealWire
import com.kairos.handshake.ui.theme.DoneGreen
import com.kairos.handshake.ui.theme.Ink
import com.kairos.handshake.ui.theme.Saffron
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId

/** What the card shows, from a live card (before signing) or a stored deal (after). */
private enum class View { TO_WHOM, OPEN, WAITING, NOT_SENT, DECLINED, SIGNED, DONE }

@Composable
fun DealCardScreen(container: AppContainer, dealId: String, onDone: () -> Unit) {
    val cards by container.deals.cards.collectAsStateWithLifecycle()
    val stored by remember(dealId) { container.database.deals().observe(dealId) }.collectAsStateWithLifecycle(null)
    val tableState by container.table.state.collectAsStateWithLifecycle()
    val card = cards.firstOrNull { it.deal.id == dealId }
    val me = container.identity.deviceId

    val deal: DealWire = stored?.let { DealWire(it.id, it.ownerId, it.receiverId, it.item, it.dueIso, it.createdAt, it.sourceText, it.photoSha256) }
        ?: card?.deal
        ?: run {
            ScreenScaffold(title = stringResource(R.string.screen_deal_card)) {
                Text(stringResource(R.string.deal_gone), style = MaterialTheme.typography.bodyLarge)
                SecondaryAction(stringResource(R.string.action_back), onDone)
            }
            return
        }
    val view = when {
        stored?.status == DealStatus.DONE -> View.DONE
        stored != null -> View.SIGNED
        card == null -> View.DECLINED
        card.status == CardStatus.NEEDS_RECEIVER -> View.TO_WHOM
        card.status == CardStatus.NOT_SENT -> View.NOT_SENT
        card.status == CardStatus.DECLINED -> View.DECLINED
        card.status == CardStatus.SIGNED -> View.SIGNED
        card.mySig != null -> View.WAITING
        else -> View.OPEN
    }
    val peerId = if (deal.ownerId == me) deal.receiverId else deal.ownerId
    val peerName = if (peerId.isEmpty()) "" else container.nameOf(peerId)
    val ownerName = if (deal.ownerId == me) stringResource(R.string.deal_you) else container.nameOf(deal.ownerId)
    val receiverName = when {
        deal.receiverId.isEmpty() -> ""
        deal.receiverId == me -> stringResource(R.string.deal_you_lower)
        else -> container.nameOf(deal.receiverId)
    }
    var fixing by rememberSaveable(dealId) { mutableStateOf(false) }
    var capturing by rememberSaveable(dealId) { mutableStateOf(false) }
    var labelling by remember(dealId) { mutableStateOf(false) }
    var cameraDenied by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val uiScope = rememberCoroutineScope()
    val photoCamera = remember { PhotoCamera() }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        cameraDenied = !granted
        capturing = granted
    }
    val labels = card?.photoLabels ?: stored?.photoLabels?.split(com.kairos.handshake.deal.DealEngine.LABEL_SEPARATOR).orEmpty()
    val canPhoto = view == View.OPEN || view == View.WAITING || view == View.TO_WHOM

    fun startPhoto() {
        if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) capturing = true
        else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    fun takePhoto() {
        photoCamera.take(context, onError = { capturing = false }, onPhoto = { bitmap ->
            capturing = false
            labelling = true
            uiScope.launch {
                // The photo is shrunk, stored by its SHA-256 and labelled on this phone.
                val (sha, found) = withContext(Dispatchers.Default) {
                    val small = PhotoCamera.shrink(bitmap)
                    container.photos.save(PhotoCamera.jpeg(small)) to container.labeler.label(small)
                }
                container.deals.attachPhoto(dealId, sha, found)
                labelling = false
            }
        })
    }

    ScreenScaffold(title = stringResource(R.string.screen_deal_card)) {
        if (capturing) {
            PhotoPreview(photoCamera, Modifier.fillMaxWidth().height(PREVIEW_HEIGHT.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = { capturing = false }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(onClick = ::takePhoto, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.deal_photo_take))
                }
            }
            return@ScreenScaffold
        }
        HeroCard(deal, ownerName, receiverName, view)
        PhotoBlock(container, deal, labels, peerName)
        if (labelling) Text(stringResource(R.string.deal_photo_labelling), style = MaterialTheme.typography.bodyMedium)
        if (cameraDenied) Text(stringResource(R.string.deal_photo_camera_needed), color = MaterialTheme.colorScheme.error)
        if (canPhoto && !fixing && !labelling) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = ::startPhoto, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(if (deal.photoSha256 == null) R.string.deal_photo_add else R.string.deal_photo_retake))
                }
                if (deal.photoSha256 != null) {
                    TextButton(
                        onClick = { container.deals.attachPhoto(dealId, null, emptyList()) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.deal_photo_remove)) }
                }
            }
        }
        when (view) {
            View.TO_WHOM -> {
                Text(stringResource(R.string.deal_to_whom), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                val others = tableState.roster.filter { it.id != me }
                if (others.isEmpty()) Text(stringResource(R.string.deal_to_whom_empty), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    others.forEach { m ->
                        FilterChip(
                            selected = false,
                            onClick = { container.deals.chooseReceiver(dealId, m.id) },
                            label = { Text(m.name) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                TextButton(onClick = { container.deals.dismiss(dealId); onDone() }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.deal_discard))
                }
            }
            View.OPEN, View.WAITING -> {
                if (fixing) {
                    FixEditor(deal) { item, dueIso, clock ->
                        container.deals.fix(dealId, item, dueIso, clock)
                        fixing = false
                    }
                } else {
                    if (view == View.WAITING) {
                        Text(stringResource(R.string.deal_waiting, peerName), style = MaterialTheme.typography.bodyLarge)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TextButton(
                            onClick = { container.deals.no(dealId) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.action_no)) }
                        OutlinedButton(
                            onClick = { fixing = true },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.action_fix)) }
                        Button(
                            onClick = { container.deals.yes(dealId) },
                            enabled = view == View.OPEN,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.action_yes)) }
                    }
                }
            }
            View.NOT_SENT -> {
                Text(stringResource(R.string.deal_not_sent, peerName), style = MaterialTheme.typography.bodyLarge)
                SecondaryAction(stringResource(R.string.deal_discard)) { container.deals.dismiss(dealId); onDone() }
            }
            View.DECLINED -> {
                Text(stringResource(R.string.deal_declined), style = MaterialTheme.typography.bodyLarge)
                SecondaryAction(stringResource(R.string.action_back)) { container.deals.dismiss(dealId); onDone() }
            }
            View.SIGNED, View.DONE -> {
                if (view == View.SIGNED && deal.receiverId == me) {
                    PrimaryAction(stringResource(R.string.deal_mark_done)) { container.deals.markDone(dealId) }
                }
                if (view == View.SIGNED && deal.dueIso != null) {
                    SecondaryAction(stringResource(R.string.deal_add_calendar)) {
                        addToCalendar(context, deal, ownerName, peerName)
                    }
                }
                TextButton(onClick = { container.deals.dismiss(dealId); onDone() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_back))
                }
            }
        }
    }
}

@Composable
private fun HeroCard(deal: DealWire, ownerName: String, receiverName: String, view: View) {
    // The only motion in the app: the card rises in as the DEAL haptic plays.
    val rise = remember(deal.id) { Animatable(0f) }
    LaunchedEffect(deal.id) { rise.animateTo(1f, tween(ARRIVE_MS)) }
    val done = view == View.DONE
    Card(
        modifier = Modifier.fillMaxWidth().graphicsLayer {
            alpha = rise.value
            translationY = (1f - rise.value) * RISE_PX
        },
        colors = CardDefaults.cardColors(containerColor = if (done) DoneGreen else Saffron, contentColor = Ink),
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (receiverName.isEmpty()) stringResource(R.string.deal_will, ownerName)
                else stringResource(R.string.deal_will_for, ownerName, receiverName),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(deal.item, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            Text(dueText(deal.dueIso), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.deal_heard, deal.sourceText),
                style = MaterialTheme.typography.bodySmall,
            )
            when (view) {
                View.SIGNED -> Text(stringResource(R.string.deal_signed_both), style = MaterialTheme.typography.labelLarge)
                View.DONE -> Text(stringResource(R.string.deal_done), style = MaterialTheme.typography.labelLarge)
                else -> Unit
            }
        }
    }
}

/** The attached photo (if this phone took it) and its labels. Its SHA-256 is in the signed bytes. */
@Composable
private fun PhotoBlock(container: AppContainer, deal: DealWire, labels: List<String>, peerName: String) {
    val sha = deal.photoSha256 ?: return
    val description = stringResource(R.string.deal_photo_description, labels.joinToString(", ").ifEmpty { deal.item })
    val image by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, sha) {
        value = withContext(Dispatchers.IO) {
            container.photos.get(sha)?.let { file ->
                BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = THUMB_SAMPLE })?.asImageBitmap()
            }
        }
    }
    image?.let {
        Image(
            bitmap = it,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(THUMB_HEIGHT.dp).semantics { contentDescription = description },
        )
    } ?: Text(stringResource(R.string.deal_photo_other_phone, peerName), style = MaterialTheme.typography.bodyMedium)
    if (labels.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            labels.forEach { label -> SuggestionChip(onClick = {}, enabled = false, label = { Text(label) }) }
        }
    }
}

@Composable
private fun FixEditor(deal: DealWire, onSave: (String, String?, Boolean) -> Unit) {
    var item by rememberSaveable { mutableStateOf(deal.item) }
    var due by rememberSaveable { mutableStateOf(deal.dueIso) }
    val zone = ZoneId.systemDefault()
    fun day(offset: Long) = LocalDate.now(zone).plusDays(offset).atTime(LocalTime.of(END_OF_DAY, 0)).atZone(zone).toOffsetDateTime().toString()
    val today = day(0)
    val tomorrow = day(1)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = item,
            onValueChange = { item = it.take(MAX_ITEM) },
            label = { Text(stringResource(R.string.deal_fix_item)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                stringResource(R.string.deal_due_today) to today,
                stringResource(R.string.deal_due_tomorrow) to tomorrow,
                stringResource(R.string.deal_due_none) to null,
            ).forEach { (label, value) ->
                FilterChip(selected = due == value, onClick = { due = value }, label = { Text(label) }, modifier = Modifier.heightIn(min = 48.dp))
            }
        }
        PrimaryAction(stringResource(R.string.deal_fix_save), enabled = item.isNotBlank()) {
            onSave(item, due, hasClock(due))
        }
    }
}

/** A due time other than the end-of-day default has a clock time (as [com.kairos.handshake.extract.DateParser]). */
fun hasClock(dueIso: String?): Boolean =
    dueIso?.let { runCatching { OffsetDateTime.parse(it).toLocalTime() != LocalTime.of(END_OF_DAY, 0) }.getOrNull() } ?: false

/** "Tomorrow, 9:00 am", "Fri 20 Dec" or "No date". */
@Composable
fun dueText(dueIso: String?): String {
    val at = dueIso?.let { runCatching { OffsetDateTime.parse(it).atZoneSameInstant(ZoneId.systemDefault()) }.getOrNull() }
        ?: return stringResource(R.string.deal_due_none)
    val days = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), at.toLocalDate())
    val dayText = when (days) {
        0L -> stringResource(R.string.deal_due_today)
        1L -> stringResource(R.string.deal_due_tomorrow)
        else -> at.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM"))
    }
    val clock = hasClock(dueIso)
    return if (clock) stringResource(R.string.deal_due_at, dayText, at.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))) else dayText
}

/** The phone's calendar app saves it: no permission, no account. */
private fun addToCalendar(context: Context, deal: DealWire, ownerName: String, peerName: String) {
    val at = runCatching { OffsetDateTime.parse(deal.dueIso) }.getOrNull() ?: return
    val start = at.toInstant().toEpochMilli()
    val allDay = !hasClock(deal.dueIso)
    val intent = Intent(Intent.ACTION_INSERT)
        .setData(CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.Events.TITLE, context.getString(R.string.calendar_title, ownerName, deal.item))
        .putExtra(CalendarContract.Events.DESCRIPTION, context.getString(R.string.calendar_body, peerName, deal.sourceText))
        .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, allDay)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + CALENDAR_LENGTH_MS)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        android.widget.Toast.makeText(context, R.string.calendar_missing, android.widget.Toast.LENGTH_LONG).show()
    }
}

private const val ARRIVE_MS = 280
private const val PREVIEW_HEIGHT = 360
private const val THUMB_HEIGHT = 160
private const val THUMB_SAMPLE = 2
private const val RISE_PX = 48f
private const val END_OF_DAY = 21
private const val MAX_ITEM = 120
private const val CALENDAR_LENGTH_MS = 30 * 60 * 1000L
