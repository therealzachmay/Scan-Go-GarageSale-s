package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.ArrowDirection
import com.example.data.model.GarageSale
import com.example.data.model.PASS_DURATION_MS
import com.example.data.model.PRICE_DISPLAY_DEFAULT
import com.example.data.model.PRODUCT_ID_THREE_DAY_PASS
import com.example.data.model.PosterTemplate
import com.example.data.model.PrintFormat
import com.example.data.model.PublicSale
import com.example.data.model.SaleCodeGenerator
import com.example.data.model.SaleStatus
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date

class SalesRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in with Google to save or publish garage sale posters.")

    fun observeHostSales(uid: String): Flow<List<GarageSale>> = flow {
        require(uid.isNotBlank()) { "Authenticated user ID required." }
        val path = "users/$uid/sales"
        emitAll(
            db.collection("users").document(uid).collection("sales")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GarageSale::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePublicSales(): Flow<List<PublicSale>> = flow {
        val path = "publicSales"
        emitAll(
            db.collection("publicSales")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PublicSale::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.startsAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getPublicSale(saleCode: String): Result<PublicSale?> {
        val path = "publicSales/$saleCode"
        return try {
            val cleanCode = saleCode.trim()
            if (cleanCode.isBlank()) return Result.success(null)
            val snap = db.collection("publicSales").document(cleanCode).get().await()
            val sale = snap.toObject(
                PublicSale::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(sale)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun incrementPublicScanCount(saleCode: String): Result<Unit> {
        val path = "publicSales/$saleCode"
        return try {
            val ref = db.collection("publicSales").document(saleCode)
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                val status = snap.getString("status")
                val expiresAt = snap.getTimestamp("expiresAt")
                val currentCount = (snap.get("scanCount") as? Number)?.toLong() ?: 0L
                val notExpired = expiresAt != null && System.currentTimeMillis() < expiresAt.toDate().time
                if (status == SaleStatus.ACTIVE.name && notExpired) {
                    tx.update(
                        ref,
                        mapOf(
                            "scanCount" to currentCount + 1L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Non-blocking telemetry failure still logged for observability
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveDraft(
        existingId: String?,
        existingSaleCode: String?,
        existingQrToken: String?,
        title: String,
        address: String,
        cityZip: String,
        template: PosterTemplate,
        arrow: ArrowDirection,
        printFormat: PrintFormat,
        dailyHours: String,
        highlights: List<String>,
        paymentMethods: List<String>,
        parkingNote: String
    ): Result<GarageSale> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sales"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(80)
            val cleanAddress = address.trim().take(180)
            require(cleanTitle.isNotBlank()) { "Please enter a short poster headline." }
            require(cleanAddress.isNotBlank()) { "Please enter the sale street address." }

            val colRef = db.collection("users").document(uid).collection("sales")
            val isNew = existingId.isNullOrBlank()
            val docRef = if (isNew) colRef.document() else colRef.document(existingId!!)
            docPath = docRef.path

            val cleanHighlights = highlights.map { it.trim().take(40) }.filter { it.isNotBlank() }.take(10)
            val cleanPayments = paymentMethods.map { it.trim().take(24) }.filter { it.isNotBlank() }.take(8)
            val cleanCityZip = cityZip.trim().take(60)
            val cleanHours = dailyHours.trim().ifBlank { "Fri–Sun · 8AM – 3PM" }.take(80)
            val cleanParking = parkingNote.trim().take(200)
            val saleCode = existingSaleCode?.takeIf { it.isNotBlank() } ?: SaleCodeGenerator.generateSaleCode()
            val qrToken = existingQrToken?.takeIf { it.isNotBlank() } ?: SaleCodeGenerator.generateQrToken()

            if (isNew) {
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "address" to cleanAddress,
                    "cityZip" to cleanCityZip,
                    "templateId" to template.name,
                    "arrowDirection" to arrow.name,
                    "printFormat" to printFormat.name,
                    "dailyHours" to cleanHours,
                    "highlights" to cleanHighlights,
                    "paymentMethods" to cleanPayments,
                    "parkingNote" to cleanParking,
                    "status" to SaleStatus.DRAFT.name,
                    "saleCode" to saleCode,
                    "qrToken" to qrToken,
                    "scanCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updatePayload = mapOf<String, Any?>(
                    "title" to cleanTitle,
                    "address" to cleanAddress,
                    "cityZip" to cleanCityZip,
                    "templateId" to template.name,
                    "arrowDirection" to arrow.name,
                    "printFormat" to printFormat.name,
                    "dailyHours" to cleanHours,
                    "highlights" to cleanHighlights,
                    "paymentMethods" to cleanPayments,
                    "parkingNote" to cleanParking,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            }

            val savedSnap = docRef.get().await()
            val saved = savedSnap.toObject(
                GarageSale::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: GarageSale(
                id = docRef.id,
                userId = uid,
                title = cleanTitle,
                address = cleanAddress,
                cityZip = cleanCityZip,
                templateId = template.name,
                arrowDirection = arrow.name,
                printFormat = printFormat.name,
                dailyHours = cleanHours,
                highlights = cleanHighlights,
                paymentMethods = cleanPayments,
                parkingNote = cleanParking,
                status = SaleStatus.DRAFT.name,
                saleCode = saleCode,
                qrToken = qrToken
            )

            // Keep public projection synced if already active/paused
            val liveStatus = saved.effectiveStatus()
            if (liveStatus == SaleStatus.ACTIVE || liveStatus == SaleStatus.PAUSED) {
                syncPublicDetails(saved)
            }

            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun syncPublicDetails(sale: GarageSale) {
        val pubRef = db.collection("publicSales").document(sale.saleCode)
        pubRef.update(
            mapOf(
                "title" to sale.title,
                "address" to sale.address,
                "cityZip" to sale.cityZip,
                "templateId" to sale.templateId,
                "dailyHours" to sale.dailyHours,
                "highlights" to sale.highlights,
                "paymentMethods" to sale.paymentMethods,
                "parkingNote" to sale.parkingNote,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun activateThreeDayPass(
        sale: GarageSale,
        orderId: String,
        purchaseToken: String,
        priceDisplay: String = PRICE_DISPLAY_DEFAULT,
        source: String = "PLAY_BILLING"
    ): Result<GarageSale> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sales/${sale.id}"
        return try {
            val uid = requireUserId()
            require(sale.id.isNotBlank()) { "Please save the draft before unlocking." }
            require(sale.saleCode.isNotBlank()) { "Sale code missing." }

            val nowMs = System.currentTimeMillis()
            val startsAtTs = Timestamp(Date(nowMs))
            val expiresAtTs = Timestamp(Date(nowMs + PASS_DURATION_MS))
            val newQrToken = SaleCodeGenerator.generateQrToken()

            val privateSaleRef = db.collection("users").document(uid).collection("sales").document(sale.id)
            docPath = privateSaleRef.path
            val purchaseRef = db.collection("users").document(uid).collection("purchases").document()
            val publicRef = db.collection("publicSales").document(sale.saleCode)
            val publicExists = publicRef.get().await().exists()

            val batch = db.batch()

            batch.update(
                privateSaleRef,
                mapOf(
                    "status" to SaleStatus.ACTIVE.name,
                    "qrToken" to newQrToken,
                    "purchaseToken" to purchaseToken.take(512),
                    "passPurchasedAt" to FieldValue.serverTimestamp(),
                    "startsAt" to startsAtTs,
                    "expiresAt" to expiresAtTs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.set(
                purchaseRef,
                mapOf(
                    "userId" to uid,
                    "saleId" to sale.id,
                    "saleCode" to sale.saleCode,
                    "productId" to PRODUCT_ID_THREE_DAY_PASS,
                    "orderId" to orderId.take(128),
                    "purchaseToken" to purchaseToken.take(512),
                    "priceDisplay" to priceDisplay.take(24),
                    "source" to if (source == "PLAY_BILLING") "PLAY_BILLING" else "SANDBOX_PREVIEW",
                    "purchasedAt" to FieldValue.serverTimestamp()
                )
            )

            if (publicExists) {
                batch.update(
                    publicRef,
                    mapOf(
                        "qrToken" to newQrToken,
                        "title" to sale.title,
                        "address" to sale.address,
                        "cityZip" to sale.cityZip,
                        "templateId" to sale.templateId,
                        "dailyHours" to sale.dailyHours,
                        "highlights" to sale.highlights,
                        "paymentMethods" to sale.paymentMethods,
                        "parkingNote" to sale.parkingNote,
                        "status" to SaleStatus.ACTIVE.name,
                        "startsAt" to startsAtTs,
                        "expiresAt" to expiresAtTs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val publicPayload = mapOf<String, Any?>(
                    "ownerUid" to uid,
                    "saleCode" to sale.saleCode,
                    "qrToken" to newQrToken,
                    "title" to sale.title,
                    "address" to sale.address,
                    "cityZip" to sale.cityZip,
                    "templateId" to sale.templateId,
                    "dailyHours" to sale.dailyHours,
                    "highlights" to sale.highlights,
                    "paymentMethods" to sale.paymentMethods,
                    "parkingNote" to sale.parkingNote,
                    "status" to SaleStatus.ACTIVE.name,
                    "startsAt" to startsAtTs,
                    "expiresAt" to expiresAtTs,
                    "latitude" to sale.latitude,
                    "longitude" to sale.longitude,
                    "scanCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(publicRef, publicPayload)
            }

            batch.commit().await()

            val updated = sale.copy(
                status = SaleStatus.ACTIVE.name,
                qrToken = newQrToken,
                purchaseToken = purchaseToken,
                startsAt = startsAtTs,
                expiresAt = expiresAtTs
            )
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun togglePauseSale(sale: GarageSale, paused: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sales/${sale.id}"
        return try {
            val uid = requireUserId()
            val newStatus = if (paused) SaleStatus.PAUSED.name else SaleStatus.ACTIVE.name
            val privateRef = db.collection("users").document(uid).collection("sales").document(sale.id)
            docPath = privateRef.path
            val publicRef = db.collection("publicSales").document(sale.saleCode)

            val batch = db.batch()
            batch.update(
                privateRef,
                mapOf("status" to newStatus, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                publicRef,
                mapOf("status" to newStatus, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSale(sale: GarageSale): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sales/${sale.id}"
        return try {
            val uid = requireUserId()
            val privateRef = db.collection("users").document(uid).collection("sales").document(sale.id)
            docPath = privateRef.path
            privateRef.delete().await()
            if (sale.saleCode.isNotBlank() && sale.status != SaleStatus.DRAFT.name) {
                try {
                    db.collection("publicSales").document(sale.saleCode).delete().await()
                } catch (_: Exception) {
                    // Ignore missing public projection
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Permanently deletes all Firestore data owned by the authenticated user:
     * private poster drafts/sales, purchase ledger records, and any matching public QR pages.
     */
    suspend fun deleteAllUserData(uid: String): Result<Unit> {
        var docPath = "users/$uid"
        return try {
            val activeUid = requireUserId()
            require(activeUid == uid) { "Can only delete data for the currently signed-in account." }

            val userRef = db.collection("users").document(activeUid)
            val salesSnap = userRef.collection("sales").get().await()
            val purchasesSnap = userRef.collection("purchases").get().await()
            val publicSnap = db.collection("publicSales")
                .whereEqualTo("ownerUid", activeUid)
                .get()
                .await()

            val refsToDelete = buildList {
                salesSnap.documents.forEach { add(it.reference) }
                purchasesSnap.documents.forEach { add(it.reference) }
                publicSnap.documents.forEach { add(it.reference) }
            }

            // Firestore limits write batches to 500 operations; chunk safely at 400.
            refsToDelete.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
