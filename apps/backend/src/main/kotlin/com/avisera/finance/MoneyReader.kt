package com.avisera.finance

import com.avisera.model.OllamaProvider
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.time.YearMonth

sealed interface MoneyReply {
    /** Nothing is saved until the user confirms. */
    data class Proposal(val transaction: NewTransaction, val accounts: List<Account>) : MoneyReply

    data class Text(val text: String) : MoneyReply
}

/** Turns "/money lunch 35k" into a proposed transaction. Uses only the local model. */
@Service
class MoneyReader(private val model: OllamaProvider, private val finance: FinanceService) {
    fun read(input: String): MoneyReply {
        val accounts = finance.accounts()
        val answer = model.extract(prompt(accounts), input, schema(accounts))
        fun field(name: String) = answer.path(name).asString("").trim()

        if (field("kind") == "summary") return MoneyReply.Text(describe(finance.summary(YearMonth.from(today()))))
        val type = TransactionType.entries.find { it.name.equals(field("kind"), ignoreCase = true) }
        val written = field("amount")
        // The amount must be copied from the input, so the model cannot invent one.
        val amount = parseAmount(written).takeIf { written.isNotEmpty() && input.contains(written, ignoreCase = true) }
        if (type == null || amount == null) {
            return MoneyReply.Text("I could not read that. Try for example: /money lunch 35k")
        }
        fun account(name: String) = accounts.find { it.name.equals(name, ignoreCase = true) }
        // An account named in the text beats the model's guess, except for transfers, which name two.
        val named = accounts.singleOrNull { Regex("\\b${Regex.escape(it.name)}\\b", RegexOption.IGNORE_CASE).containsMatchIn(input) }
        val from = named?.takeIf { type != TransactionType.TRANSFER } ?: account(field("account")) ?: accounts.first()
        val to = if (type == TransactionType.TRANSFER) {
            account(field("toAccount"))?.takeIf { it.id != from.id } ?: accounts.find { it.id != from.id }
                ?: return MoneyReply.Text("A transfer needs two accounts. Add one on the Finance page.")
        } else {
            null
        }
        val category = Category.entries.find { it.name == field("category") && it.type == type }
            ?: Category.entries.last { it.type == type }
        val date = when (val day = field("date")) {
            "yesterday" -> today().minusDays(1)
            else -> runCatching { LocalDate.parse(day) }.getOrNull() ?: today()
        }
        val description = field("description").take(200)
        return MoneyReply.Proposal(NewTransaction(type, amount, category, description, from.id, to?.id, date), accounts)
    }

    private fun describe(summary: Summary): String {
        fun rupiah(value: Long) = "Rp" + "%,d".format(java.util.Locale.US, value).replace(',', '.')
        val lines = summary.categories.map { c ->
            "${c.category}: ${rupiah(c.spent)}" + (c.limit?.let { " of ${rupiah(it)}" } ?: "")
        }
        return (listOf("${summary.month}: income ${rupiah(summary.income)}, spending ${rupiah(summary.expense)}") + lines)
            .joinToString("\n")
    }

    private fun prompt(accounts: List<Account>) = """
        You extract one money record from the user's message. It may be in English or Indonesian.
        Today is ${today()} (${today().dayOfWeek}).
        kind: "expense" (money spent), "income" (money received, e.g. salary or gaji), "transfer" (moved between the
        user's own accounts, including a cash withdrawal or e-wallet top-up), "summary" (a question about totals), or "unclear".
        amount: copy the amount exactly as written, e.g. "35k", "1,5jt", "20.000". Empty if there is none.
        category: expense: FOOD, TRANSPORT, BILLS, SHOPPING, HEALTH, ENTERTAINMENT, EDUCATION, OTHER.
        Fuel (bensin), parking and ride-hailing are TRANSPORT. Meals (makan) and drinks are FOOD.
        income: SALARY, BUSINESS, OTHER_INCOME. transfer: TRANSFER.
        account: the account paid from (for income, received into). toAccount: transfer destination.
        Accounts: ${accounts.joinToString { it.name }}. Leave empty if the message names none.
        date: "today", "yesterday", or YYYY-MM-DD.
        description: a few words about the item.
    """.trimIndent()

    private fun schema(accounts: List<Account>): Map<String, Any> {
        fun choice(values: List<String>) = mapOf("type" to "string", "enum" to values)
        val text = mapOf("type" to "string")
        val names = choice(accounts.map { it.name } + "")
        return mapOf(
            "type" to "object",
            "properties" to mapOf(
                "kind" to choice(listOf("expense", "income", "transfer", "summary", "unclear")),
                "amount" to text,
                "category" to choice(Category.entries.map { it.name }),
                "account" to names,
                "toAccount" to names,
                "date" to text,
                "description" to text,
            ),
            "required" to listOf("kind", "amount", "category", "account", "toAccount", "date", "description"),
        )
    }
}
