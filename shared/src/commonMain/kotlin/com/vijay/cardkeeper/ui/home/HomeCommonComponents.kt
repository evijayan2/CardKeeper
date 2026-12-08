package com.vijay.cardkeeper.ui.home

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
import com.vijay.cardkeeper.data.entity.AadharCard
import com.vijay.cardkeeper.data.entity.FinancialAccount
import com.vijay.cardkeeper.data.entity.GiftCard
import com.vijay.cardkeeper.data.entity.GreenCard
import com.vijay.cardkeeper.data.entity.IdentityDocument
import com.vijay.cardkeeper.data.entity.InsuranceCard
import com.vijay.cardkeeper.data.entity.PanCard
import com.vijay.cardkeeper.data.entity.Passport
import com.vijay.cardkeeper.data.entity.RewardCard
import com.vijay.cardkeeper.util.DateNormalizer
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

@Composable
fun FinancialList(
    list: List<FinancialAccount>,
    onItemClick: (Int) -> Unit,
    onCopyContent: (String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(list, key = { it.id }) { account ->
            FinancialAccountItem(account, onItemClick, onCopyContent)
        }
    }
}

@Composable
fun RewardsList(
    rewardsCards: List<RewardCard>,
    giftCards: List<GiftCard>,
    insuranceCards: List<InsuranceCard>,
    onRewardClick: (Int) -> Unit,
    onGiftCardClick: (Int) -> Unit,
    onInsuranceCardClick: (Int) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (giftCards.isNotEmpty()) {
            item {
                Text(
                    "Gift Cards",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(giftCards, key = { "gc_${it.id}" }) { card -> GiftCardItem(card, onGiftCardClick) }
            item {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        if (insuranceCards.isNotEmpty()) {
            item {
                Text(
                    "Insurance Cards",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(insuranceCards, key = { "ins_${it.id}" }) { card ->
                InsuranceCardItem(card, onInsuranceCardClick)
            }
            item {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        if (rewardsCards.isNotEmpty()) {
            if (giftCards.isNotEmpty() || insuranceCards.isNotEmpty()) {
                item {
                    Text(
                        "Rewards Cards",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            items(rewardsCards, key = { "rc_${it.id}" }) { rewardCard ->
                RewardsCardItem(rewardCard, onRewardClick)
            }
        }
    }
}

@Composable
fun PassportList(list: List<Passport>, onItemClick: (Int) -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(list, key = { it.id }) { passport ->
            PassportItem(passport) { onItemClick(passport.id) }
        }
    }
}

@Composable
fun IdentityList(
    identityList: List<IdentityDocument>,
    greenCardList: List<GreenCard>,
    aadharCardList: List<AadharCard>,
    panCardList: List<PanCard>,
    onIdentityClick: (Int) -> Unit,
    onGreenCardClick: (Int) -> Unit,
    onAadharClick: (Int) -> Unit,
    onPanCardClick: (Int) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(identityList, key = { "id_${it.id}" }) { doc -> IdentityItem(doc, onIdentityClick) }
        items(greenCardList, key = { "gc_${it.id}" }) { gc -> GreenCardItem(gc, onGreenCardClick) }
        items(aadharCardList, key = { "ad_${it.id}" }) { aadhar -> AadharCardItem(aadhar, onAadharClick) }
        items(panCardList, key = { "pan_${it.id}" }) { pan -> PanCardItem(pan, onPanCardClick) }
    }
}

@Composable
fun ExpirationBadge(expiryDateStr: String?) {
    if (expiryDateStr.isNullOrBlank()) return

    val status = remember(expiryDateStr) {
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
                date < today -> "EXPIRED" to Color(0xFFB91C1C)
                date == today -> "EXPIRES TODAY" to Color(0xFFB45309)
                date < today.plus(DatePeriod(days = 30)) -> "EXPIRING SOON" to Color(0xFFB45309)
                else -> null
            }
        } else {
            null
        }
    }

    status?.let { (text, color) ->
        Surface(
            color = color,
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier.padding(start = 4.dp)
        ) {
            Text(
                text = text,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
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
