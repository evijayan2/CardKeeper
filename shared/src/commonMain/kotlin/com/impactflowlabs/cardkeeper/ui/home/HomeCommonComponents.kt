package com.impactflowlabs.cardkeeper.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.impactflowlabs.cardkeeper.data.entity.AadharCard
import com.impactflowlabs.cardkeeper.data.entity.CustomCard
import com.impactflowlabs.cardkeeper.data.entity.FinancialAccount
import com.impactflowlabs.cardkeeper.data.entity.GiftCard
import com.impactflowlabs.cardkeeper.data.entity.GreenCard
import com.impactflowlabs.cardkeeper.data.entity.IdentityDocument
import com.impactflowlabs.cardkeeper.data.entity.InsuranceCard
import com.impactflowlabs.cardkeeper.data.entity.PanCard
import com.impactflowlabs.cardkeeper.data.entity.Passport
import com.impactflowlabs.cardkeeper.data.entity.RewardCard
import com.impactflowlabs.cardkeeper.data.model.DocumentRecord
import com.impactflowlabs.cardkeeper.pack.ResolvedDocumentType
import com.impactflowlabs.cardkeeper.util.DateNormalizer
import kards.shared.generated.resources.Res
import kards.shared.generated.resources.custom_other
import kards.shared.generated.resources.home_expired
import kards.shared.generated.resources.home_expires_today
import kards.shared.generated.resources.home_expiring_soon
import kards.shared.generated.resources.home_gift_cards
import kards.shared.generated.resources.home_health_insurance
import kards.shared.generated.resources.home_rewards_cards
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource

@Composable
fun FinancialList(
    list: List<FinancialAccount>,
    onItemClick: (Int) -> Unit,
    onCopyContent: (String) -> Unit,
    customCards: List<CustomCard> = emptyList(),
    onCustomCardClick: (Int) -> Unit = {},
    dynamicDocuments: List<DocumentRecord> = emptyList(),
    onDynamicDocumentClick: (String) -> Unit = {},
    packDocumentTypesById: Map<String, ResolvedDocumentType> = emptyMap(),
    packCountriesByPackId: Map<String, String> = emptyMap()
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(list, key = { it.id }) { account ->
            FinancialAccountItem(account, onItemClick, onCopyContent)
        }
        items(dynamicDocuments, key = { "dyn_${it.id}" }) { doc ->
            DynamicDocumentListItem(doc, onDynamicDocumentClick, packDocumentTypesById, packCountriesByPackId)
        }
        items(customCards, key = { "custom_${it.id}" }) { card ->
            CustomCardItem(card, onCustomCardClick)
        }
    }
}

@Composable
fun RewardsList(
    rewardsCards: List<RewardCard>,
    giftCards: List<GiftCard>,
    onRewardClick: (Int) -> Unit,
    onGiftCardClick: (Int) -> Unit,
    customCards: List<CustomCard> = emptyList(),
    onCustomCardClick: (Int) -> Unit = {},
    dynamicDocuments: List<DocumentRecord> = emptyList(),
    onDynamicDocumentClick: (String) -> Unit = {},
    packDocumentTypesById: Map<String, ResolvedDocumentType> = emptyMap(),
    packCountriesByPackId: Map<String, String> = emptyMap()
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (giftCards.isNotEmpty()) {
            item {
                Text(
                    stringResource(Res.string.home_gift_cards),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(giftCards, key = { "gc_${it.id}" }) { card -> GiftCardItem(card, onGiftCardClick) }
            if (rewardsCards.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }

        if (rewardsCards.isNotEmpty()) {
            if (giftCards.isNotEmpty()) {
                item {
                    Text(
                        stringResource(Res.string.home_rewards_cards),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            items(rewardsCards, key = { "rc_${it.id}" }) { rewardCard ->
                RewardsCardItem(rewardCard, onRewardClick)
            }
        }
        items(dynamicDocuments, key = { "dyn_${it.id}" }) { doc ->
            DynamicDocumentListItem(doc, onDynamicDocumentClick, packDocumentTypesById, packCountriesByPackId)
        }
        items(customCards, key = { "custom_${it.id}" }) { card ->
            CustomCardItem(card, onCustomCardClick)
        }
    }
}

@Composable
fun PassportList(
    list: List<Passport>,
    onItemClick: (Int) -> Unit,
    customCards: List<CustomCard> = emptyList(),
    onCustomCardClick: (Int) -> Unit = {},
    dynamicDocuments: List<DocumentRecord> = emptyList(),
    onDynamicDocumentClick: (String) -> Unit = {},
    packDocumentTypesById: Map<String, ResolvedDocumentType> = emptyMap(),
    packCountriesByPackId: Map<String, String> = emptyMap()
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(list, key = { it.id }) { passport ->
            PassportItem(passport) { onItemClick(passport.id) }
        }
        items(dynamicDocuments, key = { "dyn_${it.id}" }) { doc ->
            DynamicDocumentListItem(doc, onDynamicDocumentClick, packDocumentTypesById, packCountriesByPackId)
        }
        items(customCards, key = { "custom_${it.id}" }) { card ->
            CustomCardItem(card, onCustomCardClick)
        }
    }
}

@Composable
fun IdentityList(
    identityList: List<IdentityDocument>,
    greenCardList: List<GreenCard>,
    aadharCardList: List<AadharCard>,
    panCardList: List<PanCard>,
    insuranceCardList: List<InsuranceCard>,
    onIdentityClick: (Int) -> Unit,
    onGreenCardClick: (Int) -> Unit,
    onAadharClick: (Int) -> Unit,
    onPanCardClick: (Int) -> Unit,
    onInsuranceCardClick: (Int) -> Unit,
    customCards: List<CustomCard> = emptyList(),
    onCustomCardClick: (Int) -> Unit = {},
    packCountriesByPackId: Map<String, String> = emptyMap(),
    dynamicDocuments: List<DocumentRecord> = emptyList(),
    onDynamicDocumentClick: (String) -> Unit = {},
    packDocumentTypesById: Map<String, ResolvedDocumentType> = emptyMap()
) {
    val greenCardTag = remember(packCountriesByPackId) {
        com.impactflowlabs.cardkeeper.ui.common.resolveRegionTagForLegacyType("GREEN_CARD", packCountriesByPackId)
    }
    val aadharTag = remember(packCountriesByPackId) {
        com.impactflowlabs.cardkeeper.ui.common.resolveRegionTagForLegacyType("AADHAR", packCountriesByPackId)
    }
    val panTag = remember(packCountriesByPackId) {
        com.impactflowlabs.cardkeeper.ui.common.resolveRegionTagForLegacyType("PAN", packCountriesByPackId)
    }
    val insuranceTag = remember(packCountriesByPackId) {
        com.impactflowlabs.cardkeeper.ui.common.resolveRegionTagForLegacyType("INSURANCE", packCountriesByPackId)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(identityList, key = { "id_${it.id}" }) { doc -> IdentityItem(doc, onIdentityClick) }
        items(greenCardList, key = { "gc_${it.id}" }) { gc -> GreenCardItem(gc, onGreenCardClick, greenCardTag) }
        items(aadharCardList, key = { "ad_${it.id}" }) { aadhar -> AadharCardItem(aadhar, onAadharClick, aadharTag) }
        items(panCardList, key = { "pan_${it.id}" }) { pan -> PanCardItem(pan, onPanCardClick, panTag) }
        items(dynamicDocuments, key = { "dyn_${it.id}" }) { doc ->
            DynamicDocumentListItem(doc, onDynamicDocumentClick, packDocumentTypesById, packCountriesByPackId)
        }
        if (insuranceCardList.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(Res.string.home_health_insurance),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(insuranceCardList, key = { "ins_${it.id}" }) { card ->
                InsuranceCardItem(card, onInsuranceCardClick, insuranceTag)
            }
        }
        if (customCards.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(Res.string.custom_other),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(customCards, key = { "custom_${it.id}" }) { card ->
                CustomCardItem(card, onCustomCardClick)
            }
        }
    }
}

@Composable
fun ExpirationBadge(expiryDateStr: String?) {
    if (expiryDateStr.isNullOrBlank()) return

    val expiredLabel = stringResource(Res.string.home_expired)
    val expiresTodayLabel = stringResource(Res.string.home_expires_today)
    val expiringSoonLabel = stringResource(Res.string.home_expiring_soon)

    val status = remember(expiryDateStr, expiredLabel, expiresTodayLabel, expiringSoonLabel) {
        val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val date = try {
            if (expiryDateStr.matches(Regex("\\d{2}/\\d{2}"))) {
                val parts = expiryDateStr.split("/")
                val month = parts[0].toInt()
                val year = 2000 + parts[1].toInt()
                val nextMonth = if (month == 12) 1 else month + 1
                val nextMonthYear = if (month == 12) year + 1 else year
                val firstDayNextMonth = LocalDate(nextMonthYear, nextMonth, 1)
                firstDayNextMonth.minus(DatePeriod(days = 1))
            } else {
                DateNormalizer.parseStrict(expiryDateStr)
            }
        } catch (_: Exception) {
            null
        }

        if (date != null) {
            when {
                date < today -> expiredLabel to Color(0xFFB91C1C)
                date == today -> expiresTodayLabel to Color(0xFFB45309)
                date < today.plus(DatePeriod(days = 30)) -> expiringSoonLabel to Color(0xFFB45309)
                else -> null
            }
        } else {
            null
        }
    }

    status?.let { (text, color) ->
        Surface(
            color = color.copy(alpha = 0.12f),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
            modifier = Modifier.padding(start = 6.dp)
        ) {
            Text(
                text = text,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun DashboardImageThumbnail(
    path: String,
    label: String,
    textColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val platformContext = LocalPlatformContext.current
        val request = remember(path) {
            ImageRequest.Builder(platformContext)
                .data(path)
                .size(300)
                .crossfade(true)
                .build()
        }

        AsyncImage(
            model = request,
            contentDescription = label,
            modifier = Modifier
                .height(100.dp)
                .width(150.dp)
                .clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = textColor)
    }
}
