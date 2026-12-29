package com.impactflowlabs.cardkeeper.scanning.nfc

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.TagLostException
import android.nfc.tech.IsoDep
import android.util.Log
import androidx.core.content.ContextCompat
import com.impactflowlabs.cardkeeper.BuildConfig
import com.impactflowlabs.cardkeeper.capture.EmvAflEntry
import com.impactflowlabs.cardkeeper.capture.EmvCardData
import com.impactflowlabs.cardkeeper.capture.EmvCardParser
import com.impactflowlabs.cardkeeper.capture.EmvTlvParser
import java.io.IOException
import java.security.SecureRandom

/** Current NFC hardware and setting state for the device. */
enum class NfcHardwareStatus {
    UNSUPPORTED,
    DISABLED,
    ENABLED
}

/** Non-PII failure reasons emitted when a contactless EMV read does not produce card data. */
enum class NfcFailureReason {
    PERMISSION_DENIED,
    UNAVAILABLE,
    TAG_LOST,
    UNSUPPORTED_CARD,
    NO_CARD_DATA,
    IO_ERROR
}

/** Result of reading a single contactless EMV payment card tag. */
sealed interface NfcReadResult {
    data class Success(val data: EmvCardData) : NfcReadResult
    data class Failure(val reason: NfcFailureReason) : NfcReadResult
}

/** Returns `true` when `android.permission.NFC` is granted to this app. */
fun hasNfcPermission(context: Context): Boolean = try {
    ContextCompat.checkSelfPermission(context, Manifest.permission.NFC) ==
        PackageManager.PERMISSION_GRANTED
} catch (e: Exception) {
    if (BuildConfig.DEBUG) {
        Log.w("NfcEmvReader", "hasNfcPermission failed: ${e.javaClass.simpleName}")
    }
    false
}

/** Returns whether this device supports NFC and whether NFC is currently enabled. */
fun resolveNfcHardwareStatus(context: Context): NfcHardwareStatus = try {
    val adapter = NfcAdapter.getDefaultAdapter(context) ?: return NfcHardwareStatus.UNSUPPORTED
    if (adapter.isEnabled) NfcHardwareStatus.ENABLED else NfcHardwareStatus.DISABLED
} catch (e: Exception) {
    if (BuildConfig.DEBUG) {
        Log.w("NfcEmvReader", "resolveNfcHardwareStatus failed: ${e.javaClass.simpleName}")
    }
    NfcHardwareStatus.UNSUPPORTED
}

/**
 * Thin, read-only Android `IsoDep` transport for contactless EMV payment cards.
 *
 * Security & privacy guarantees:
 * - Strict read-only APDU allowlist (`SELECT`, zero-amount `GPO`, `READ RECORD`).
 * - Never logs raw APDUs, Track 2 data, PANs, expiry dates, or cardholder names (even in debug).
 * - Zeroizes collected APDU response byte arrays in `finally`.
 */
object NfcEmvReader {
    private const val TAG = "NfcEmvReader"
    private const val ISO_DEP_TIMEOUT_MS = 3_000
    private const val MAX_CANDIDATE_AIDS = 8
    private const val MAX_TOTAL_RECORDS = 16
    private const val MAX_GET_RESPONSE_CHUNKS = 8

    // "2PAY.SYS.DDF01" (Contactless Payment System Environment)
    private val PPSE_NAME = "2PAY.SYS.DDF01".toByteArray(Charsets.US_ASCII)

    private val FALLBACK_AIDS = listOf(
        "A0000000031010", // Visa Credit/Debit
        "A0000000032010", // Visa Electron
        "A0000000041010", // Mastercard
        "A0000000043060", // Maestro
        "A00000002501",   // Amex
        "A0000001523010", // Discover
        "A0000005241010", // RuPay
        "A0000000651010"  // JCB
    )

    private val secureRandom = SecureRandom()

    /** Connects to [tag] via `IsoDep`, reads EMV fields, and closes/zeroizes buffers cleanly. */
    fun readTag(tag: Tag): NfcReadResult {
        val isoDep = try {
            IsoDep.get(tag)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "IsoDep.get failed: ${e.javaClass.simpleName}")
            }
            null
        } ?: return NfcReadResult.Failure(NfcFailureReason.UNSUPPORTED_CARD)
        val buffersToZero = mutableListOf<ByteArray>()
        val startNs = System.nanoTime()
        return try {
            isoDep.timeout = ISO_DEP_TIMEOUT_MS
            isoDep.connect()
            val candidateAids = resolveCandidateAids(
                selectPpseAndExtractAids(isoDep, buffersToZero)
            )

            for (aidHex in candidateAids) {
                val aidData = readApplication(isoDep, aidHex, buffersToZero)
                if (aidData != null && aidData.toFieldMap().isNotEmpty()) {
                    logDebugStep("read_complete", sw = 0x9000, ok = true, startNs = startNs)
                    return NfcReadResult.Success(aidData)
                }
            }
            logDebugStep("read_complete", sw = 0x0000, ok = false, startNs = startNs)
            NfcReadResult.Failure(NfcFailureReason.NO_CARD_DATA)
        } catch (_: SecurityException) {
            logDebugStep("permission_denied", sw = 0x0000, ok = false, startNs = startNs)
            NfcReadResult.Failure(NfcFailureReason.PERMISSION_DENIED)
        } catch (_: TagLostException) {
            logDebugStep("tag_lost", sw = 0x0000, ok = false, startNs = startNs)
            NfcReadResult.Failure(NfcFailureReason.TAG_LOST)
        } catch (_: IOException) {
            logDebugStep("io_error", sw = 0x0000, ok = false, startNs = startNs)
            NfcReadResult.Failure(NfcFailureReason.IO_ERROR)
        } catch (e: Exception) {
            logDebugStep("unexpected_error", sw = 0x0000, ok = false, startNs = startNs, error = e.javaClass.simpleName)
            NfcReadResult.Failure(NfcFailureReason.UNSUPPORTED_CARD)
        } finally {
            buffersToZero.forEach { it.fill(0) }
            try {
                isoDep.close()
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) {
                    Log.w(TAG, "isoDep.close failed: ${e.javaClass.simpleName}")
                }
            }
        }
    }

    private fun selectPpseAndExtractAids(
        isoDep: IsoDep,
        buffers: MutableList<ByteArray>
    ): List<String> {
        val ppseResponse = transceive(isoDep, buildSelectCommand(PPSE_NAME), "select_ppse", buffers)
            ?: return emptyList()
        val nodes = EmvTlvParser.parse(ppseResponse)
        val entries = EmvTlvParser.findAll(nodes, "61")
            .mapNotNull { entry ->
                val aidBytes = entry.findFirst("4F")?.value ?: return@mapNotNull null
                val priority = entry.findFirst("87")?.value?.firstOrNull()?.toInt()?.and(0x0F) ?: 15
                EmvTlvParser.bytesToHex(aidBytes) to priority
            }
            .sortedBy { it.second }
            .map { it.first }
        if (entries.isNotEmpty()) return entries
        return EmvTlvParser.findAll(nodes, "4F").map { EmvTlvParser.bytesToHex(it.value) }
    }

    private fun readApplication(
        isoDep: IsoDep,
        aidHex: String,
        buffers: MutableList<ByteArray>
    ): EmvCardData? {
        val aidBytes = EmvTlvParser.hexToBytes(aidHex) ?: return null
        val fci = transceive(isoDep, buildSelectCommand(aidBytes), "select_aid", buffers) ?: return null
        val fciNodes = EmvTlvParser.parse(fci)
        val pdolBytes = EmvTlvParser.findFirst(fciNodes, "9F38")?.value
        val gpoData = buildGpoCommand(pdolBytes) ?: return null
        val gpoResponse = transceive(isoDep, gpoData, "gpo", buffers) ?: return null

        val responses = mutableListOf(fci, gpoResponse)
        val aflEntries = extractAflEntries(gpoResponse)
        readRecords(isoDep, aflEntries, responses, buffers)

        val parsed = EmvCardParser.parseResponses(responses, selectedAidHex = aidHex)
        return parsed.takeIf { it.cardNumber != null || it.expiryDate != null }
    }

    private fun readRecords(
        isoDep: IsoDep,
        aflEntries: List<EmvAflEntry>,
        responses: MutableList<ByteArray>,
        buffers: MutableList<ByteArray>
    ) {
        var readCount = 0
        for (entry in aflEntries) {
            for (recordNum in entry.firstRecord..entry.lastRecord) {
                if (readCount >= MAX_TOTAL_RECORDS) return
                val cmd = buildReadRecordCommand(entry.sfi, recordNum)
                val record = transceive(isoDep, cmd, "read_record", buffers)
                if (record != null) {
                    responses.add(record)
                }
                readCount++
            }
        }
    }

    private fun extractAflEntries(gpoResponse: ByteArray): List<EmvAflEntry> {
        val nodes = EmvTlvParser.parse(gpoResponse)
        // Format 2 (tag 77) carries AFL under tag 94.
        EmvTlvParser.findFirst(nodes, "94")?.value?.let { return EmvTlvParser.parseAfl(it) }
        // Format 1 (tag 80): first 2 bytes are AIP, remaining bytes are AFL.
        val format1 = EmvTlvParser.findFirst(nodes, "80")?.value ?: return emptyList()
        if (format1.size <= 2) return emptyList()
        return EmvTlvParser.parseAfl(format1.copyOfRange(2, format1.size))
    }

    internal fun resolveCandidateAids(ppseAids: List<String>): List<String> =
        (if (ppseAids.isEmpty()) FALLBACK_AIDS else ppseAids)
            .map { it.trim().uppercase() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_CANDIDATE_AIDS)

    private fun buildSelectCommand(name: ByteArray): ByteArray =
        byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, name.size.toByte()) + name + byteArrayOf(0x00)

    private fun buildGpoCommand(pdolBytes: ByteArray?): ByteArray? {
        val pdolData = if (pdolBytes != null && pdolBytes.isNotEmpty()) {
            val entries = EmvTlvParser.parsePdol(pdolBytes)
            val un = ByteArray(4).also { secureRandom.nextBytes(it) }
            EmvTlvParser.buildPdolData(entries, un)
        } else {
            ByteArray(0)
        }
        if (pdolData.size > EmvTlvParser.MAX_PDOL_DATA_LENGTH) return null
        val payload = byteArrayOf(0x83.toByte(), pdolData.size.toByte()) + pdolData
        if (payload.size > 0xFF) return null
        return byteArrayOf(0x80.toByte(), 0xA8.toByte(), 0x00, 0x00, payload.size.toByte()) +
            payload + byteArrayOf(0x00)
    }

    private fun buildReadRecordCommand(sfi: Int, recordNumber: Int): ByteArray {
        val p2 = ((sfi shl 3) or 0x04).toByte()
        return byteArrayOf(0x00, 0xB2.toByte(), recordNumber.toByte(), p2, 0x00)
    }

    private fun transceive(
        isoDep: IsoDep,
        command: ByteArray,
        stepName: String,
        buffers: MutableList<ByteArray>
    ): ByteArray? {
        val startNs = System.nanoTime()
        var current = isoDep.transceive(command)
        buffers.add(current)
        if (current.size < 2) {
            logDebugStep(stepName, sw = 0x0000, ok = false, startNs = startNs)
            return null
        }

        // EMV 6C <Le>: re-issue once with the exact response length requested by the card.
        var sw1 = current[current.size - 2].toInt() and 0xFF
        var sw2 = current[current.size - 1].toInt() and 0xFF
        if (sw1 == 0x6C && command.isNotEmpty()) {
            val retryCmd = command.copyOf()
            retryCmd[retryCmd.size - 1] = sw2.toByte()
            current = isoDep.transceive(retryCmd)
            buffers.add(current)
            if (current.size < 2) {
                logDebugStep(stepName, sw = 0x0000, ok = false, startNs = startNs)
                return null
            }
            sw1 = current[current.size - 2].toInt() and 0xFF
            sw2 = current[current.size - 1].toInt() and 0xFF
        }

        // EMV 61 <len>: collect chained response bytes with bounded GET RESPONSE commands.
        if (sw1 == 0x61) {
            val chunks = mutableListOf<ByteArray>()
            if (current.size > 2) {
                val firstPart = current.copyOfRange(0, current.size - 2)
                buffers.add(firstPart)
                chunks.add(firstPart)
            }
            var remaining = sw2
            var iterations = 0
            while (sw1 == 0x61 && iterations < MAX_GET_RESPONSE_CHUNKS) {
                val getResponse = byteArrayOf(0x00, 0xC0.toByte(), 0x00, 0x00, remaining.toByte())
                current = isoDep.transceive(getResponse)
                buffers.add(current)
                if (current.size < 2) {
                    logDebugStep(stepName, sw = 0x0000, ok = false, startNs = startNs)
                    return null
                }
                val body = current.copyOfRange(0, current.size - 2)
                buffers.add(body)
                chunks.add(body)
                sw1 = current[current.size - 2].toInt() and 0xFF
                sw2 = current[current.size - 1].toInt() and 0xFF
                remaining = sw2
                iterations++
            }
            val sw = (sw1 shl 8) or sw2
            val ok = sw == 0x9000
            logDebugStep(stepName, sw = sw, ok = ok, startNs = startNs)
            if (!ok) return null
            val merged = chunks.reduceOrNull { acc, bytes -> acc + bytes } ?: ByteArray(0)
            buffers.add(merged)
            return merged
        }

        val sw = (sw1 shl 8) or sw2
        val ok = sw == 0x9000
        logDebugStep(stepName, sw = sw, ok = ok, startNs = startNs)
        if (!ok) return null
        val data = current.copyOfRange(0, current.size - 2)
        buffers.add(data)
        return data
    }

    private fun logDebugStep(step: String, sw: Int, ok: Boolean, startNs: Long, error: String? = null) {
        if (!BuildConfig.DEBUG) return
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        val suffix = if (error != null) " error=$error" else ""
        Log.d(TAG, "step=$step ok=$ok sw=${"%04X".format(sw)} latencyMs=$elapsedMs$suffix")
    }
}
