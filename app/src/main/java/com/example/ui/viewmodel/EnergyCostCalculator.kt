package com.example.ui.viewmodel

import com.example.data.model.DailyEnergyRecord
import java.util.Locale

data class EnergyCostForecast(
  val hourlyCostAtLiveLoad: Double,
  val projectedDailyKwh: Double,
  val projectedMonthlyCost: Double,
  val basedOnHistory: Boolean,
)

object EnergyCostCalculator {

  val SUPPORTED_CURRENCIES = listOf("EGP", "USD", "SAR", "AED", "EUR")

  fun computeForecast(
    liveWatts: Double,
    tariffPerKwh: Double,
    records: List<DailyEnergyRecord>,
  ): EnergyCostForecast {
    val safeTariff = tariffPerKwh.coerceAtLeast(0.0)
    val safeWatts = liveWatts.coerceAtLeast(0.0)
    val hourlyCost = (safeWatts / 1000.0) * safeTariff

    val nonZeroDays = records.count { it.totalKwh > 0.0005 }
    val totalHistoryKwh = records.sumOf { it.totalKwh }

    return if (nonZeroDays > 0 && totalHistoryKwh > 0.0) {
      val avgActiveDayKwh = totalHistoryKwh / nonZeroDays.toDouble()
      EnergyCostForecast(
        hourlyCostAtLiveLoad = hourlyCost,
        projectedDailyKwh = avgActiveDayKwh,
        projectedMonthlyCost = avgActiveDayKwh * 30.0 * safeTariff,
        basedOnHistory = true,
      )
    } else {
      val liveDailyKwh = (safeWatts / 1000.0) * 24.0
      EnergyCostForecast(
        hourlyCostAtLiveLoad = hourlyCost,
        projectedDailyKwh = liveDailyKwh,
        projectedMonthlyCost = liveDailyKwh * 30.0 * safeTariff,
        basedOnHistory = false,
      )
    }
  }

  fun formatMoney(amount: Double, currency: String, decimals: Int = 2): String {
    val cleanCur = currency.trim().ifEmpty { "EGP" }
    val fmt = "%.${decimals}f"
    return "${String.format(Locale.US, fmt, amount.coerceAtLeast(0.0))} $cleanCur"
  }
}
