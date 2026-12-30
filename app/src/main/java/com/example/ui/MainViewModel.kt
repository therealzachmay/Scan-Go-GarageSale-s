package com.example.ui

import android.app.Activity
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.R
import com.example.data.ai.PosterAiRepository
import com.example.data.auth.deleteCurrentAuthUser
import com.example.data.billing.BillingEvent
import com.example.data.billing.BillingStatus
import com.example.data.billing.PlayBillingManager
import com.example.data.model.ArrowDirection
import com.example.data.model.GarageSale
import com.example.data.model.LegibilityScore
import com.example.data.model.PosterTemplate
import com.example.data.model.PrintFormat
import com.example.data.model.PublicSale
import com.example.data.model.SaleCodeGenerator
import com.example.data.model.SaleStatus
import com.example.data.model.calculateLegibilityScore
import com.example.data.repository.SalesRepository
import com.example.util.PosterPdfEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiCoachState {
    data object Idle : AiCoachState
    data object Loading : AiCoachState
    data class Streaming(val text: String) : AiCoachState
    data class Success(val text: String) : AiCoachState
    data class Error(val message: String) : AiCoachState
}

enum class AppTab(val label: String) {
    STUDIO("Studio"),
    MY_SALES("My Sales"),
    SCAN_VIEW("Scan View"),
    NEARBY("Nearby")
}

data class StudioFormState(
    val editingSaleId: String? = null,
    val editingSaleCode: String = SaleCodeGenerator.generateSaleCode(),
    val editingQrToken: String = SaleCodeGenerator.generateQrToken(),
    val editingStatus: SaleStatus = SaleStatus.DRAFT,
    val title: String = "GARAGE SALE",
    val address: String = "",
    val cityZip: String = "",
    val dailyHours: String = "Fri–Sun · 8AM – 3PM",
    val itemsNotes: String = "",
    val highlights: List<String> = listOf("Furniture", "Tools", "Kids Toys"),
    val paymentMethods: Set<String> = setOf("Cash", "Venmo"),
    val parkingNote: String = "Street parking available",
    val template: PosterTemplate = PosterTemplate.HIGHWAY_AMBER,
    val arrow: ArrowDirection = ArrowDirection.RIGHT,
    val printFormat: PrintFormat = PrintFormat.LETTER,
    val activeSaleSnapshot: GarageSale? = null,
    val isSaving: Boolean = false,
    val isPolishing: Boolean = false,
    val isPrinting: Boolean = false
) {
    val legibility: LegibilityScore
        get() = calculateLegibilityScore(title, address, dailyHours, highlights, template)

    fun isUnlocked(nowMs: Long = System.currentTimeMillis()): Boolean {
        val snap = activeSaleSnapshot ?: return false
        val eff = snap.effectiveStatus(nowMs)
        return eff == SaleStatus.ACTIVE || eff == SaleStatus.PAUSED
    }

    fun asGarageSale(userId: String = ""): GarageSale {
        val snap = activeSaleSnapshot
        return GarageSale(
            id = editingSaleId.orEmpty(),
            userId = userId.ifBlank { snap?.userId.orEmpty() },
            title = title.trim().ifBlank { "GARAGE SALE" },
            address = address.trim(),
            cityZip = cityZip.trim(),
            templateId = template.name,
            arrowDirection = arrow.name,
            printFormat = printFormat.name,
            dailyHours = dailyHours.trim().ifBlank { "Fri–Sun · 8AM – 3PM" },
            highlights = highlights,
            paymentMethods = paymentMethods.toList(),
            parkingNote = parkingNote.trim(),
            status = snap?.status ?: SaleStatus.DRAFT.name,
            saleCode = editingSaleCode,
            qrToken = editingQrToken,
            purchaseToken = snap?.purchaseToken,
            passPurchasedAt = snap?.passPurchasedAt,
            startsAt = snap?.startsAt,
            expiresAt = snap?.expiresAt,
            scanCount = snap?.scanCount ?: 0L
        )
    }
}

class MainViewModel(
    appContext: Context,
    private val userId: String,
    private val salesRepository: SalesRepository,
    private val aiRepository: PosterAiRepository = PosterAiRepository()
) : ViewModel() {

    private val qrBaseUrl: String = appContext.getString(R.string.qr_base_url)

    private val _selectedTab = MutableStateFlow(AppTab.STUDIO)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _studioState = MutableStateFlow(StudioFormState())
    val studioState: StateFlow<StudioFormState> = _studioState.asStateFlow()

    private val _aiCoachState = MutableStateFlow<AiCoachState>(AiCoachState.Idle)
    val aiCoachState: StateFlow<AiCoachState> = _aiCoachState.asStateFlow()

    private val _showCheckoutSheet = MutableStateFlow(false)
    val showCheckoutSheet: StateFlow<Boolean> = _showCheckoutSheet.asStateFlow()

    private val _showPrintSheet = MutableStateFlow(false)
    val showPrintSheet: StateFlow<Boolean> = _showPrintSheet.asStateFlow()

    private val _showCoachSheet = MutableStateFlow(false)
    val showCoachSheet: StateFlow<Boolean> = _showCoachSheet.asStateFlow()

    private val _checkoutTarget = MutableStateFlow<GarageSale?>(null)
    val checkoutTarget: StateFlow<GarageSale?> = _checkoutTarget.asStateFlow()

    private val _isUnlocking = MutableStateFlow(false)
    val isUnlocking: StateFlow<Boolean> = _isUnlocking.asStateFlow()

    private val _isDeletingAccount = MutableStateFlow(false)
    val isDeletingAccount: StateFlow<Boolean> = _isDeletingAccount.asStateFlow()

    private val _scannedSaleState = MutableStateFlow<UiState<PublicSale?>>(UiState.Success(null))
    val scannedSaleState: StateFlow<UiState<PublicSale?>> = _scannedSaleState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val billingManager: PlayBillingManager = PlayBillingManager(
        context = appContext,
        onEvent = ::handleBillingEvent
    )
    val billingStatus: StateFlow<BillingStatus> = billingManager.status

    val hostSalesState: StateFlow<UiState<List<GarageSale>>> = salesRepository.observeHostSales(userId)
        .map<List<GarageSale>, UiState<List<GarageSale>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(UiState.Error((firestoreError ?: error).message ?: "Could not load your sales."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val publicSalesState: StateFlow<UiState<List<PublicSale>>> = salesRepository.observePublicSales()
        .map<List<PublicSale>, UiState<List<PublicSale>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(UiState.Error((firestoreError ?: error).message ?: "Could not load nearby sales."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    init {
        billingManager.connect()
    }

    fun getQrBaseUrl(): String = qrBaseUrl

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun updateStudio(transform: (StudioFormState) -> StudioFormState) {
        _studioState.update(transform)
    }

    fun togglePaymentMethod(method: String) {
        _studioState.update { current ->
            val next = current.paymentMethods.toMutableSet()
            if (next.contains(method)) {
                if (next.size > 1) next.remove(method)
            } else if (next.size < 8) {
                next.add(method)
            }
            current.copy(paymentMethods = next)
        }
    }

    fun addHighlightTag(tag: String) {
        val clean = tag.trim().take(32)
        if (clean.isBlank()) return
        _studioState.update { current ->
            if (current.highlights.size >= 10 || current.highlights.any { it.equals(clean, ignoreCase = true) }) {
                current
            } else {
                current.copy(highlights = current.highlights + clean)
            }
        }
    }

    fun removeHighlightTag(tag: String) {
        _studioState.update { current ->
            current.copy(highlights = current.highlights.filterNot { it == tag })
        }
    }

    fun loadSaleIntoStudio(sale: GarageSale) {
        _studioState.value = StudioFormState(
            editingSaleId = sale.id,
            editingSaleCode = sale.saleCode.ifBlank { SaleCodeGenerator.generateSaleCode() },
            editingQrToken = sale.qrToken.ifBlank { SaleCodeGenerator.generateQrToken() },
            editingStatus = sale.effectiveStatus(),
            title = sale.title,
            address = sale.address,
            cityZip = sale.cityZip,
            dailyHours = sale.dailyHours,
            highlights = sale.highlights,
            paymentMethods = sale.paymentMethods.toSet().ifEmpty { setOf("Cash") },
            parkingNote = sale.parkingNote,
            template = sale.template(),
            arrow = sale.arrow(),
            printFormat = sale.format(),
            activeSaleSnapshot = sale
        )
        _selectedTab.value = AppTab.STUDIO
    }

    fun startNewPosterDraft() {
        _studioState.value = StudioFormState(
            editingSaleCode = SaleCodeGenerator.generateSaleCode(),
            editingQrToken = SaleCodeGenerator.generateQrToken()
        )
        _selectedTab.value = AppTab.STUDIO
    }

    fun saveDraft(onSaved: ((GarageSale) -> Unit)? = null) {
        val form = _studioState.value
        if (form.title.isBlank()) {
            _messages.tryEmit("Please enter a short headline first.")
            return
        }
        if (form.address.isBlank()) {
            _messages.tryEmit("Please enter the street address for GPS directions.")
            return
        }
        viewModelScope.launch {
            _studioState.update { it.copy(isSaving = true) }
            val result = salesRepository.saveDraft(
                existingId = form.editingSaleId,
                existingSaleCode = form.editingSaleCode,
                existingQrToken = form.editingQrToken,
                title = form.title,
                address = form.address,
                cityZip = form.cityZip,
                template = form.template,
                arrow = form.arrow,
                printFormat = form.printFormat,
                dailyHours = form.dailyHours,
                highlights = form.highlights,
                paymentMethods = form.paymentMethods.toList(),
                parkingNote = form.parkingNote
            )
            _studioState.update { it.copy(isSaving = false) }
            result.onSuccess { saved ->
                _studioState.update {
                    it.copy(
                        editingSaleId = saved.id,
                        editingSaleCode = saved.saleCode,
                        editingQrToken = saved.qrToken,
                        editingStatus = saved.effectiveStatus(),
                        activeSaleSnapshot = saved
                    )
                }
                if (onSaved != null) {
                    onSaved(saved)
                } else {
                    _messages.tryEmit("Poster draft saved!")
                }
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Failed to save draft.")
            }
        }
    }

    fun openCheckoutForCurrentPoster() {
        saveDraft { saved ->
            _checkoutTarget.value = saved
            _showCheckoutSheet.value = true
        }
    }

    fun openCheckoutForRenewal(sale: GarageSale) {
        _checkoutTarget.value = sale
        _showCheckoutSheet.value = true
    }

    fun dismissCheckoutSheet() {
        _showCheckoutSheet.value = false
    }

    fun startPlayBillingCheckout(activity: Activity) {
        billingManager.launchThreeDayPassCheckout(activity)
    }

    fun retryBillingConnection() {
        billingManager.connect()
    }

    fun restorePurchases() {
        billingManager.restoreUnconsumedPurchases(userInitiated = true)
    }

    fun triggerSandboxUnlock() {
        if (!BuildConfig.DEBUG) return
        billingManager.simulateSandboxUnlock()
    }

    private fun handleBillingEvent(event: BillingEvent) {
        when (event) {
            is BillingEvent.PurchaseSuccess -> {
                val target = _checkoutTarget.value
                    ?: _studioState.value.activeSaleSnapshot
                    ?: (hostSalesState.value as? UiState.Success)?.data
                        ?.firstOrNull { it.effectiveStatus() == SaleStatus.DRAFT }
                if (target == null) {
                    _messages.tryEmit(
                        "Pass verified (${event.orderId}). Save a poster draft, then tap Unlock/Restore to apply it."
                    )
                    return
                }
                viewModelScope.launch {
                    _isUnlocking.value = true
                    val res = salesRepository.activateThreeDayPass(
                        sale = target,
                        orderId = event.orderId,
                        purchaseToken = event.purchaseToken,
                        priceDisplay = event.priceDisplay,
                        source = event.source
                    )
                    _isUnlocking.value = false
                    res.onSuccess { unlocked ->
                        _showCheckoutSheet.value = false
                        _checkoutTarget.value = null
                        _studioState.update {
                            it.copy(
                                editingSaleId = unlocked.id,
                                editingSaleCode = unlocked.saleCode,
                                editingQrToken = unlocked.qrToken,
                                editingStatus = SaleStatus.ACTIVE,
                                activeSaleSnapshot = unlocked
                            )
                        }
                        _showPrintSheet.value = true
                        _messages.tryEmit(
                            if (event.isRestore) {
                                "Recovered your 3-day pass! Poster is unlocked for 72 hours."
                            } else {
                                "3-Day QR Poster unlocked! Valid for 72 hours."
                            }
                        )
                    }.onFailure { err ->
                        _messages.tryEmit(err.localizedMessage ?: "Failed to activate 3-day pass.")
                    }
                }
            }
            is BillingEvent.RestoreNoneFound -> _messages.tryEmit(event.message)
            is BillingEvent.PurchaseCancelled -> _messages.tryEmit(event.message)
            is BillingEvent.PurchaseError -> _messages.tryEmit(event.message)
        }
    }

    fun deleteAccountAndData(credentialManager: CredentialManager, onDeleted: () -> Unit) {
        if (_isDeletingAccount.value) return
        viewModelScope.launch {
            _isDeletingAccount.value = true
            val dataResult = salesRepository.deleteAllUserData(userId)
            if (dataResult.isFailure) {
                _isDeletingAccount.value = false
                _messages.tryEmit(
                    dataResult.exceptionOrNull()?.localizedMessage
                        ?: "Could not remove your saved posters. Please try again."
                )
                return@launch
            }
            val authResult = deleteCurrentAuthUser(credentialManager)
            _isDeletingAccount.value = false
            authResult.onSuccess {
                onDeleted()
            }.onFailure { err ->
                _messages.tryEmit(
                    err.localizedMessage
                        ?: "Saved posters deleted, but account sign-in could not be removed yet. Please sign out and back in to retry."
                )
            }
        }
    }

    fun openPrintSheet(sale: GarageSale? = null) {
        if (sale != null) {
            loadSaleIntoStudio(sale)
        }
        _showPrintSheet.value = true
    }

    fun dismissPrintSheet() {
        _showPrintSheet.value = false
    }

    fun exportAndPrint(context: Context, format: PrintFormat, shareInstead: Boolean) {
        val form = _studioState.value
        val sale = form.asGarageSale(userId)
        val unlocked = form.isUnlocked()
        viewModelScope.launch {
            _studioState.update { it.copy(isPrinting = true, printFormat = format) }
            try {
                val pdfFile = withContext(Dispatchers.IO) {
                    PosterPdfEngine.generatePosterPdf(
                        context = context,
                        sale = sale,
                        format = format,
                        qrBaseUrl = qrBaseUrl,
                        isUnlocked = unlocked
                    )
                }
                if (shareInstead) {
                    PosterPdfEngine.sharePdfFile(context, pdfFile, sale.title)
                } else {
                    PosterPdfEngine.printPdfFile(context, pdfFile, "ScanGo_${sale.saleCode}")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.tryEmit(e.localizedMessage ?: "Could not generate PDF poster.")
            } finally {
                _studioState.update { it.copy(isPrinting = false) }
            }
        }
    }

    fun toggleRainPause(sale: GarageSale) {
        val shouldPause = sale.effectiveStatus() == SaleStatus.ACTIVE
        viewModelScope.launch {
            val res = salesRepository.togglePauseSale(sale, shouldPause)
            res.onSuccess {
                _messages.tryEmit(
                    if (shouldPause) "Sale paused for rain-out. QR page updated automatically!"
                    else "Sale resumed! QR GPS directions are live again."
                )
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Could not update sale status.")
            }
        }
    }

    fun deleteSale(sale: GarageSale) {
        viewModelScope.launch {
            salesRepository.deleteSale(sale)
                .onSuccess {
                    if (_studioState.value.editingSaleId == sale.id) {
                        startNewPosterDraft()
                    }
                    _messages.tryEmit("Poster removed.")
                }
                .onFailure { err ->
                    _messages.tryEmit(err.localizedMessage ?: "Could not delete poster.")
                }
        }
    }

    fun polishCopyWithAi() {
        val form = _studioState.value
        viewModelScope.launch {
            _studioState.update { it.copy(isPolishing = true) }
            val res = aiRepository.polishPosterCopy(
                currentTitle = form.title,
                itemsNote = form.itemsNotes.ifBlank { form.highlights.joinToString(", ") },
                address = form.address
            )
            _studioState.update { it.copy(isPolishing = false) }
            res.onSuccess { polished ->
                _studioState.update {
                    it.copy(
                        title = polished.headline,
                        highlights = if (polished.highlights.isNotEmpty()) polished.highlights else it.highlights,
                        parkingNote = polished.parkingTip.ifBlank { it.parkingNote }
                    )
                }
                _messages.tryEmit("Poster headline tightened for 30 mph street legibility!")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "AI headline polish unavailable.")
            }
        }
    }

    fun openCoachSheet() {
        _showCoachSheet.value = true
    }

    fun dismissCoachSheet() {
        _showCoachSheet.value = false
    }

    fun askStrategyCoach(question: String) {
        val form = _studioState.value
        val saleContext = "Headline: ${form.title}, Hours: ${form.dailyHours}, Items: ${form.highlights.joinToString(", ")}, City: ${form.cityZip}"
        viewModelScope.launch {
            _aiCoachState.value = AiCoachState.Loading
            val res = aiRepository.streamStrategyAdvice(
                question = question.ifBlank { "Give me pricing tips, best street sign spots, and a rain backup plan." },
                saleContext = saleContext,
                onChunk = { partial -> _aiCoachState.value = AiCoachState.Streaming(partial) }
            )
            res.onSuccess { finalText ->
                _aiCoachState.value = AiCoachState.Success(finalText)
            }.onFailure { err ->
                _aiCoachState.value = AiCoachState.Error(err.localizedMessage ?: "Coach request failed.")
            }
        }
    }

    fun handleIncomingSaleCode(saleCode: String) {
        _selectedTab.value = AppTab.SCAN_VIEW
        viewModelScope.launch {
            _scannedSaleState.value = UiState.Loading
            val res = salesRepository.getPublicSale(saleCode)
            res.onSuccess { sale ->
                _scannedSaleState.value = UiState.Success(sale)
                if (sale != null && sale.effectiveStatus() == SaleStatus.ACTIVE) {
                    salesRepository.incrementPublicScanCount(saleCode)
                }
            }.onFailure { err ->
                _scannedSaleState.value = UiState.Error(err.localizedMessage ?: "Unable to load QR sale page.")
            }
        }
    }

    fun previewLocalSaleInScanView(sale: GarageSale) {
        val pub = PublicSale(
            docId = sale.saleCode,
            ownerUid = sale.userId,
            saleCode = sale.saleCode,
            qrToken = sale.qrToken,
            title = sale.title,
            address = sale.address,
            cityZip = sale.cityZip,
            templateId = sale.templateId,
            dailyHours = sale.dailyHours,
            highlights = sale.highlights,
            paymentMethods = sale.paymentMethods,
            parkingNote = sale.parkingNote,
            status = if (sale.effectiveStatus() == SaleStatus.DRAFT) SaleStatus.ACTIVE.name else sale.status,
            startsAt = sale.startsAt,
            expiresAt = sale.expiresAt,
            scanCount = sale.scanCount
        )
        _scannedSaleState.value = UiState.Success(pub)
        _selectedTab.value = AppTab.SCAN_VIEW
    }

    override fun onCleared() {
        super.onCleared()
        billingManager.release()
    }
}
