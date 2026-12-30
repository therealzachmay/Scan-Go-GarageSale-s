package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ArrowDirection
import com.example.data.model.PosterTemplate
import com.example.data.model.PrintFormat
import com.example.data.model.formatRemainingDuration
import com.example.ui.StudioFormState
import com.example.ui.components.PosterPreviewCard

private val DEFAULT_PAYMENT_OPTIONS = listOf("Cash", "Venmo", "Zelle", "Card", "CashApp")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PosterStudioScreen(
    form: StudioFormState,
    qrBaseUrl: String,
    onUpdateForm: ((StudioFormState) -> StudioFormState) -> Unit,
    onTogglePayment: (String) -> Unit,
    onAddTag: (String) -> Unit,
    onRemoveTag: (String) -> Unit,
    onNewDraft: () -> Unit,
    onSaveDraft: () -> Unit,
    onUnlockClick: () -> Unit,
    onPrintClick: () -> Unit,
    onPreviewQrClick: () -> Unit,
    onPolishWithAi: () -> Unit,
    onOpenCoach: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isUnlocked = form.isUnlocked()
    val qrContent = remember(form.editingSaleCode, form.editingQrToken, qrBaseUrl, isUnlocked) {
        if (isUnlocked) {
            "${qrBaseUrl.trimEnd('/')}/s/${form.editingSaleCode}?t=${form.editingQrToken}"
        } else {
            ""
        }
    }
    val expiryLabel = form.activeSaleSnapshot?.let { snap ->
        if (isUnlocked) {
            "LIVE · ${formatRemainingDuration(snap.remainingMillis())} · Code ${snap.saleCode}"
        } else {
            null
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 840.dp

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.15f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    StudioHeaderRow(isUnlocked = isUnlocked, onNewDraft = onNewDraft, onOpenCoach = onOpenCoach)
                    StudioEditorControls(
                        form = form,
                        isUnlocked = isUnlocked,
                        onUpdateForm = onUpdateForm,
                        onTogglePayment = onTogglePayment,
                        onAddTag = onAddTag,
                        onRemoveTag = onRemoveTag,
                        onSaveDraft = onSaveDraft,
                        onUnlockClick = onUnlockClick,
                        onPrintClick = onPrintClick,
                        onPolishWithAi = onPolishWithAi
                    )
                    Spacer(Modifier.height(24.dp))
                }

                Column(
                    modifier = Modifier
                        .weight(0.85f)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    LegibilityMeterCard(form = form)
                    PosterPreviewCard(
                        title = form.title,
                        address = form.address,
                        dailyHours = form.dailyHours,
                        highlights = form.highlights,
                        template = form.template,
                        arrow = form.arrow,
                        qrContent = qrContent,
                        isUnlocked = isUnlocked,
                        expiryLabel = expiryLabel,
                        modifier = Modifier.widthIn(max = 360.dp)
                    )
                    OutlinedButton(
                        onClick = onPreviewQrClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("preview_qr_page_button")
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_preview_qr))
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                StudioHeaderRow(isUnlocked = isUnlocked, onNewDraft = onNewDraft, onOpenCoach = onOpenCoach)

                // Live Poster Preview Card
                PosterPreviewCard(
                    title = form.title,
                    address = form.address,
                    dailyHours = form.dailyHours,
                    highlights = form.highlights,
                    template = form.template,
                    arrow = form.arrow,
                    qrContent = qrContent,
                    isUnlocked = isUnlocked,
                    expiryLabel = expiryLabel,
                    modifier = Modifier
                        .widthIn(max = 310.dp)
                        .align(Alignment.CenterHorizontally)
                )

                // Preview scan simulator button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    TextButton(
                        onClick = onPreviewQrClick,
                        modifier = Modifier.testTag("preview_qr_page_button")
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Preview What Drivers See")
                    }
                }

                LegibilityMeterCard(form = form)

                StudioEditorControls(
                    form = form,
                    isUnlocked = isUnlocked,
                    onUpdateForm = onUpdateForm,
                    onTogglePayment = onTogglePayment,
                    onAddTag = onAddTag,
                    onRemoveTag = onRemoveTag,
                    onSaveDraft = onSaveDraft,
                    onUnlockClick = onUnlockClick,
                    onPrintClick = onPrintClick,
                    onPolishWithAi = onPolishWithAi
                )

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun StudioHeaderRow(
    isUnlocked: Boolean,
    onNewDraft: () -> Unit,
    onOpenCoach: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (isUnlocked) "Live Poster Studio" else "Poster Studio",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = if (isUnlocked) "3-day pass active · Edit updates scan page live"
                else "Design free · Unlock clean QR PDF for $3.99",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(
                onClick = onOpenCoach,
                modifier = Modifier.testTag("open_ai_coach_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Psychology,
                    contentDescription = "Open AI Sale Strategy Coach",
                    tint = MaterialTheme.colorScheme.tertiary
                )
            }
            IconButton(
                onClick = onNewDraft,
                modifier = Modifier.testTag("new_poster_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.NoteAdd,
                    contentDescription = "Start new blank poster draft",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}

@Composable
private fun LegibilityMeterCard(form: StudioFormState) {
    val legibility = form.legibility
    val barColor = when {
        legibility.score >= 90 -> MaterialTheme.colorScheme.secondary
        legibility.score >= 72 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (legibility.score >= 90) Icons.Filled.CheckCircle else Icons.Filled.Visibility,
                        contentDescription = null,
                        tint = barColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Street Legibility · ${legibility.label}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "${legibility.score}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = barColor
                )
            }
            LinearProgressIndicator(
                progress = { legibility.score / 100f },
                color = barColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(99.dp))
            )
            Text(
                text = legibility.tip,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioEditorControls(
    form: StudioFormState,
    isUnlocked: Boolean,
    onUpdateForm: ((StudioFormState) -> StudioFormState) -> Unit,
    onTogglePayment: (String) -> Unit,
    onAddTag: (String) -> Unit,
    onRemoveTag: (String) -> Unit,
    onSaveDraft: () -> Unit,
    onUnlockClick: () -> Unit,
    onPrintClick: () -> Unit,
    onPolishWithAi: () -> Unit
) {
    var newTagText by remember { mutableStateOf("") }

    // 1. Template Picker Carousel
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "1. Poster Template",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PosterTemplate.entries.forEach { tpl ->
                val selected = form.template == tpl
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .width(126.dp)
                        .clickable { onUpdateForm { it.copy(template = tpl) } }
                        .testTag("template_${tpl.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(tpl.backgroundColor)
                            )
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(tpl.accentBandColor)
                            )
                        }
                        Text(
                            text = tpl.displayName,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = tpl.tagline,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    // 2. Sale Details Card
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "2. Sale Details",
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedButton(
                    onClick = onPolishWithAi,
                    enabled = !form.isPolishing,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("ai_polish_button")
                ) {
                    if (form.isPolishing) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_polish_headline), style = MaterialTheme.typography.labelMedium)
                }
            }

            OutlinedTextField(
                value = form.title,
                onValueChange = { v -> onUpdateForm { it.copy(title = v.take(80)) } },
                label = { Text("Big Poster Headline (3–5 words best)") },
                placeholder = { Text("MOVING SALE") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("headline_input")
            )

            OutlinedTextField(
                value = form.address,
                onValueChange = { v -> onUpdateForm { it.copy(address = v.take(180)) } },
                label = { Text("Street Address (used for instant GPS)") },
                placeholder = { Text("742 Evergreen Terrace, Springfield") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("address_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = form.cityZip,
                    onValueChange = { v -> onUpdateForm { it.copy(cityZip = v.take(60)) } },
                    label = { Text("City / ZIP") },
                    placeholder = { Text("97477") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.42f)
                        .testTag("city_zip_input")
                )
                OutlinedTextField(
                    value = form.dailyHours,
                    onValueChange = { v -> onUpdateForm { it.copy(dailyHours = v.take(80)) } },
                    label = { Text("Days & Hours") },
                    placeholder = { Text("Fri–Sun · 8AM–3PM") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.58f)
                        .testTag("hours_input")
                )
            }

            OutlinedTextField(
                value = form.parkingNote,
                onValueChange = { v -> onUpdateForm { it.copy(parkingNote = v.take(200)) } },
                label = { Text("Parking / Arrival Note (shown after QR scan)") },
                placeholder = { Text("Park along Oak St · Enter driveway") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("parking_input")
            )
        }
    }

    // 3. Arrow, Highlights & Payments Card
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = "3. Arrow, Items & Payments", style = MaterialTheme.typography.titleMedium)

            Text(text = "Directional Arrow for Street Posts", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ArrowDirection.entries.forEach { dir ->
                    FilterChip(
                        selected = form.arrow == dir,
                        onClick = { onUpdateForm { it.copy(arrow = dir) } },
                        label = { Text(if (dir.symbol.isNotBlank()) "${dir.symbol} ${dir.label}" else dir.label) },
                        modifier = Modifier.testTag("arrow_${dir.name.lowercase()}")
                    )
                }
            }

            Text(text = "Featured Items (shown on poster & scan page)", style = MaterialTheme.typography.labelLarge)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = newTagText,
                    onValueChange = { newTagText = it.take(30) },
                    placeholder = { Text("Add item (e.g. Power Tools)") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("highlight_input")
                )
                Button(
                    onClick = {
                        onAddTag(newTagText)
                        newTagText = ""
                    },
                    enabled = newTagText.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("add_highlight_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add item tag")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                form.highlights.forEach { tag ->
                    InputChip(
                        selected = false,
                        onClick = { onRemoveTag(tag) },
                        label = { Text(tag) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Remove $tag",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }

            Text(text = "Accepted Payments", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DEFAULT_PAYMENT_OPTIONS.forEach { method ->
                    FilterChip(
                        selected = form.paymentMethods.contains(method),
                        onClick = { onTogglePayment(method) },
                        label = { Text(method) }
                    )
                }
            }

            Text(text = "Print Format", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PrintFormat.entries.forEach { fmt ->
                    FilterChip(
                        selected = form.printFormat == fmt,
                        onClick = { onUpdateForm { it.copy(printFormat = fmt) } },
                        label = { Text("${fmt.label} (${fmt.dimensionsLabel})") }
                    )
                }
            }
        }
    }

    // 4. Primary Action Dock (Save Draft / Unlock $3.99 / Print & Share)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AnimatedVisibility(visible = isUnlocked) {
            Button(
                onClick = onPrintClick,
                enabled = !form.isPrinting,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("print_unlocked_button")
            ) {
                Icon(Icons.Filled.Print, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Print & Export Clean QR PDF",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (!isUnlocked) {
            Button(
                onClick = onUnlockClick,
                enabled = !form.isSaving,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("unlock_pass_button")
            ) {
                if (form.isSaving) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Icon(Icons.Filled.LockOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_unlock_pass),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onSaveDraft,
                enabled = !form.isSaving,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("save_draft_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isUnlocked) "Save Updates" else stringResource(R.string.action_save_draft))
            }

            OutlinedButton(
                onClick = onPrintClick,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("open_print_sheet_button")
            ) {
                Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isUnlocked) "Print Options" else "Preview PDF")
            }
        }
    }
}
