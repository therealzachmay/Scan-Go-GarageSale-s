package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.GarageSale
import com.example.data.model.SaleStatus
import com.example.data.model.formatRemainingDuration
import com.example.ui.UiState
import com.example.util.MapsLauncher

private enum class SalesFilter(val label: String) {
    ALL("All"),
    ACTIVE("Live"),
    DRAFTS("Drafts"),
    EXPIRED("Expired")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MySalesScreen(
    state: UiState<List<GarageSale>>,
    qrBaseUrl: String,
    isDeletingAccount: Boolean,
    onCreateNew: () -> Unit,
    onEditSale: (GarageSale) -> Unit,
    onPrintSale: (GarageSale) -> Unit,
    onPreviewQr: (GarageSale) -> Unit,
    onTogglePause: (GarageSale) -> Unit,
    onRenewOrUnlock: (GarageSale) -> Unit,
    onDeleteSale: (GarageSale) -> Unit,
    onRestorePurchases: () -> Unit,
    onDeleteAccount: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var filter by remember { mutableStateOf(SalesFilter.ALL) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val privacyPolicyUrl = stringResource(R.string.privacy_policy_url)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("My Sales", style = MaterialTheme.typography.headlineLarge)
                Text(
                    "Manage live 3-day passes, rain-out pauses & renewals",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onSignOut,
                enabled = !isDeletingAccount,
                modifier = Modifier.testTag("sign_out_button")
            ) {
                Text("Sign Out", style = MaterialTheme.typography.labelMedium)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SalesFilter.entries.forEach { option ->
                FilterChip(
                    selected = filter == option,
                    onClick = { filter = option },
                    label = { Text(option.label) },
                    modifier = Modifier.testTag("sales_filter_${option.name.lowercase()}")
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (state) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                is UiState.Success -> {
                    val filtered = remember(state.data, filter) {
                        val now = System.currentTimeMillis()
                        state.data.filter { sale ->
                            val eff = sale.effectiveStatus(now)
                            when (filter) {
                                SalesFilter.ALL -> true
                                SalesFilter.ACTIVE -> eff == SaleStatus.ACTIVE || eff == SaleStatus.PAUSED
                                SalesFilter.DRAFTS -> eff == SaleStatus.DRAFT
                                SalesFilter.EXPIRED -> eff == SaleStatus.EXPIRED
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        EmptySalesCard(onCreateNew = onCreateNew)
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            items(filtered, key = { it.id.ifBlank { it.saleCode } }) { sale ->
                                SaleStatusCard(
                                    sale = sale,
                                    onEdit = { onEditSale(sale) },
                                    onPrint = { onPrintSale(sale) },
                                    onPreviewQr = { onPreviewQr(sale) },
                                    onShare = {
                                        MapsLauncher.shareSaleLink(
                                            context = context,
                                            title = sale.title,
                                            url = sale.buildQrUrl(qrBaseUrl)
                                        )
                                    },
                                    onTogglePause = { onTogglePause(sale) },
                                    onRenewOrUnlock = { onRenewOrUnlock(sale) },
                                    onDelete = { onDeleteSale(sale) }
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalArrangement = Arrangement.Center
        ) {
            TextButton(
                onClick = onRestorePurchases,
                enabled = !isDeletingAccount,
                modifier = Modifier.testTag("my_sales_restore_purchases_button")
            ) {
                Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.action_restore_purchases), style = MaterialTheme.typography.labelMedium)
            }
            TextButton(
                onClick = { MapsLauncher.openExternalUrl(context, privacyPolicyUrl) },
                modifier = Modifier.testTag("my_sales_privacy_policy_button")
            ) {
                Text(
                    text = stringResource(R.string.action_privacy_policy),
                    style = MaterialTheme.typography.labelMedium,
                    textDecoration = TextDecoration.Underline,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = { showDeleteAccountDialog = true },
                enabled = !isDeletingAccount,
                modifier = Modifier.testTag("my_sales_delete_account_button")
            ) {
                Icon(
                    Icons.Filled.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.action_delete_account),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { if (!isDeletingAccount) showDeleteAccountDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Delete Account & All Data?") },
            text = {
                Text(
                    "This permanently deletes your saved drafts, purchase history, active QR poster pages, and Google sign-in account inside this app. Any printed QR signs will stop working immediately."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccount()
                    },
                    enabled = !isDeletingAccount,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_account_button")
                ) {
                    if (isDeletingAccount) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onError,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text("Delete Permanently")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteAccountDialog = false },
                    enabled = !isDeletingAccount
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun EmptySalesCard(onCreateNew: () -> Unit) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_sales_1798335400751)
    } else {
        null
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AsyncImage(
            model = R.drawable.img_empty_sales_1798335400751,
            contentDescription = "Stack of printable garage sale posters with QR code and GPS pin",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .widthIn(max = 260.dp)
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(20.dp))
        )
        Text(
            text = "No garage sale posters here yet",
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Design your first curbside poster for free. Only pay $3.99 when you're ready to activate the 3-day QR code and print.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp)
        )
        Button(
            onClick = onCreateNew,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .height(50.dp)
                .testTag("empty_create_poster_button")
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Create First Poster")
        }
    }
}

@Composable
private fun SaleStatusCard(
    sale: GarageSale,
    onEdit: () -> Unit,
    onPrint: () -> Unit,
    onPreviewQr: () -> Unit,
    onShare: () -> Unit,
    onTogglePause: () -> Unit,
    onRenewOrUnlock: () -> Unit,
    onDelete: () -> Unit
) {
    val eff = sale.effectiveStatus()
    val badgeBg = when (eff) {
        SaleStatus.ACTIVE -> MaterialTheme.colorScheme.secondaryContainer
        SaleStatus.PAUSED -> MaterialTheme.colorScheme.primaryContainer
        SaleStatus.EXPIRED -> MaterialTheme.colorScheme.errorContainer
        SaleStatus.DRAFT -> MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeFg = when (eff) {
        SaleStatus.ACTIVE -> MaterialTheme.colorScheme.onSecondaryContainer
        SaleStatus.PAUSED -> MaterialTheme.colorScheme.onPrimaryContainer
        SaleStatus.EXPIRED -> MaterialTheme.colorScheme.onErrorContainer
        SaleStatus.DRAFT -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusText = when (eff) {
        SaleStatus.ACTIVE -> "LIVE · ${formatRemainingDuration(sale.remainingMillis())}"
        SaleStatus.PAUSED -> "PAUSED (RAIN-OUT)"
        SaleStatus.EXPIRED -> "QR EXPIRED"
        SaleStatus.DRAFT -> "DRAFT"
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(99.dp), color = badgeBg) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                Text(
                    text = if (eff != SaleStatus.DRAFT) "${sale.scanCount} scans" else sale.template().displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = sale.title.ifBlank { "GARAGE SALE" },
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = sale.address,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${sale.dailyHours} · Code ${sale.saleCode}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Contextual primary action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (eff) {
                    SaleStatus.ACTIVE, SaleStatus.PAUSED -> {
                        Button(
                            onClick = onPrint,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Print PDF")
                        }
                        OutlinedButton(
                            onClick = onTogglePause,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                if (eff == SaleStatus.ACTIVE) Icons.Filled.PauseCircle else Icons.Filled.PlayCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (eff == SaleStatus.ACTIVE) "Pause" else "Resume")
                        }
                    }
                    SaleStatus.DRAFT -> {
                        Button(
                            onClick = onRenewOrUnlock,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Unlock · $3.99")
                        }
                        OutlinedButton(
                            onClick = onEdit,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Edit")
                        }
                    }
                    SaleStatus.EXPIRED -> {
                        Button(
                            onClick = onRenewOrUnlock,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Renew 3 Days · $3.99")
                        }
                    }
                }
            }

            // Secondary icon actions row (48dp touch targets preserved)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onPreviewQr) {
                    Icon(Icons.Filled.QrCode2, contentDescription = "Preview QR scan page")
                }
                if (eff == SaleStatus.ACTIVE || eff == SaleStatus.PAUSED) {
                    IconButton(onClick = onShare) {
                        Icon(Icons.Filled.Share, contentDescription = "Share sale link")
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit poster details")
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = "Delete poster",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
