package com.impactflowlabs.cardkeeper.scanning

import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.impactflowlabs.cardkeeper.util.IdentityDetails
import kotlinx.coroutines.tasks.await

/**
 * Scanner for driver licenses using PDF417 barcode scanning. Parses AAMVA-format data from the
 * barcode on the back of US driver licenses.
 */
class DriverLicenseScanner {

    // Configure scanner to specifically look for PDF417 and other common DL formats
    private val options =
            BarcodeScannerOptions.Builder()
                    .setBarcodeFormats(
                            Barcode.FORMAT_PDF417,
                            Barcode.FORMAT_DATA_MATRIX,
                            Barcode.FORMAT_QR_CODE,
                            Barcode.FORMAT_AZTEC
                    )
                    .build()

    private val barcodeScanner by lazy { BarcodeScanning.getClient(options) }

    /**
     * Scans a bitmap for PDF417 barcode and extracts driver license information. Returns
     * IdentityDetails with parsed fields.
     */
    suspend fun scan(bitmap: Bitmap): IdentityDetails {
        val image = InputImage.fromBitmap(bitmap, 0)
        Log.d("DriverLicenseScanner", "Starting scan of bitmap: ${bitmap.width}x${bitmap.height}")

        return try {
            val barcodes = barcodeScanner.process(image).await()
            Log.d("DriverLicenseScanner", "Found ${barcodes.size} barcodes")

            // Look for PDF417 barcode (standard for driver licenses)
            val dlBarcode =
                    barcodes.firstOrNull {
                        it.format == Barcode.FORMAT_PDF417 ||
                                it.format == Barcode.FORMAT_DATA_MATRIX
                    }
                            ?: barcodes.firstOrNull()

            if (dlBarcode != null) {
                Log.d(
                        "DriverLicenseScanner",
                        "Barcode format: ${dlBarcode.format}, rawValue length: ${dlBarcode.rawValue?.length ?: 0}"
                )
                if (dlBarcode.rawValue != null) {
                    Log.d(
                            "DriverLicenseScanner",
                            "Raw data preview: ${dlBarcode.rawValue!!.take(100)}"
                    )
                    parseAAMVAData(dlBarcode.rawValue!!)
                } else {
                    Log.d("DriverLicenseScanner", "Barcode rawValue is null")
                    IdentityDetails()
                }
            } else {
                Log.d("DriverLicenseScanner", "No barcode found in image")
                IdentityDetails()
            }
        } catch (e: Exception) {
            Log.e("DriverLicenseScanner", "Error scanning barcode", e)
            IdentityDetails()
        }
    }

    /**
     * Parses AAMVA format data from driver license barcode. AAMVA standard uses specific field
     * codes like: DAC = First Name, DCS = Last Name, DBB = DOB, etc. This is public so it can be
     * called directly with raw barcode data from CameraX.
     */
    fun parseAAMVAData(rawData: String): IdentityDetails {
        val fields = mutableMapOf<String, String>()

        // AAMVA format: Each field starts with a 3-letter code followed by value, ending with
        // newline or specific delimiter
        // AAMVA format usually uses LF, CR, or specific delimiters
        // Split by common line terminators
        val lines = rawData.split("\n", "\r\n", "\r", "\\n")

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.length >= 3) {
                // Try to identify if the line STARTS with a 3-letter code
                // AAMVA codes are 3 uppercase letters
                val possibleCode = trimmed.take(3)
                if (possibleCode.all { it.isUpperCase() }) {
                     val value = trimmed.drop(3).trim()
                     if (value.isNotEmpty()) {
                        fields[possibleCode] = value
                     }
                }
            }
        }

        // Regex parsing as fallback (or for single-line data)
        // Match 3 uppercase letters (Key) followed by value until the next Key or End of String
        // Using lookahead (?=...) to stop before the next key
        val regex = Regex("([A-Z]{3})(.+?)(?=$|[A-Z]{3})")
        regex.findAll(rawData).forEach { match ->
            val code = match.groupValues[1]
            val value = match.groupValues[2].trim()
            
            // Avoid overwriting if we already found a cleaner value via split
            if (value.isNotEmpty() && !fields.containsKey(code)) {
                fields[code] = value
            }
        }

        // Log all parsed fields for debugging
        Log.d("DriverLicenseScanner", "Parsed AAMVA Fields: $fields")

        // Extract standard AAMVA fields
        val firstName = fields["DAC"] ?: fields["DCT"] ?: "" // First name
        val lastName = fields["DCS"] ?: fields["DAB"] ?: "" // Last name
        val middleName = fields["DAD"] ?: ""
        val fullName =
                buildString {
                            if (firstName.isNotEmpty()) append(firstName)
                            if (middleName.isNotEmpty()) append(" $middleName")
                            if (lastName.isNotEmpty()) append(" $lastName")
                        }
                        .trim()

        val dob = fields["DBB"] ?: "" // Date of birth (MMDDYYYY or YYYYMMDD)
        val expiryDate = fields["DBA"] ?: "" // Expiration date
        
        // License number
        // 1. Try DAQ (standard)
        // 2. If missing, check if DAQ is embedded in ANS field (common in some states)
        var docNumber = fields["DAQ"] ?: ""
        if (docNumber.isEmpty()) {
            val ans = fields["ANS"] ?: ""
            if (ans.contains("DAQ")) {
                // Modified: Capture everything after DAQ until the next 3-letter uppercase tag,
                // a space, a newline, or the end of the string.
                docNumber = ans.substringAfter("DAQ")
                    .split(Regex("[\\s\\n\\r]")) // Split by any whitespace or newline
                    .first()                    // Take the first segment
                    // Use a lookahead to stop if another Tag (3 Uppercase letters) starts immediately
                    // (Common in Strict AAMVA without spaces)
                    .split(Regex("(?=[A-Z]{3})"))
                    .first()
                    .trim()

                Log.d("DriverLicenseScanner", "Extracted DAQ from ANS: $docNumber")
            }
        }
        
        val address =
                buildString {
                            val street = fields["DAG"] ?: ""
                            val city = fields["DAI"] ?: ""
                            val state = fields["DAJ"] ?: ""
                            val zip = fields["DAK"] ?: ""
                            if (street.isNotEmpty()) append(street)
                            if (city.isNotEmpty()) append(", $city")
                            if (state.isNotEmpty()) append(", $state")
                            if (zip.isNotEmpty()) append(" $zip")
                        }
                        .trim()
                        .trimStart(',')
                        .trim()

        val sex =
                when (fields["DBC"]) {
                    "1" -> "M"
                    "2" -> "F"
                    else -> fields["DBC"] ?: ""
                }

        val eyeColor = fields["DAY"] ?: "" // Eye color
        val height = fields["DAU"] ?: "" // Height
        val licenseClass = fields["DCA"] ?: "" // License class
        val restrictions = fields["DCB"] ?: "" // Restrictions
        val endorsements = fields["DCD"] ?: "" // Endorsements
        val state = fields["DAJ"] ?: "" // State/jurisdiction (e.g., PA)
        val country = fields["DCG"] ?: "USA" // Country (DCG = USA for US licenses)
        val issuingAuthority = state // For DL, the state IS the issuing authority
        val issueDate = fields["DBD"] ?: "" // Issue date

        Log.d("DriverLicenseScanner", "Extracted - State: $state, Eye Color: $eyeColor, Endorsements: $endorsements, Restrictions: $restrictions")

        // Format dates if they're in MMDDYYYY or YYYYMMDD format
        val formattedDob = formatDate(dob)
        val formattedExpiry = formatDate(expiryDate)
        val formattedIssueDate = formatDate(issueDate)

        return IdentityDetails(
                docNumber = docNumber,
                name = fullName,
                dob = formattedDob,
                expiryDate = formattedExpiry,
                address = address,
                sex = sex,
                eyeColor = eyeColor,
                height = height,
                licenseClass = licenseClass,
                restrictions = restrictions,
                endorsements = endorsements,
                state = state,
                issuingAuthority = issuingAuthority,
                issueDate = formattedIssueDate,
                country = country
        )
    }

    private fun formatDate(date: String): String {
        if (date.isEmpty()) return ""

        // Try MMDDYYYY format
        if (date.length == 8 && date.all { it.isDigit() }) {
            return try {
                val month = date.substring(0, 2)
                val day = date.substring(2, 4)
                val year = date.substring(4, 8)
                "$month/$day/$year"
            } catch (e: Exception) {
                date
            }
        }
        return date
    }
}
