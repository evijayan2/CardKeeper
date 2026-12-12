package com.impactflowlabs.cardkeeper.ui.item

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.impactflowlabs.cardkeeper.ui.viewmodel.AppViewModelProvider
import com.impactflowlabs.cardkeeper.ui.viewmodel.ViewItemViewModel

@Composable
fun ViewRewardsRoute(
    itemId: Int,
    navigateBack: () -> Unit,
    onEditClick: (Int) -> Unit,
    viewModel: ViewItemViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val context = LocalContext.current
    val rewardCard by viewModel.selectedRewardCard.collectAsState()

    com.impactflowlabs.cardkeeper.ui.item.ViewRewardsScreen(
        itemId = itemId,
        navigateBack = navigateBack,
        onEditClick = onEditClick,
        onShareClick = {
            rewardCard?.let { rc ->
                com.impactflowlabs.cardkeeper.util.ItemShareUtils.shareItemAsPdf(
                    context = context,
                    itemTitle = "${rc.name} (${rc.linkedPhoneNumber.orEmpty()})",
                    imagePaths = listOf(
                        "Front" to rc.frontImagePath.orEmpty(),
                        "Back" to rc.backImagePath.orEmpty()
                    )
                )
            }
        },
        onDialNumber = { phone ->
            val intent = Intent(Intent.ACTION_DIAL).apply {
                data = Uri.parse("tel:$phone")
            }
            context.startActivity(intent)
        },
        onGenerateBarcode = { content, format ->
            generateBarcodeBitmap(content, format)?.asImageBitmap()
        },
        onSetBrightness = { brightness ->
            val activity = context as? Activity
            val window = activity?.window
            val lp = window?.attributes
            if (lp != null) {
                lp.screenBrightness = brightness
                window?.attributes = lp
            }
        },
        viewModel = viewModel
    )
}
