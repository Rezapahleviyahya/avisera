package com.avisera.finance

import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId

const val MAX_AMOUNT = 1_000_000_000_000L

fun today(): LocalDate = LocalDate.now(ZoneId.of("Asia/Jakarta"))

enum class TransactionType { EXPENSE, INCOME, TRANSFER }

enum class Category(val type: TransactionType) {
    FOOD(TransactionType.EXPENSE),
    TRANSPORT(TransactionType.EXPENSE),
    BILLS(TransactionType.EXPENSE),
    SHOPPING(TransactionType.EXPENSE),
    HEALTH(TransactionType.EXPENSE),
    ENTERTAINMENT(TransactionType.EXPENSE),
    EDUCATION(TransactionType.EXPENSE),
    OTHER(TransactionType.EXPENSE),
    SALARY(TransactionType.INCOME),
    BUSINESS(TransactionType.INCOME),
    OTHER_INCOME(TransactionType.INCOME),
    TRANSFER(TransactionType.TRANSFER),
}

data class NewTransaction(
    val type: TransactionType,
    @field:Min(1) @field:Max(MAX_AMOUNT) val amount: Long,
    val category: Category,
    @field:Size(max = 200) val description: String,
    val accountId: Long,
    val toAccountId: Long? = null,
    val date: LocalDate,
)

data class NewAccount(
    @field:NotBlank @field:Size(max = 40) val name: String,
    @field:Min(-MAX_AMOUNT) @field:Max(MAX_AMOUNT) val openingBalance: Long = 0,
)

data class NewBudget(@field:Min(1) @field:Max(MAX_AMOUNT) val monthlyLimit: Long)

private val AMOUNT = Regex("""(?:rp\.?|idr)?\s*([0-9][0-9.,]*)\s*(k|rb|ribu|jt|juta|m)?""")

/** Reads "35k", "35rb", "Rp35.000" or "1,5jt". Done here so that the model never does arithmetic. */
fun parseAmount(text: String): Long? {
    val (digits, suffix) = AMOUNT.matchEntire(text.trim().lowercase())?.destructured ?: return null
    val number = when {
        Regex("""\d{1,3}([.,]\d{3})+""").matches(digits) && suffix.isEmpty() -> digits.replace(Regex("[.,]"), "")
        Regex("""\d+([.,]\d{1,2})?""").matches(digits) -> digits.replace(',', '.')
        else -> return null
    }
    val factor = when (suffix) {
        "k", "rb", "ribu" -> 1_000L
        "jt", "juta", "m" -> 1_000_000L
        else -> 1L
    }
    val value = BigDecimal(number) * BigDecimal(factor)
    return value.takeIf { it.stripTrailingZeros().scale() <= 0 && it >= BigDecimal.ONE && it <= BigDecimal(MAX_AMOUNT) }?.toLong()
}
