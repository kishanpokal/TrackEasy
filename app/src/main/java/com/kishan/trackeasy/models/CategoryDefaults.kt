package com.kishan.trackeasy.models

object CategoryDefaults {

    val defaultExpenses = listOf(
        Category("system_food", "Food", "#FF5722", CategoryType.EXPENSE.name.lowercase(), true, ""),
        Category("system_transport", "Transport", "#2196F3", CategoryType.EXPENSE.name.lowercase(), true, ""),
        Category("system_shopping", "Shopping", "#9C27B0", CategoryType.EXPENSE.name.lowercase(), true, ""),
        Category("system_health", "Health", "#F44336", CategoryType.EXPENSE.name.lowercase(), true, ""),
        Category("system_entertainment", "Entertainment", "#FF9800", CategoryType.EXPENSE.name.lowercase(), true, ""),
        Category("system_utilities", "Utilities", "#607D8B", CategoryType.EXPENSE.name.lowercase(), true, ""),
        Category("system_other", "Other", "#795548", CategoryType.EXPENSE.name.lowercase(), true, "")
    )

    val defaultIncomes = listOf(
        Category("system_salary", "Salary", "#4CAF50", CategoryType.INCOME.name.lowercase(), true, ""),
        Category("system_freelance", "Freelance", "#00BCD4", CategoryType.INCOME.name.lowercase(), true, ""),
        Category("system_business", "Business", "#FF9800", CategoryType.INCOME.name.lowercase(), true, ""),
        Category("system_investment", "Investment", "#3F51B5", CategoryType.INCOME.name.lowercase(), true, ""),
        Category("system_gift", "Gift", "#E91E63", CategoryType.INCOME.name.lowercase(), true, ""),
        Category("system_other_income", "Other", "#9E9E9E", CategoryType.INCOME.name.lowercase(), true, "")
    )

    val defaultGoals = listOf(
        Category("system_vacation", "Vacation", "#FF9800", CategoryType.GOAL.name.lowercase(), true, ""),
        Category("system_emergency_fund", "Emergency Fund", "#F44336", CategoryType.GOAL.name.lowercase(), true, ""),
        Category("system_education", "Education", "#2196F3", CategoryType.GOAL.name.lowercase(), true, ""),
        Category("system_home", "Home", "#4CAF50", CategoryType.GOAL.name.lowercase(), true, ""),
        Category("system_vehicle", "Vehicle", "#9C27B0", CategoryType.GOAL.name.lowercase(), true, ""),
        Category("system_other_goal", "Other", "#607D8B", CategoryType.GOAL.name.lowercase(), true, "")
    )

    val defaultBudgets = defaultExpenses.map {
        val newId = if (it.id == "system_other") "system_other_budget" else it.id + "_budget"
        it.copy(
            id = newId,
            type = CategoryType.BUDGET.name.lowercase()
        )
    }

    fun getDefaultsForType(type: CategoryType): List<Category> {
        return when (type) {
            CategoryType.EXPENSE -> defaultExpenses
            CategoryType.INCOME -> defaultIncomes
            CategoryType.GOAL -> defaultGoals
            CategoryType.BUDGET -> defaultBudgets
        }
    }
}
