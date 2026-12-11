package com.impactflowlabs.cardkeeper.ui.item

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.impactflowlabs.cardkeeper.data.entity.Passport
import com.impactflowlabs.cardkeeper.ui.viewmodel.AppViewModelProvider
import com.impactflowlabs.cardkeeper.ui.viewmodel.ViewItemViewModel

@Composable
fun ViewPassportRoute(
    passportId: Int,
    navigateBack: () -> Unit,
    onEditClick: (Int) -> Unit,
    viewModel: ViewItemViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val context = LocalContext.current
    val passport by viewModel.selectedPassport.collectAsState()

    com.impactflowlabs.cardkeeper.ui.item.ViewPassportScreen(
        passportId = passportId,
        navigateBack = navigateBack,
        onEditClick = onEditClick,
        onShareClick = {
            passport?.let { pass ->
                com.impactflowlabs.cardkeeper.util.ItemShareUtils.shareItemAsPdf(
                    context = context,
                    itemTitle = "Passport (${pass.countryCode})",
                    imagePaths = listOf(
                        "Front" to pass.frontImagePath.orEmpty(),
                        "Back" to pass.backImagePath.orEmpty()
                    )
                )
            }
        },
        onCopyContent = { text, label ->
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText(label, text)
            clipboard.setPrimaryClip(clip)
            Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
        },
        viewModel = viewModel
    )
}
