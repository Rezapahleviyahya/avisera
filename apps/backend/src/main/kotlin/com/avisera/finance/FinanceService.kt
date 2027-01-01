package com.avisera.finance

import org.springframework.dao.DuplicateKeyException
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Service
import org.springframework.web.server.ResponseStatusException
import java.time.LocalDate
import java.time.YearMonth

data class Account(val id: Long, val name: String, val balance: Long)

data class Transaction(
    val id: Long,
    val type: TransactionType,
    val amount: Long,
    val category: Category,
    val description: String,
    val account: String,
    val toAccount: String?,
    val date: LocalDate,
)

data class CategoryTotal(val category: Category, val spent: Long, val limit: Long?)

data class Summary(
    val month: String,
    val income: Long,
    val expense: Long,
    val categories: List<CategoryTotal>,
    val accounts: List<Account>,
    val transactions: List<Transaction>,
)

@Service
class FinanceService(private val db: JdbcClient) {
    fun accounts(): List<Account> = db.sql(
        """
        SELECT a.id, a.name, a.opening_balance + COALESCE((
            SELECT SUM(CASE WHEN t.to_account_id = a.id THEN t.amount
                            WHEN t.type = 'INCOME' THEN t.amount ELSE -t.amount END)
            FROM transactions t WHERE a.id IN (t.account_id, t.to_account_id)), 0) AS balance
        FROM financial_accounts a ORDER BY a.id
        """,
    ).query { rs, _ -> Account(rs.getLong("id"), rs.getString("name"), rs.getLong("balance")) }.list()

    /** All totals are computed here, never by a model. */
    fun summary(month: YearMonth): Summary {
        val transactions = db.sql(
            """
            SELECT t.*, a.name AS account, b.name AS to_account FROM transactions t
            JOIN financial_accounts a ON a.id = t.account_id
            LEFT JOIN financial_accounts b ON b.id = t.to_account_id
            WHERE t.occurred_on BETWEEN :from AND :to ORDER BY t.occurred_on DESC, t.id DESC
            """,
        ).param("from", month.atDay(1)).param("to", month.atEndOfMonth()).query { rs, _ ->
            Transaction(
                rs.getLong("id"), TransactionType.valueOf(rs.getString("type")), rs.getLong("amount"),
                Category.valueOf(rs.getString("category")), rs.getString("description"), rs.getString("account"),
                rs.getString("to_account"), rs.getDate("occurred_on").toLocalDate(),
            )
        }.list()
        val limits = db.sql("SELECT category, monthly_limit FROM budgets")
            .query { rs, _ -> Category.valueOf(rs.getString(1)) to rs.getLong(2) }.list().toMap()
        val spent = transactions.filter { it.type == TransactionType.EXPENSE }
            .groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.amount } }
        return Summary(
            month = month.toString(),
            income = transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amount },
            expense = spent.values.sum(),
            categories = (spent.keys + limits.keys).map { CategoryTotal(it, spent[it] ?: 0, limits[it]) }
                .sortedByDescending { it.spent },
            accounts = accounts(),
            transactions = transactions,
        )
    }

    fun add(new: NewTransaction) {
        val transfer = new.type == TransactionType.TRANSFER
        check(new.category.type == new.type) { "Category ${new.category} does not fit ${new.type}" }
        check(transfer == (new.toAccountId != null)) { "Only a transfer has a destination account" }
        check(new.accountId != new.toAccountId) { "A transfer needs two different accounts" }
        val known = accounts().map { it.id }
        check(new.accountId in known && (new.toAccountId == null || new.toAccountId in known)) { "Unknown account" }
        db.sql(
            """
            INSERT INTO transactions (type, amount, category, description, account_id, to_account_id, occurred_on)
            VALUES (:type, :amount, :category, :description, :account, :to, :date)
            """,
        ).param("type", new.type.name).param("amount", new.amount).param("category", new.category.name)
            .param("description", new.description.trim()).param("account", new.accountId)
            .param("to", new.toAccountId).param("date", new.date).update()
    }

    fun delete(id: Long) {
        db.sql("DELETE FROM transactions WHERE id = ?").param(id).update()
    }

    fun addAccount(new: NewAccount) {
        try {
            db.sql("INSERT INTO financial_accounts (name, opening_balance) VALUES (?, ?)")
                .param(new.name.trim()).param(new.openingBalance).update()
        } catch (e: DuplicateKeyException) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "An account with this name exists", e)
        }
    }

    fun setBudget(category: Category, limit: Long) {
        check(category.type == TransactionType.EXPENSE) { "Budgets apply to expense categories" }
        db.sql(
            "INSERT INTO budgets VALUES (?, ?) ON CONFLICT (category) DO UPDATE SET monthly_limit = excluded.monthly_limit",
        ).param(category.name).param(limit).update()
    }

    fun deleteBudget(category: Category) {
        db.sql("DELETE FROM budgets WHERE category = ?").param(category.name).update()
    }

    private fun check(valid: Boolean, message: () -> String) {
        if (!valid) throw ResponseStatusException(HttpStatus.BAD_REQUEST, message())
    }
}
