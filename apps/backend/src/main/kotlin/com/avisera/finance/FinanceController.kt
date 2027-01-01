package com.avisera.finance

import jakarta.validation.Valid
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.YearMonth

@RestController
@RequestMapping("/api/v1/finance")
class FinanceController(private val service: FinanceService) {
    @GetMapping("/summary")
    fun summary(@RequestParam(required = false) month: YearMonth?) = service.summary(month ?: YearMonth.from(today()))

    @PostMapping("/transactions")
    fun add(@Valid @RequestBody body: NewTransaction) = service.add(body)

    @DeleteMapping("/transactions/{id}")
    fun delete(@PathVariable id: Long) = service.delete(id)

    @PostMapping("/accounts")
    fun addAccount(@Valid @RequestBody body: NewAccount) = service.addAccount(body)

    @PutMapping("/budgets/{category}")
    fun setBudget(@PathVariable category: Category, @Valid @RequestBody body: NewBudget) =
        service.setBudget(category, body.monthlyLimit)

    @DeleteMapping("/budgets/{category}")
    fun deleteBudget(@PathVariable category: Category) = service.deleteBudget(category)
}
